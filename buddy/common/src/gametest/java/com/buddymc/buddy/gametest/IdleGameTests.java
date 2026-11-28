package com.buddymc.buddy.gametest;

import com.buddymc.buddy.api.entity.BuddyPlayer;
import com.buddymc.buddy.api.entity.CompanionFactory;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;

import static com.buddymc.buddy.gametest.GameTestKit.*;

/**
 * 第 4 层空闲姿态（{@code IdleLookPose}）：没有任务时站着、缓慢转头四处看；身体位置不动，
 * 只动视线。任务/反射一来，{@code TaskSelector} 就换赢家，这里不需要任何拆卸。
 *
 * <p>这里只守“空着的时候真的会动”；让位是调度器第 1–3 层的天然顺序，另有任务测试覆盖。
 */
public class IdleGameTests {

    /** 空闲批：和平难度 + 正午，避免生存链（喝水/逃跑）抢走身体。 */
    @BeforeBatch(batch = "buddy_idle")
    public static void prepareIdleBatch(ServerLevel level) {
        settleWorld(level, Difficulty.PEACEFUL, NOON);
    }

    @GameTest(template = "floor16", timeoutTicks = 200, batch = "buddy_idle")
    public static void idle_look_turns_when_idle(GameTestHelper helper) {
        BuddyPlayer companion = spawnAt(helper, "gametest_idler", new BlockPos(4, 2, 4), false);
        float startYaw = companion.getYRot();
        succeedWhen(helper, () -> {
            float turned = Math.abs(Mth.wrapDegrees(companion.getYRot() - startYaw));
            helper.assertTrue(turned > 5f,
                    "the idle look pose never turned the body (yaw stayed " + companion.getYRot() + ")");
            CompanionFactory.despawn(helper.getLevel().getServer(), companion);
        });
    }
}
