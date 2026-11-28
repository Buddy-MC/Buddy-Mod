package com.buddymc.buddy.api.config;

import com.buddymc.buddy.api.Constants;
import com.buddymc.buddy.api.home.Home;
import com.buddymc.buddy.api.store.JsonDoc;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

/**
 * 空闲姿态设置，{@code config/buddy/server/idle.json}。身体侧只读；文件不在就写一份缺省，
 * 让管理员知道有这些项。读不通时用缺省，不阻断服务器起来。
 *
 * <p>这是第 4 层空闲姿态（{@code IdlePoses}）的开关与节奏。关掉后只剩内置的“说话看主人”，
 * 任何任务/反射都不受影响。
 */
public final class IdleSettings {

    public static final String FILE = "idle.json";

    private final JsonDoc doc;
    private volatile boolean enabled;
    private volatile int lookMinTicks;
    private volatile int lookMaxTicks;
    private volatile int maxYawDegrees;
    private volatile int minPitch;
    private volatile int maxPitch;
    private volatile int swingEveryTicks;

    public IdleSettings(Home server) {
        this.doc = new JsonDoc(server.file(FILE), JsonDoc.Format.of(1), server.io());
        reload();
    }

    /** 重新读文件；文件不在就写一份缺省的。 */
    public synchronized void reload() {
        enabled = true;
        lookMinTicks = 40;
        lookMaxTicks = 140;
        maxYawDegrees = 60;
        minPitch = -20;
        maxPitch = 25;
        swingEveryTicks = 180;
        try {
            JsonObject root = doc.read().orElse(null);
            if (root == null) {
                doc.write(toJson());
                return;
            }
            enabled = bool(root, "enabled", enabled);
            lookMinTicks = integer(root, "lookMinTicks", lookMinTicks, 1, 6000);
            lookMaxTicks = integer(root, "lookMaxTicks", lookMaxTicks, lookMinTicks, 6000);
            maxYawDegrees = integer(root, "maxYawDegrees", maxYawDegrees, 0, 180);
            minPitch = integer(root, "minPitch", minPitch, -90, 90);
            maxPitch = integer(root, "maxPitch", maxPitch, minPitch, 90);
            swingEveryTicks = integer(root, "swingEveryTicks", swingEveryTicks, 0, 12000);
        } catch (RuntimeException unreadable) {
            Constants.LOG.warn("[buddy-idle] {} cannot be read, using defaults: {}", doc.file(), unreadable.toString());
        }
    }

    /** 总开关：false = 只剩“说话看主人”，空闲姿态完全不动作。 */
    public boolean enabled() {
        return enabled;
    }

    /** 两次换视线目标之间的最短 tick。 */
    public int lookMinTicks() {
        return lookMinTicks;
    }

    /** 两次换视线目标之间的最长 tick。 */
    public int lookMaxTicks() {
        return lookMaxTicks;
    }

    /** 相对当前朝向的最大偏航角（度）。 */
    public int maxYawDegrees() {
        return maxYawDegrees;
    }

    /** 俯仰下限（原版口径：向下为正，所以 -90 是抬头）。 */
    public int minPitch() {
        return minPitch;
    }

    /** 俯仰上限（向下为正）。 */
    public int maxPitch() {
        return maxPitch;
    }

    /** 每隔多少 tick 摆一次手；0 = 不摆。 */
    public int swingEveryTicks() {
        return swingEveryTicks;
    }

    private JsonObject toJson() {
        JsonObject root = new JsonObject();
        root.addProperty("enabled", enabled);
        root.addProperty("lookMinTicks", lookMinTicks);
        root.addProperty("lookMaxTicks", lookMaxTicks);
        root.addProperty("maxYawDegrees", maxYawDegrees);
        root.addProperty("minPitch", minPitch);
        root.addProperty("maxPitch", maxPitch);
        root.addProperty("swingEveryTicks", swingEveryTicks);
        return root;
    }

    private static boolean bool(JsonObject root, String key, boolean fallback) {
        return root.get(key) instanceof JsonPrimitive p && p.isBoolean() ? p.getAsBoolean() : fallback;
    }

    private static int integer(JsonObject root, String key, int fallback, int min, int max) {
        if (!(root.get(key) instanceof JsonPrimitive p) || !p.isNumber()) {
            return fallback;
        }
        return Math.max(min, Math.min(max, p.getAsInt()));
    }
}
