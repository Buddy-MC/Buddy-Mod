package com.buddymc.buddy.api.client;

import com.buddymc.buddy.api.Constants;
import com.buddymc.buddy.api.client.agent.BuddyRoster;
import com.buddymc.buddy.api.client.chat.ChatDisplayModes;
import com.buddymc.buddy.api.client.chat.RawMessageMode;
import com.buddymc.buddy.api.client.data.ClientBuddyState;
import com.buddymc.buddy.api.client.data.ClientBuddyLocations;
import com.buddymc.buddy.api.client.hud.SpeechBubbles;
import com.buddymc.buddy.api.network.ClientPayloadSink;
import com.buddymc.buddy.api.network.payload.ClientUiActionPayload;
import com.buddymc.buddy.api.network.payload.CompanionListPayload;
import com.buddymc.buddy.api.network.payload.BuddyStatePayload;
import com.buddymc.buddy.api.network.payload.BuddyLocationsPayload;

import java.util.UUID;

/**
 * 下行 payload 的客户端处理体——record 与编解码器留在主源码集,处理体
 * 住在这儿,客户端入口启动时 {@link #install()} 挂进
 * {@link ClientPayloadSink}。全部在客户端主线程被调用(网络层保证)。
 */
public final class ClientPayloadHandlers {

    private ClientPayloadHandlers() {}

    /**
     * 客户端入口调用一次,把全部处理体挂进主源码集的挂点。
     *
     * <p><b>这里只挂处理体</b>——需要客户端真的起来的活不属于这儿:模组构造在 datagen
     * 里同样会跑,那时 {@code Minecraft.getInstance()} 还是 null。那类事挂到各 loader 的
     * 客户端启动钩子上。
     */
    public static void install() {
        ClientPayloadSink.companionList = ClientPayloadHandlers::handleCompanionList;
        ClientPayloadSink.consent = com.buddymc.buddy.api.client.consent.ConsentCards::accept;
        // 身体状态只给物品页画(ClientBuddyState);大脑经座位向服务端要身体的样子,不吃这一包
        ClientPayloadSink.state = p ->
                ClientBuddyState.update(p.uuid(), com.buddymc.buddy.api.agent.request.BodySnapshot.of(p,
                        System.currentTimeMillis()));
        ClientPayloadSink.locations = ClientPayloadHandlers::handleLocations;
        ClientPayloadSink.uiAction = ClientPayloadHandlers::handleUiAction;
        ClientPayloadSink.seat = com.buddymc.buddy.api.client.seat.ClientSeats::received;
        com.buddymc.buddy.api.client.agent.ClientCompanions.install();
    }

    private static void handleCompanionList(CompanionListPayload p) {
        java.util.Map<UUID, String> before = new java.util.HashMap<>();
        for (BuddyRoster.Entry e : BuddyRoster.instance().entries()) before.put(e.uuid(), e.name());

        java.util.List<BuddyRoster.Entry> snapshot = new java.util.ArrayList<>();
        java.util.Set<UUID> onRoster = new java.util.LinkedHashSet<>();
        for (CompanionListPayload.Entry e : p.companions()) {
            snapshot.add(new BuddyRoster.Entry(e.uuid(), e.name(), e.creative(), e.outside(), e.keepers()));
            onRoster.add(e.uuid());
        }
        BuddyRoster.instance().replaceAll(p.worldId(), snapshot);
        com.buddymc.buddy.api.client.seat.ClientSeats.sit(
                com.buddymc.buddy.api.client.agent.ClientCompanions.viewer(), BuddyRoster.instance());

        // 遣散的那只在服务端的家、会话里的位置都由服务端收;这里只放掉我们这头她的视图
        for (UUID gone : before.keySet()) {
            if (!onRoster.contains(gone)) {
                com.buddymc.buddy.api.client.agent.ClientCompanions.forget(gone);
            }
        }
    }

    private static void handleLocations(BuddyLocationsPayload p) {
        long now = System.currentTimeMillis();
        for (BuddyLocationsPayload.Snapshot s : p.snapshots()) {
            ClientBuddyLocations.update(s.uuid(), new ClientBuddyLocations.Snapshot(
                    s.found(), s.loaded(), s.x(), s.y(), s.z(), s.dimension(), s.hp(), s.maxHp(), now));
        }
    }

    private static void handleUiAction(ClientUiActionPayload p) {
        switch (p.action()) {
            case OPEN_SETTINGS -> com.buddymc.buddy.api.client.screen.BuddyScreen.openSettings();
            case DEBUG_TEXT_ON -> ChatDisplayModes.set(new RawMessageMode());
            case DEBUG_TEXT_OFF -> ChatDisplayModes.set(null);
        }
    }
}
