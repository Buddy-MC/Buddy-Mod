package com.buddymc.buddy.api.program;

import com.buddymc.buddy.api.agent.inbox.EventQueue;
import com.buddymc.buddy.script.Invocation;
import com.buddymc.buddy.api.agent.loop.Program;
import com.buddymc.buddy.script.ScriptCall;
import com.buddymc.buddy.script.ScriptCatalog;
import com.buddymc.buddy.script.ScriptRun;
import com.buddymc.buddy.api.entity.BuddyPlayer;
import com.buddymc.buddy.api.event.BuddyEvents;
import com.buddymc.buddy.api.script.Modules;
import com.buddymc.buddy.api.sdk.ApiRegistry;
import com.buddymc.buddy.api.sdk.Dispatcher;

import java.util.function.Consumer;

/**
 * 一段在服务端跑的程序要的几样东西({@link Program.Port}),各交给负责那件事的部件:函数目录来自这段程序的模块({@link Modules})、
 * 读参数是 {@link Dispatcher#invocation}、执行调用是 {@link ProgramCalls}、认收尾是 {@link BuddyEvents#finishOf}。
 */
final class ProgramPort implements Program.Port {

    private final BuddyPlayer her;
    private final Modules modules;
    private final ProgramCalls calls;

    /** @param her 她的身体;没有世界的单测是 null */
    ProgramPort(BuddyPlayer her, Modules modules, ProgramCalls calls) {
        this.her = her;
        this.modules = modules;
        this.calls = calls;
    }

    @Override
    public ScriptCatalog catalog() {
        return ApiRegistry.catalog(modules);
    }

    @Override
    public Invocation invocation(ScriptRun.Call call) {
        return Dispatcher.invocation(call);
    }

    @Override
    public void dispatch(String callId, Invocation invocation, Consumer<String> done) {
        calls.execute(callId, invocation, done, () -> { });
    }

    @Override
    public ScriptCall.Finish finish(EventQueue.Entry entry) {
        return BuddyEvents.finishOf(entry);
    }

    /** 程序已经结束,它等的那件活的收尾才到:送给主人的大脑,在服务端主线程上。 */
    @Override
    public void forward(EventQueue.Entry entry) {
        her.getServer().execute(() -> BuddyEvents.deliver(her, entry));
    }

    @Override
    public long now() {
        return System.currentTimeMillis();
    }
}
