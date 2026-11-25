package com.buddymc.buddy.tools.time;

import com.buddymc.buddy.api.BuddyApi;
import com.buddymc.buddy.task.wait.WaitTaskRecord;
import com.buddymc.buddy.api.sdk.Doc;
import com.buddymc.buddy.api.sdk.Example;
import com.buddymc.buddy.api.sdk.Fn;
import com.buddymc.buddy.api.sdk.Job;
import com.buddymc.buddy.api.sdk.Note;
import com.buddymc.buddy.api.sdk.SeeAlso;
import com.buddymc.buddy.api.sdk.ServerCall;

/**
 * {@code buddy.time}:让程序停一会儿。{@code wait} 是站着等的那一段身体活,和别的活一样占着身体、主人一喊停就停;等到某件事成立
 * 为止是 Lua 模块 {@code buddy.time.wait_until},一下一下地等着看。
 */
public final class TimeApi {

    private TimeApi() {}

    public static void install(BuddyApi buddy) {
        buddy.api("time", "Pausing your program: waiting a while where you stand.", TimeApi.class);
    }

    /** 等多久。 */
    public record Wait(@Doc("How long to wait, in seconds (0.05-600).") double seconds) {}

    @Fn("Stand where you are for a number of seconds, then go on.")
    @Example("buddy.time.wait(5)")
    // 一次至多等十分钟:再久的是 buddy.task.timer 的事,身体不必站着
    @Note("It holds your body like any job: your owner's stop ends it early, and a stopped wait raises interrupted. "
            + "Up to 600 seconds; for longer, buddy.task.timer reminds you without standing still.")
    @Note("Returns how many seconds you actually waited.")
    @SeeAlso("buddy.task.timer")
    public static Job<Double> wait(ServerCall call, Wait args) {
        return Job.of(new WaitTaskRecord(call, args.seconds()));
    }
}
