package com.buddymc.buddy.tools;

import com.buddymc.buddy.script.ApiError;
import com.buddymc.buddy.script.ErrorKind;
import com.buddymc.buddy.api.area.Cells;
import com.buddymc.buddy.api.entity.Stacks;
import com.buddymc.buddy.api.sdk.Call;
import com.buddymc.buddy.api.sdk.EntityRef;
import com.buddymc.buddy.api.sdk.ServerCall;
import com.buddymc.buddy.api.sdk.Target;
import com.buddymc.buddy.task.MouseButton;
import com.buddymc.buddy.task.dig.DigCompanionTask;
import com.buddymc.buddy.task.dig.DigTaskRecord;
import com.buddymc.buddy.task.interact.InteractAtTaskRecord;
import com.buddymc.buddy.task.interact.PourFluidTaskRecord;
import com.buddymc.buddy.task.interact.InteractEntityTaskRecord;
import com.buddymc.buddy.api.entity.BuddyPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 按键与挖的活:{@code buddy.work.dig} 与 {@code buddy.use.block/item/entity/hit} 各自认参数、造一件活,活的名字、调用 id 与期限的起点
 * 取自那次调用({@link ServerCall})。
 */
public final class BlockActionOps {

    /** dig 一次至多挖几格:帮助与快捷工具的 schema 写的范围就是它;读参数不查范围,受理时按它夹。 */
    public static final int MAX_DIG_COUNT = 256;

    /**
     * {@code dig}:挖点名的几格里要挖的,她站在原地手够得着的那些;{@code count} 可选,至多挖几格。点名的 Block 带着当时那里的方块,
     * 那一格换了别的就不挖;一格要挖的都没有(都是空气流体,或点名的方块都变了)当场拒收,工具结果直接说明——不先回"已受理"再在后台
     * 失败。手够不够得着在任务受理之前的准备里判({@link DigCompanionTask})。
     *
     * @param targets 点名的几格
     */
    public static DigTaskRecord dig(ServerCall src, List<Target> targets, Integer count) {
        BuddyPlayer her = src.her();
        Level level = her.level();
        List<BlockPos> plain = new ArrayList<>();
        Map<BlockPos, BlockState> named = new LinkedHashMap<>();
        for (Target target : targets) {
            if (target.block() == null) {
                plain.add(target.cell());
            } else {
                named.put(target.cell(), target.block().defaultBlockState());
            }
        }
        Cells cells = Cells.of(plain).union(Cells.seen(named, level.getGameTime()));
        String what = targets.size() == 1 ? com.buddymc.buddy.api.sdk.LuaCodecs.literal(targets.get(0))
                : "the " + targets.size() + " given";
        Set<Block> kinds = new LinkedHashSet<>();
        Set<Block> scannedKinds = new LinkedHashSet<>();
        cells.forEach((x, y, z, seen) -> {
            BlockState now = level.getBlockState(new BlockPos(x, y, z));
            if (seen != null) {
                scannedKinds.add(seen.state().getBlock());
            }
            if (DigTaskRecord.wants(seen, now)) {
                kinds.add(now.getBlock());
            }
        });
        // 点名的格里已经没有要挖的了:不是写错,是那些东西不在了
        if (kinds.isEmpty()) {
            if (!scannedKinds.isEmpty()) {
                throw new ApiError(ErrorKind.NOT_FOUND, "the blocks given are all gone or have changed since they were "
                        + "seen, so I did not start", Call.of("buddy.scan.blocks", ids(scannedKinds).toArray()));
            }
            throw new ApiError(ErrorKind.NOT_FOUND, "the " + cells.size() + " cell(s) given hold nothing to dig — air "
                    + "or fluid — so I did not start", null);
        }
        int until = count == null ? DigTaskRecord.ALL : Math.clamp(count, 1, MAX_DIG_COUNT);
        return new DigTaskRecord(src, level.getGameTime(), cells, kinds, until, labelFor(kinds), what);
    }

    /** 方块 id。 */
    private static List<String> ids(Set<Block> blocks) {
        return blocks.stream().map(b -> BuiltInRegistries.BLOCK.getKey(b).toString()).toList();
    }

    /** Short label for messages: the first target's path (e.g. "iron_ore"), "+N" if more. */
    private static String labelFor(Set<Block> targets) {
        Block first = targets.iterator().next();
        String path = BuiltInRegistries.BLOCK.getKey(first).getPath();
        return targets.size() == 1 ? path : path + "+" + (targets.size() - 1);
    }

    /**
     * {@code use block}({@code aim} 是那一格)与 {@code use item}({@code aim} 为 null,朝她此刻面对的方向)。
     *
     * @param holdTicks 按住几刻;0 是按一下
     * @param which     先拿到手上的那一种;用手上的为 null
     * @param sneak     按住潜行再点
     */
    public static InteractAtTaskRecord interactAt(ServerCall source, MouseButton button, BlockPos aim, int holdTicks,
                                                  Stacks.Which which, boolean sneak) {
        String bodyBound = InteractAtTaskRecord.bodyBoundReason(which == null ? null : which.item());
        if (bodyBound != null) {
            throw new ApiError(ErrorKind.BAD_ARGUMENT, bodyBound, null);
        }
        return new InteractAtTaskRecord(source, button, aim, holdTicks, which, sneak, false);
    }

    /**
     * {@code use fluid}:把一桶水或岩浆精确倒进 {@code cell}。{@code which} 是倒哪一叠,null 是手里的那一样。
     */
    public static PourFluidTaskRecord pourFluid(ServerCall source, BlockPos cell, Stacks.Which which) {
        return new PourFluidTaskRecord(source, cell, which);
    }

    /** {@code use entity}:参数同 {@link #interactAt},按的是那一只实体;{@code at} 是点在它身上的哪一点(相对位置),不指定为 null。 */
    public static InteractEntityTaskRecord interactEntity(ServerCall source, MouseButton button, EntityRef entity,
                                                          int holdTicks, Stacks.Which which, boolean sneak,
                                                          net.minecraft.world.phys.Vec3 at) {
        return new InteractEntityTaskRecord(source, button, entity, holdTicks, which, sneak, at, false);
    }
}
