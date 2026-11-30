package com.buddymc.buddy.api.client.chat;

import com.buddymc.buddy.api.client.agent.BuddyRoster;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 旁观模式下按轮盘键（R）依次切换同伴视角。
 *
 * <p>不自己动摄像机：发原版 {@code /spectate}，让服务端按旁观者规则切。
 * 中文名在命令参数里不稳，统一用 UUID 选择器。
 */
public final class SpectateCycle {

    private static UUID last;

    private SpectateCycle() {}

    public static void next() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.connection == null) return;

        java.util.List<BuddyRoster.Entry> entries = BuddyRoster.instance().entries();
        if (entries.isEmpty()) return;

        int index = -1;
        if (last != null) {
            for (int i = 0; i < entries.size(); i++) {
                if (entries.get(i).uuid().equals(last)) {
                    index = i;
                    break;
                }
            }
        }
        BuddyRoster.Entry target = entries.get((index + 1) % entries.size());
        last = target.uuid();
        String name = target.name() == null || target.name().isBlank()
                ? target.uuid().toString() : target.name();
        name = name.replace("\\", "\\\\").replace("\"", "\\\"");

        if (!mc.player.isSpectator()) {
            mc.player.connection.sendCommand("gamemode spectator");
        }
        // 中文名在未加引号的选择器里会在第一个汉字处截断；必须用带引号的选择器。
        // 也不要用 mc.level 过滤：GPT 可能已经不在当前维度的客户端实体表里。
        mc.player.connection.sendCommand(
                "spectate @a[name=\"" + name + "\",limit=1]");
    }

    public static void backToSelf() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.connection == null) return;
        last = null;
        mc.player.connection.sendCommand("gamemode creative");
    }

    public static void clear() {
        last = null;
    }
}
