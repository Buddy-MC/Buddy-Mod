package com.buddymc.buddy.api;

/**
 * 一个 Buddy 插件:拿到 {@link BuddyApi},把自己要挂的东西挂上去。
 *
 * <pre>{@code
 * public MyMod() {
 *     BuddyPlugins.register("mymod", buddy -> {
 *         buddy.registerCommands("machine", "What your mod lets her do.", group -> { ... });
 *         buddy.bundleContent(myBuddyRoot());
 *         buddy.on(CompanionEvent.SPAWN, body -> ...);
 *     });
 * }
 * }</pre>
 *
 * <p>在你自己模组的构造期调用 {@link BuddyPlugins#register} 即可,不必关心 Buddy
 * 那边初始化到哪一步了——晚到的注册会在 Buddy API 就绪时补上。
 */
@FunctionalInterface
public interface BuddyPlugin {

    /**
     * @param buddy 扩展 Buddy 的那扇门
     */
    void setup(BuddyApi buddy);
}
