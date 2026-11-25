package com.buddymc.buddy;

import com.buddymc.buddy.debug.PathDebugRenderer;
import com.buddymc.buddy.api.task.CompanionTickDispatcher;
import com.buddymc.buddy.scan.BlockSearch;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.nio.file.Path;

/**
 * NeoForge entry point for the Buddy tool pack. Registers the tools and
 * task runners into Buddy API, then wires the server-tick work its
 * tools need (budget-sliced block scans, the off-thread pathfinder's chunk
 * snapshots). Buddy API itself is brought up by the separate Buddy API mod,
 * which Buddy depends on.
 */
@Mod(Constants.MOD_ID)
public class BuddyContentNeoForge {

    public BuddyContentNeoForge(IEventBus eventBus, ModContainer container) {
        boolean installed = BuddyContent.init();
        if (installed) {
            BuddyContent.registerNetwork();
        }

        // 内嵌的联动模组:装了目标模组才接上,没装当不存在。见 plugins.Builtin。
        com.buddymc.buddy.plugins.Builtin.registerAll(eventBus);

        if (installed) {
            NeoForge.EVENT_BUS.addListener(BuddyContentNeoForge::onServerTickPost);
        }
        // Buddy 的自带内容(技能、Lua 模块、默认人设)和联动的一样经插件那扇门交出去:jar 里的 buddy/ 目录,
        // 服务器起来时同步进 config/buddy/server/。Buddy 是插件之一,没有特殊待遇。
        declareBundledContent();

        Constants.LOG.info("Buddy content initialised on NeoForge.");
    }

    private static void declareBundledContent() {
        Path root = ModJar.find("buddy");
        if (root == null) {
            throw new IllegalStateException("[buddy-content] no bundled buddy/ dir found in jar");
        }
        com.buddymc.buddy.api.BuddyPlugins.register(com.buddymc.buddy.api.BuddyPlugins.BUDDY, buddy -> buddy.bundleContent(root));
    }

    private static void onServerTickPost(ServerTickEvent.Post event) {
        // 排程机器的心跳随机器归了 Buddy API;Buddy 只 tick 自己的工具配套。
        BlockSearch.tick(event.getServer());
        // 寻路调试:把在走的同伴的路发给开了调试的玩家。
        PathDebugRenderer.serverTick(event.getServer());
    }
}
