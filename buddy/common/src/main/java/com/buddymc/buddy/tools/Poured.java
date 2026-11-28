package com.buddymc.buddy.tools;

import com.buddymc.buddy.api.sdk.BlockAt;
import com.buddymc.buddy.api.sdk.Doc;
import net.minecraft.core.BlockPos;

/**
 * 倒一桶交回的值:{@code buddy.use.fluid} 的结果——液体该落在哪一格、那一格此刻是什么、到底成了没有。
 *
 * <p>比 {@link Clicks.Clicked} 多两样:{@link #now}(那一格此刻的方块)与 {@link #placed}(液体是不是真成了源)。
 * 点一下被游戏接受不等于液体留下来了——桶自己沿视线打的那一条一旦落在别处,点击照样被接受——所以这两样单独说,
 * 让她不用再花一次 {@code buddy.scan.block} 去核。
 */
@Doc("What pouring a bucket did.")
public record Poured(
        @Doc("The cell the fluid was poured into.") BlockPos cell,
        @Doc("The block in that cell right after the pour, e.g. minecraft:water.") BlockAt now,
        @Doc("Whether that cell now holds the fluid as a source; a waterlogged block counts.") boolean placed,
        @Doc("Whether the game accepted the click. A pour can be accepted and still not stay: placed says what "
                + "actually stands there.") boolean accepted) {

    public Poured {
        cell = cell.immutable();
    }
}
