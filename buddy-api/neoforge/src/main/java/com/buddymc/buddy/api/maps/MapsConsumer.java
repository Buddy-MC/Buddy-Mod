package com.buddymc.buddy.api.maps;

import com.buddymc.buddy.api.BuddyPlugins;

/**
 * 把可选的 maps-api 观察入口接到 Buddy 的脚本 API。
 *
 * <p>只有 maps-api 模组存在时才会加载本类；没有它时 Buddy 完全不注册
 * {@code maps} 组，也不会因为缺类而启动失败。
 */
public final class MapsConsumer {

    private MapsConsumer() {}

    public static void install() {
        BuddyPlugins.registerHost(buddy -> buddy.api("maps",
                "Read-only MAPS Part II observations. Available only when the maps-api mod is installed.",
                MapsTools.class));
    }
}
