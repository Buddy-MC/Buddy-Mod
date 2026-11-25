package com.buddymc.buddy.api.task.chain;

import com.buddymc.buddy.api.entity.CompanionSpeech;
import com.buddymc.buddy.api.entity.BuddyPlayer;
import com.buddymc.buddy.api.task.Task;
import com.buddymc.buddy.api.task.TaskState;
import com.buddymc.buddy.api.task.reflex.Reflex;
import net.minecraft.server.level.ServerPlayer;

/**
 * 说话看人——Buddy API 自带的唯一姿态链:大脑在输出(思考/生成/跑工具/语音在播,
 * 客户端经 SpeakingStatePayload 报状态)且眼前的主人({@code BuddyPlayer#keeperAtHand})在近旁时,身体停下面向他;
 * 其余时刻恒休眠。排在当前任务之下(第 4 层):任务在跑时自然让位
 * (挖着矿说话不回头,合理),任何反射更是随时抢得走。
 */
public final class SpeakingLookChain implements Task, Reflex {

    private static final int LOOK_RANGE = 16;

    @Override
    public boolean canRun(BuddyPlayer companion) {
        if (!CompanionSpeech.isSpeaking(companion.getUUID())) return false;
        ServerPlayer owner = companion.keeperAtHand();
        return owner != null && owner.level() == companion.level()
                && companion.blockPosition().closerThan(owner.blockPosition(), LOOK_RANGE);
    }

    @Override
    public TaskState tick(BuddyPlayer companion) {
        ServerPlayer owner = companion.keeperAtHand();
        if (owner == null) return TaskState.RUNNING;
        companion.controls().stop();
        companion.look().at(owner.getEyePosition());
        return TaskState.RUNNING;
    }

    @Override
    public void stop(BuddyPlayer companion, StopReason why) {}

    @Override
    public String name() {
        return "speaking_look";
    }

    @Override
    public String id() {
        return name();
    }

    @Override
    public String describe() {
        return "you stop and face your owner while speaking";
    }
}
