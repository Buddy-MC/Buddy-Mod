package com.buddymc.buddy.api;

import com.buddymc.buddy.api.network.BuddyNetwork;
import com.buddymc.buddy.api.platform.NeoForgeBuddyConfig;
import com.buddymc.buddy.api.platform.NeoForgeNetworkChannel;
import com.buddymc.buddy.api.platform.PlayerSessions;
import com.buddymc.buddy.api.platform.Services;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

@Mod(Constants.MOD_ID)
public class BuddyMod {

    public BuddyMod(IEventBus eventBus, ModContainer container) {
        eventBus.addListener(BuddyMod::registerPayloads);

        // Register the TOML config spec — NeoForge handles file creation +
        // hot-reload from this point on. SPEC is built lazily in the
        // NeoForgeBuddyConfig static initialiser so referencing it here is
        // safe (no I/O happens until the world loads).
        container.registerConfig(ModConfig.Type.COMMON, NeoForgeBuddyConfig.SPEC);

        // Queue payload registrations into NeoForgeNetworkChannel; the queue
        // flushes when RegisterPayloadHandlersEvent fires (see below).
        BuddyNetwork.register();

        // Dev: /buddy_summon — create a companion fake player at the caller.
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.RegisterCommandsEvent e) ->
                com.buddymc.buddy.api.entity.BuddyCommands.register(e.getDispatcher()));
        // When an owner logs in, bring their dormant companions back.
        NeoForge.EVENT_BUS.addListener(BuddyMod::onPlayerLoggedIn);
        NeoForge.EVENT_BUS.addListener(BuddyMod::onPlayerLoggedOut);
        NeoForge.EVENT_BUS.addListener(BuddyMod::onPlayerChangedDimension);
        // 聊天栏切进了会话的玩家,他打的字进会话、不广播到公屏(见 ChatBar)
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.ServerChatEvent e) -> {
            if (com.buddymc.buddy.api.talk.ChatBar.take(e.getPlayer(), e.getRawText())) {
                e.setCanceled(true);
            }
        });
        // 排程机器的心跳:每 tick 驱动全部同伴的竞价/任务/收尾。
        // 挂 Pre(实体更新之前):任务→导航→执行器落下的移动/按键输入由
        // 本 tick 的实体物理立即消费——"在位置 P 做的决策作用于从 P 出发
        // 的这一步",不产生一 tick 的输入滞后(潜行/松跳等边缘时机全靠它)。
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.tick.ServerTickEvent.Pre e) ->
                com.buddymc.buddy.api.task.CompanionTickDispatcher.tick(e.getServer()));

        // 服务器停了：属于那个世界的进程内状态一起作废。单人「退出存档」不结束进程，
        // 静态表会原封不动活到下一个存档——谁持有谁在自己那边报到，见 ServerLifecycle。
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStartedEvent e) ->
                com.buddymc.buddy.api.platform.ServerLifecycle.fireStarted(e.getServer()));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent e) ->
                com.buddymc.buddy.api.platform.ServerLifecycle.fireStopped());
        // /reload:磁盘上手改的库、钥匙串、设置重新读(服务器起好之前的那次装载 fireReloaded 不理)
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.AddReloadListenerEvent e) ->
                e.addListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener) manager ->
                        com.buddymc.buddy.api.platform.ServerLifecycle.fireReloaded()));

        CommonClass.init();
        installOptionalMapsConsumer();
        Constants.LOG.info("Buddy mod initialised on NeoForge.");
    }

    /**
     * maps-api 是可选模组。这里用反射加载消费者，避免它缺席时 Buddy 在
     * 类验证阶段因为缺 maps-api 类型而启动失败。
     */
    private static void installOptionalMapsConsumer() {
        if (!net.neoforged.fml.ModList.get().isLoaded("maps_api")) {
            return;
        }
        try {
            Class.forName("com.buddymc.buddy.api.maps.MapsConsumer")
                    .getMethod("install")
                    .invoke(null);
        } catch (ReflectiveOperationException | LinkageError failure) {
            Throwable cause = failure instanceof java.lang.reflect.InvocationTargetException invocation
                    && invocation.getCause() != null ? invocation.getCause() : failure;
            Constants.LOG.warn("[buddy] maps-api is loaded but its Buddy consumer could not be installed: {}",
                    cause.toString(), cause);
        }
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        if (Services.network() instanceof NeoForgeNetworkChannel ch) {
            ch.flushPending(event);
        }
    }

    private static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PlayerSessions.joined(player);
        }
    }

    private static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PlayerSessions.left(player);
        }
    }

    private static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PlayerSessions.changedDimension(player);
        }
    }
}
