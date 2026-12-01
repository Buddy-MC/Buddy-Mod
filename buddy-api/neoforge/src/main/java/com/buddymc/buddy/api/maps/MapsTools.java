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
import com.buddymc.maps.api.MapsApi;
import com.buddymc.maps.api.MapsEvent;
import com.buddymc.maps.api.MapsObservation;
import com.buddymc.maps.api.SubjectRef;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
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
