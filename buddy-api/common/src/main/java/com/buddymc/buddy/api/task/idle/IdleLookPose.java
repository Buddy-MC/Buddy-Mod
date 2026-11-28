package com.buddymc.buddy.api.task.idle;

import com.buddymc.buddy.api.config.IdleSettings;
import com.buddymc.buddy.api.entity.BuddyPlayer;
import com.buddymc.buddy.api.home.Homes;
import com.buddymc.buddy.api.task.Task;
import com.buddymc.buddy.api.task.TaskState;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;

import java.util.Random;

/**
 * 空闲时站着，缓慢地摇头/四处看，偶尔摆一下手。位置不动、不碰世界、不占任务槽。
 *
 * <p>这是 {@link com.buddymc.buddy.api.task.IdlePoses 第 4 层空闲姿态}的一个实现：只有反射、
 * 同步动作、当前任务都没有时才会被选中；任何一件活一来，调度器立刻换赢家，这里收到
 * {@link #stop}。它永远返回 {@link TaskState#RUNNING}（常驻姿态）。
 *
 * <p>节奏与开关在 {@code config/buddy/server/idle.json}（{@link IdleSettings}）；关掉后这里
 * 的 {@link #canRun} 直接 false，只剩内置的“说话看主人”。
 */
public final class IdleLookPose implements Task {

    private Random random;
    private IdleSettings settings;
    private boolean seeded;
    private long nextLookAt;
    private long nextSwingAt;
    private float targetYaw;
    private float targetPitch;

    @Override
    public boolean canRun(BuddyPlayer companion) {
        IdleSettings config = settings(companion);
        if (config == null || !config.enabled()) {
            return false;
        }
        return !companion.isDeadOrDying()
                && !companion.isSleeping()
                && !companion.isPassenger()
                && !companion.isFallFlying()
                && !companion.isInWater()
                && !companion.isInLava();
    }

    @Override
    public TaskState tick(BuddyPlayer companion) {
        IdleSettings config = settings(companion);
        if (config == null || !config.enabled()) {
            return TaskState.RUNNING;
        }
        seed(companion);
        long now = companion.level().getGameTime();
        companion.controls().stop();

        if (now >= nextLookAt) {
            targetYaw = Mth.wrapDegrees(companion.getYRot()
                    + (random.nextFloat() * 2f - 1f) * config.maxYawDegrees());
            targetPitch = Mth.clamp(
                    companion.getXRot() + (random.nextFloat() * 2f - 1f) * 15f,
                    config.minPitch(), config.maxPitch());
            int span = Math.max(1, config.lookMaxTicks() - config.lookMinTicks() + 1);
            nextLookAt = now + config.lookMinTicks() + random.nextInt(span);
        }

        // 平滑转头；位置不动。
        companion.look().steer(targetYaw, targetPitch);

        if (config.swingEveryTicks() > 0) {
            if (nextSwingAt == 0) {
                nextSwingAt = now + config.swingEveryTicks()
                        + random.nextInt(Math.max(1, config.swingEveryTicks() / 2));
            } else if (now >= nextSwingAt) {
                companion.swing(InteractionHand.MAIN_HAND);
                nextSwingAt = now + config.swingEveryTicks()
                        + random.nextInt(Math.max(1, config.swingEveryTicks() / 2));
            }
        }
        return TaskState.RUNNING;
    }

    @Override
    public void stop(BuddyPlayer companion, StopReason why) {
        companion.controls().stop();
    }

    @Override
    public String name() {
        return "idle_look";
    }

    private void seed(BuddyPlayer companion) {
        if (seeded) {
            return;
        }
        seeded = true;
        long seed = companion.getUUID().getMostSignificantBits()
                ^ companion.getUUID().getLeastSignificantBits();
        random = new Random(seed);
        nextLookAt = 0;
        nextSwingAt = 0;
        targetYaw = companion.getYRot();
        targetPitch = companion.getXRot();
    }

    private IdleSettings settings(BuddyPlayer companion) {
        if (settings != null) {
            return settings;
        }
        MinecraftServer server = companion.serverLevel().getServer();
        if (server == null) {
            return null;
        }
        settings = new IdleSettings(Homes.of(server).server());
        return settings;
    }
}
