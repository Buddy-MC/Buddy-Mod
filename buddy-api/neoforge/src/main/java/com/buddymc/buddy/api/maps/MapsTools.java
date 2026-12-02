package com.buddymc.buddy.api.maps;

import com.buddymc.buddy.api.entity.BuddyPlayer;
import com.buddymc.buddy.api.sdk.Doc;
import com.buddymc.buddy.api.sdk.Example;
import com.buddymc.buddy.api.sdk.Fn;
import com.buddymc.buddy.api.sdk.Note;
import com.buddymc.buddy.api.sdk.Pending;
import com.buddymc.buddy.api.sdk.ServerCall;
import com.buddymc.buddy.script.ApiError;
import com.buddymc.buddy.script.ErrorKind;
import com.buddymc.maps.api.MapsAction;
import com.buddymc.maps.api.MapsActionScope;
import com.buddymc.maps.api.MapsActionResult;
import com.buddymc.maps.api.MapsApi;
import com.buddymc.maps.api.MapsContext;
import com.buddymc.maps.api.MapsEvent;
import com.buddymc.maps.api.MapsObservation;
import com.buddymc.maps.api.SubjectRef;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Buddy 侧对 maps-api 的只读消费。
 *
 * <p>当前开放方块观察，以及脚本作用域的事件等待；动作和任务由后续接口加入。
 */
public final class MapsTools {

    private MapsTools() {}

    /** 观察哪个方块。 */
    public record Observe(
            @Doc("Currently only block.") Optional<String> kind,
            @Doc("Dimension id; omit for the dimension you are in.") Optional<String> dimension,
            @Doc("Block x.") int x,
            @Doc("Block y.") int y,
            @Doc("Block z.") int z) {}

    /** 观察结果；字段值统一转成字符串，保留 Provider 的 snake_case 名字。 */
    public record Observed(boolean ok, String failure_code, String message, Map<String, String> state) {}

    @Fn("Read a MAPS Part II observation for a block, when a Provider supports it.")
    @Example("buddy.maps.observe({kind=\"block\", x=120, y=64, z=-35})")
    @Note("Read-only. It does not open a menu or move you. No provider returns ok=false with no_provider.")
    public static Observed observe(ServerCall call, Observe args) {
        BuddyPlayer her = call.her();
        SubjectRef subject = subject(her, args.dimension(), args.x(), args.y(), args.z());
        MapsObservation observation = MapsApi.observe(subject);
        Map<String, String> state = new LinkedHashMap<>();
        observation.state().forEach((key, value) -> state.put(key, String.valueOf(value)));
        return new Observed(observation.ok(), observation.failureCode(), observation.message(), state);
    }

    /** 等哪一个方块 Subject 的哪一种事件。 */
    public record Next(
            @Doc("Event type, e.g. furnace.smelted; blank takes any.") Optional<String> event_type,
            @Doc("Dimension id; omit for the dimension you are in.") Optional<String> dimension,
            @Doc("Block x.") int x,
            @Doc("Block y.") int y,
            @Doc("Block z.") int z,
            @Doc("Seconds to wait; default 30, max 600.") Optional<Double> seconds) {}

    /** 等到的一条事件；字段值统一转成字符串。 */
    public record EventView(boolean ok, String failure_code, String message, String type,
                            String subject, Map<String, String> data) {}

    @Fn("Wait for the next MAPS event on a block, then return it. This is the script-scoped callback wait.")
    @Example("local ev = buddy.maps.await({event_type=\"furnace.smelted\", x=120, y=64, z=-35, seconds=60})")
    @Note("It blocks only this program, not the server. A timeout returns ok=false with failure_code=timeout; "
            + "no provider returns no_provider.")
    public static Pending<EventView> await(ServerCall call, Next args) {
        BuddyPlayer her = call.her();
        SubjectRef subject = subject(her, args.dimension(), args.x(), args.y(), args.z());
        if (MapsApi.find(subject).isEmpty()) {
            return Pending.failed(new ApiError(ErrorKind.NOT_FOUND,
                    "no MAPS provider supports " + subject.shortName(), null));
        }

        double seconds = Math.max(0.1, Math.min(600.0, args.seconds().orElse(30.0)));
        String wanted = args.event_type().orElse("").strip();
        Pending<EventView> pending = Pending.create();
        AtomicBoolean settled = new AtomicBoolean();
        AtomicReference<AutoCloseable> subscription = new AtomicReference<>();

        subscription.set(MapsApi.subscribe(subject, event -> {
            if (!wanted.isEmpty() && !wanted.equals(event.type())) {
                return;
            }
            if (settled.compareAndSet(false, true)) {
                close(subscription.get());
                pending.complete(view(event));
            }
        }));

        if (her.getServer() != null) {
            CompletableFuture.delayedExecutor((long) Math.ceil(seconds * 1000), TimeUnit.MILLISECONDS)
                    .execute(() -> her.getServer().execute(() -> {
                        if (settled.compareAndSet(false, true)) {
                            close(subscription.get());
                            pending.fail(new ApiError(ErrorKind.TIMEOUT,
                                    "no " + (wanted.isEmpty() ? "MAPS" : wanted) + " event within " + seconds + " s",
                                    null));
                        }
                    }));
        }
        return pending;
    }

    /** 打开哪个方块的菜单。 */
    public record Open(
            @Doc("Dimension id; omit for the dimension you are in.") Optional<String> dimension,
            @Doc("Block x.") int x,
            @Doc("Block y.") int y,
            @Doc("Block z.") int z) {}

    /** 打开结果。 */
    public record Opened(boolean ok, String failure_code, String message, String menu_class) {}

    @Fn("Open a block's menu like a player, keeping it open for maps.act.")
    @Example("buddy.maps.open({x=120, y=64, z=-35})")
    @Note("The block must have a MAPS Provider that supports opening and be within reach. Close it with buddy.maps.close().")
    public static Opened open(ServerCall call, Open args) {
        BuddyPlayer her = call.her();
        SubjectRef subject = subject(her, args.dimension(), args.x(), args.y(), args.z());
        MapsContext context = new MapsContext(
                her.getUUID().toString(),
                her.getServer() == null ? "server" : her.getServer().getWorldData().getLevelName(),
                call.callId(), false, her.containerMenu, her);
        MapsActionResult result = MapsApi.open(context, subject);
        return new Opened(result.ok(), result.failureCode(), result.message(),
                String.valueOf(result.data().getOrDefault("menu", "")));
    }

    @Fn("Close the menu opened by buddy.maps.open.")
    @Example("buddy.maps.close()")
    public static boolean close(ServerCall call) {
        BuddyPlayer her = call.her();
        if (her.containerMenu != null && her.containerMenu != her.inventoryMenu) {
            her.closeContainer();
            return true;
        }
        return false;
    }

    /** 打开哪个物品绑定的界面，目前是胸甲槽背包。 */
    public record OpenItem(
            @Doc("Owner UUID; omit for this body.") Optional<String> owner,
            @Doc("Item slot, currently chest.") Optional<String> slot,
            @Doc("Dimension id; omit for the dimension you are in.") Optional<String> dimension) {}

    @Fn("Open a worn backpack in the chest slot, like its B-key menu.")
    @Example("buddy.maps.open_item({slot=\"chest\"})")
    @Note("The actor must own the backpack. Close it with buddy.maps.close().")
    public static Opened open_item(ServerCall call, OpenItem args) {
        BuddyPlayer her = call.her();
        String owner = args.owner().orElse(her.getUUID().toString());
        String slot = args.slot().orElse("chest");
        String dimension = args.dimension().orElseGet(() -> her.level().dimension().location().toString());
        SubjectRef subject = SubjectRef.item(
                her.getServer() == null ? "server" : her.getServer().getWorldData().getLevelName(),
                dimension, owner, slot);
        MapsContext context = new MapsContext(her.getUUID().toString(),
                her.getServer() == null ? "server" : her.getServer().getWorldData().getLevelName(),
                call.callId(), false, her.containerMenu, her);
        MapsActionResult result = MapsApi.open(context, subject);
        return new Opened(result.ok(), result.failureCode(), result.message(),
                String.valueOf(result.data().getOrDefault("menu", "")));
    }

    /** 观察一个物品绑定的界面。 */
    public record ObserveItem(
            @Doc("Owner UUID; omit for this body.") Optional<String> owner,
            @Doc("Item slot, currently chest.") Optional<String> slot,
            @Doc("Dimension id; omit for the dimension you are in.") Optional<String> dimension) {}

    @Fn("Read a worn backpack subject without opening it.")
    @Example("buddy.maps.observe_item({slot=\"chest\"})")
    public static Observed observe_item(ServerCall call, ObserveItem args) {
        BuddyPlayer her = call.her();
        String owner = args.owner().orElse(her.getUUID().toString());
        String slot = args.slot().orElse("chest");
        String dimension = args.dimension().orElseGet(() -> her.level().dimension().location().toString());
        SubjectRef subject = SubjectRef.item(
                her.getServer() == null ? "server" : her.getServer().getWorldData().getLevelName(),
                dimension, owner, slot);
        MapsObservation observation = MapsApi.observe(subject);
        Map<String, String> state = new LinkedHashMap<>();
        observation.state().forEach((key, value) -> state.put(key, String.valueOf(value)));
        return new Observed(observation.ok(), observation.failureCode(), observation.message(), state);
    }

    /** 查询这台机器/物品当前可用的动作。 */
    public record Actions(
            @Doc("Currently only block.") Optional<String> kind,
            @Doc("Dimension id; omit for the dimension you are in.") Optional<String> dimension,
            @Doc("Block x.") int x,
            @Doc("Block y.") int y,
            @Doc("Block z.") int z) {}

    public record ActionInfo(String id, String summary, String scope) {}

    public record Available(boolean ok, String failure_code, String message, List<ActionInfo> actions) {}

    @Fn("List the MAPS actions available for this block, without loading every action in the world.")
    @Example("buddy.maps.actions({x=120, y=64, z=-35})")
    @Note("Call this near/open on a machine before guessing an action id; the list is per subject.")
    public static Available actions(ServerCall call, Actions args) {
        BuddyPlayer her = call.her();
        SubjectRef subject = subject(her, args.dimension(), args.x(), args.y(), args.z());
        if (MapsApi.find(subject).isEmpty()) {
            return new Available(false, "no_provider", "no MAPS provider supports " + subject.shortName(), List.of());
        }
        List<ActionInfo> actions = MapsApi.actions(subject).stream()
                .map(action -> new ActionInfo(action.id(), action.summary(), action.scope().name().toLowerCase()))
                .toList();
        return new Available(true, "", "", actions);
    }

    /** 对已打开的胸甲槽背包执行动作。 */
    public record BackpackAct(
            @Doc("Action id: backpack.insert, backpack.take or backpack.list.") String action,
            @Doc("Item id for insert/take.") Optional<String> item,
            @Doc("How many.") Optional<Integer> count) {}

    @Fn("Act on the worn backpack's open menu: insert, take or list.")
    @Example("buddy.maps.backpack_act({action=\"backpack.insert\", item=\"minecraft:iron_ingot\", count=3})")
    @Note("Call buddy.maps.open_item({slot=\"chest\"}) first; use buddy.maps.close() afterwards.")
    public static Acted backpack_act(ServerCall call, BackpackAct args) {
        BuddyPlayer her = call.her();
        String owner = her.getUUID().toString();
        String dimension = her.level().dimension().location().toString();
        SubjectRef subject = SubjectRef.item(
                her.getServer() == null ? "server" : her.getServer().getWorldData().getLevelName(),
                dimension, owner, "chest");
        Optional<MapsAction> found = MapsApi.action(subject, args.action());
        if (found.isEmpty()) {
            return new Acted(false, "no_action", "no action " + args.action() + " for " + subject.shortName(), Map.of());
        }
        boolean menuOpen = her.containerMenu != null
                && her.containerMenu != her.inventoryMenu
                && her.containerMenu.stillValid(her);
        if (found.get().scope() == MapsActionScope.MENU && !menuOpen) {
            return new Acted(false, "menu_closed", "open the backpack first", Map.of());
        }
        Map<String, Object> actionArgs = new LinkedHashMap<>();
        args.item().ifPresent(value -> actionArgs.put("item", value));
        args.count().ifPresent(value -> actionArgs.put("count", value));
        MapsContext context = new MapsContext(owner,
                her.getServer() == null ? "server" : her.getServer().getWorldData().getLevelName(),
                call.callId(), menuOpen, her.containerMenu, her);
        MapsActionResult result = MapsApi.act(context, subject, args.action(), actionArgs);
        Map<String, String> data = new LinkedHashMap<>();
        result.data().forEach((key, value) -> data.put(key, String.valueOf(value)));
        return new Acted(result.ok(), result.failureCode(), result.message(), data);
    }

    /** 对一个已打开的机器执行语义动作；菜单作用域的动作要求菜单仍属于这台机器。 */
    public record Act(
            @Doc("Action id, e.g. digital_miner.set_radius.") String action,
            @Doc("Dimension id; omit for the dimension you are in.") Optional<String> dimension,
            @Doc("Block x.") int x,
            @Doc("Block y.") int y,
            @Doc("Block z.") int z,
            @Doc("New radius for set_radius.") Optional<Integer> radius,
            @Doc("New min Y for set_y_range.") Optional<Integer> min_y,
            @Doc("New max Y for set_y_range.") Optional<Integer> max_y,
            @Doc("Exact item id for add_item_filter.") Optional<String> item,
            @Doc("Item tag for add_tag_filter, e.g. c:ores.") Optional<String> tag,
            @Doc("Mod id for add_modid_filter.") Optional<String> mod_id,
            @Doc("Upgrade name for install_upgrade/remove_upgrade, e.g. speed.") Optional<String> upgrade,
            @Doc("Number of upgrades.") Optional<Integer> count) {}

    /** 动作结果；字段值统一转成字符串。 */
    public record Acted(boolean ok, String failure_code, String message, Map<String, String> data) {}

    @Fn("Act on a machine through its open menu; menu-scoped actions fail if the menu is closed or belongs to another block.")
    @Example("buddy.maps.act({action=\"digital_miner.set_radius\", x=120, y=64, z=-35, radius=8})")
    @Note("Open the machine first with buddy.use.block. Actions never write to a machine remotely.")
    public static Acted act(ServerCall call, Act args) {
        BuddyPlayer her = call.her();
        SubjectRef subject = subject(her, args.dimension(), args.x(), args.y(), args.z());
        Optional<MapsAction> found = MapsApi.action(subject, args.action());
        if (found.isEmpty()) {
            return new Acted(false, "no_action", "no action " + args.action() + " for " + subject.shortName(), Map.of());
        }
        MapsAction action = found.get();
        // A fake player always has its own InventoryMenu when no container is open.
        // Treating that as "a menu is open" made every action fail as wrong_menu.
        boolean menuOpen = her.containerMenu != null
                && her.containerMenu != her.inventoryMenu
                && her.containerMenu.stillValid(her);
        if (action.scope() == MapsActionScope.MENU) {
            if (!menuOpen) {
                return new Acted(false, "menu_closed", "open the machine menu first", Map.of());
            }
            if (!her.canInteractWithBlock(new net.minecraft.core.BlockPos(args.x(), args.y(), args.z()), 0.0)) {
                return new Acted(false, "out_of_reach", "move closer to the machine", Map.of());
            }
        }
        Map<String, Object> actionArgs = new LinkedHashMap<>();
        args.radius().ifPresent(value -> actionArgs.put("radius", value));
        args.min_y().ifPresent(value -> actionArgs.put("min_y", value));
        args.max_y().ifPresent(value -> actionArgs.put("max_y", value));
        args.item().ifPresent(value -> actionArgs.put("item", value));
        args.tag().ifPresent(value -> actionArgs.put("tag", value));
        args.mod_id().ifPresent(value -> actionArgs.put("mod_id", value));
        args.upgrade().ifPresent(value -> actionArgs.put("upgrade", value));
        args.count().ifPresent(value -> actionArgs.put("count", value));
        MapsContext context = new MapsContext(
                her.getUUID().toString(),
                her.getServer() == null ? "server" : her.getServer().getWorldData().getLevelName(),
                call.callId(),
                menuOpen,
                her.containerMenu,
                her);
        MapsActionResult result = MapsApi.act(context, subject, args.action(), actionArgs);
        Map<String, String> data = new LinkedHashMap<>();
        result.data().forEach((key, value) -> data.put(key, String.valueOf(value)));
        return new Acted(result.ok(), result.failureCode(), result.message(), data);
    }

    private static SubjectRef subject(BuddyPlayer her, Optional<String> dimension, int x, int y, int z) {
        String dim = dimension.orElseGet(() -> her.level().dimension().location().toString());
        return SubjectRef.block(
                her.getServer() == null ? "server" : her.getServer().getWorldData().getLevelName(),
                dim, x, y, z);
    }

    private static EventView view(MapsEvent event) {
        Map<String, String> data = new LinkedHashMap<>();
        event.data().forEach((key, value) -> data.put(key, String.valueOf(value)));
        return new EventView(true, "", "", event.type(), event.subject().shortName(), data);
    }

    private static void close(AutoCloseable closeable) {
        if (closeable == null) {
            return;
        }
        try {
            closeable.close();
        } catch (Exception ignored) {
            // 关闭订阅不影响已经交回的事件。
        }
    }
}
