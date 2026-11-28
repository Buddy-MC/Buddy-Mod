package com.buddymc.buddy.task.interact;

import com.buddymc.buddy.api.entity.Stacks;
import com.buddymc.buddy.api.sdk.ServerCall;
import com.buddymc.buddy.api.task.Activity;
import com.buddymc.buddy.api.task.TaskRecord;
import com.buddymc.buddy.tools.Poured;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/**
 * {@code buddy.use.fluid} 的记录:把一桶水或岩浆精确倒进点名的这一格。
 *
 * <p>与 {@code buddy.use.block} 的差别只在"落在哪":桶是物品自己在服务端沿视线打一条线,点名的格子只决定她朝哪边看;
 * 这份记录带的是<b>液体该到的那一格</b>({@link #cell}),由执行的任务找一个能把液体正好倒进这一格的面、转过去、
 * 用物品自己那条线验过再按。
 */
public final class PourFluidTaskRecord extends TaskRecord<Poured> {

    /** 覆盖走过去、转过去与几下重试。 */
    private static final long TIMEOUT_TICKS = 30 * 20;

    /** 这一桶装的是什么:认哪一件物品、倒的是哪种流体。 */
    public enum Kind {
        WATER(Items.WATER_BUCKET, Fluids.WATER, "water"),
        LAVA(Items.LAVA_BUCKET, Fluids.LAVA, "lava");

        /** 满桶那一件物品。 */
        public final Item bucket;
        /** 它装着的流体。 */
        public final Fluid fluid;
        /** 给模型看的那一个字。 */
        public final String word;

        Kind(Item bucket, Fluid fluid, String word) {
            this.bucket = bucket;
            this.fluid = fluid;
            this.word = word;
        }

        /** {@code item} 是哪一种满桶;不是(空桶、鱼桶、奶桶……)为 null。 */
        public static Kind of(Item item) {
            for (Kind kind : values()) {
                if (kind.bucket == item) {
                    return kind;
                }
            }
            return null;
        }

        /** 倒下去以后那一格应有的方块(源)。 */
        public BlockState source() {
            return fluid.defaultFluidState().createLegacyBlock();
        }
    }

    /** 液体该落在的这一格。 */
    public final BlockPos cell;
    /** 倒哪一叠;null 是手里的那一样。 */
    public final Stacks.Which which;

    public PourFluidTaskRecord(ServerCall source, BlockPos cell, Stacks.Which which) {
        super(source, source.her().level().getGameTime() + TIMEOUT_TICKS);
        this.cell = cell.immutable();
        this.which = which;
    }

    @Override
    public String describe() {
        String what = which == null ? ""
                : " " + BuiltInRegistries.ITEM.getKey(which.item()).getPath();
        return getToolName() + what + " @" + cell.getX() + "," + cell.getY() + "," + cell.getZ();
    }

    @Override
    public Activity activity() {
        return Activity.of("buddy.activity.click_block_right", cell.getX(), cell.getY(), cell.getZ());
    }
}
