package com.buddymc.buddy;

import com.buddymc.buddy.debug.PathDebugRenderer;
import com.buddymc.buddy.scan.BlockSearch;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

/**
 * Fabric entry point for the Buddy tool pack. Registers the tools and task
 * runners into Buddy API, then wires the server-tick work its tools
 * need (budget-sliced block scans, the off-thread pathfinder's chunk snapshots).
 * Buddy API itself (entity, agent loop, UI, network) is brought up by the
 * separate Buddy API mod, which Buddy depends on.
 */
public class BuddyContentFabric implements ModInitializer {

    @Override
    public void onInitialize() {
        boolean installed = BuddyContent.init();
        if (installed) {
            BuddyContent.registerNetwork();
        }

        // 内嵌的联动模组:装了目标模组才接上,没装当不存在。见 plugins.Builtin。
        com.buddymc.buddy.plugins.Builtin.registerAll();

        // Buddy 的自带内容(技能、Lua 模块、默认人设)和联动的一样经插件那扇门交出去:jar 里的 buddy/ 目录,
        // 服务器起来时同步进 config/buddy/server/。Buddy 是插件之一,没有特殊待遇。
        java.nio.file.Path content = ModJar.find("buddy");
        if (content == null) {
            throw new IllegalStateException("[buddy-content] no bundled buddy/ dir found in jar");
        }
        com.buddymc.buddy.api.BuddyPlugins.register(com.buddymc.buddy.api.BuddyPlugins.BUDDY, buddy -> buddy.bundleContent(content));

        // 排程机器的心跳随机器归了 Buddy API;Buddy 只 tick 自己的工具配套。
        // Advance budget-sliced block searches each tick (and sweep their shared index).
        if (installed) {
            ServerTickEvents.END_SERVER_TICK.register(BlockSearch::tick);
            // 寻路调试:把在走的同伴的路发给开了调试的玩家
            ServerTickEvents.END_SERVER_TICK.register(PathDebugRenderer::serverTick);
        }

        Constants.LOG.info("Buddy content initialised on Fabric.");
    }
}
