package com.buddymc.buddy.msp;

import com.buddymc.buddy.api.home.Home;
import com.buddymc.buddy.api.store.JsonDoc;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** config/<root>/client/msp/msp_node.json */
public record MspConfig(boolean enabled,
                        String nodeId,
                        String host,
                        int port,
                        String nodesDir,
                        List<String> allowPeers,
                        int maxFrameBytes,
                        int syncWaitMs,
                        long stallAfterMs,
                        long autoCancelMs,
                        boolean cancelOnRelease,
                        String claimToken,
                        boolean autoSuffix) {

    public static final String FILE = "msp_node.json";

    public static MspConfig defaults() {
        return new MspConfig(false, "buddy", "127.0.0.1", 8766, "",
                List.of(), 16 * 1024 * 1024, 4000, 60_000L, 0L, true, "", true);
    }

    public static MspConfig load(Home home) {
        JsonDoc doc = new JsonDoc(home.file(FILE), JsonDoc.Format.of(1), home.io());
        JsonObject o;
        try {
            o = doc.read().orElse(null);
        } catch (RuntimeException bad) {
            return defaults();
        }
        if (o == null) {
            MspConfig def = defaults();
            def.save(home);
            return def;
        }
        try {
            MspConfig d = defaults();
            List<String> peers = new ArrayList<>();
            JsonElement ap = o.get("allow_peers");
            if (ap != null && ap.isJsonArray()) {
                for (JsonElement e : ap.getAsJsonArray()) {
                    if (e.isJsonPrimitive()) peers.add(e.getAsString());
                }
            }
            return new MspConfig(
                    bool(o, "enabled", d.enabled()),
                    str(o, "node_id", d.nodeId()),
                    str(o, "host", d.host()),
                    clamp(intg(o, "port", d.port()), 0, 65535),
                    str(o, "nodes_dir", d.nodesDir()),
                    List.copyOf(peers),
                    clamp(intg(o, "max_frame_bytes", d.maxFrameBytes()), 64 * 1024, 64 * 1024 * 1024),
                    clamp(intg(o, "sync_wait_ms", d.syncWaitMs()), 200, 30_000),
                    Math.max(0L, longg(o, "stall_after_ms", d.stallAfterMs())),
                    Math.max(0L, longg(o, "auto_cancel_ms", d.autoCancelMs())),
                    bool(o, "cancel_on_release", d.cancelOnRelease()),
                    str(o, "claim_token", d.claimToken()),
                    bool(o, "auto_suffix", d.autoSuffix()));
        } catch (RuntimeException bad) {
            return defaults();
        }
    }

    /** Effective copy with a different node id (used by the per-instance suffix). */
    public MspConfig withNodeId(String id) {
        return new MspConfig(enabled, id, host, port, nodesDir, allowPeers,
                maxFrameBytes, syncWaitMs, stallAfterMs, autoCancelMs,
                cancelOnRelease, claimToken, autoSuffix);
    }

    public void save(Home home) {
        JsonObject o = new JsonObject();
        o.addProperty("enabled", enabled);
        o.addProperty("node_id", nodeId);
        o.addProperty("host", host);
        o.addProperty("port", port);
        o.addProperty("nodes_dir", nodesDir);
        JsonArray peers = new JsonArray();
        for (String p : allowPeers) peers.add(p);
        o.add("allow_peers", peers);
        o.addProperty("max_frame_bytes", maxFrameBytes);
        o.addProperty("sync_wait_ms", syncWaitMs);
        o.addProperty("stall_after_ms", stallAfterMs);
        o.addProperty("auto_cancel_ms", autoCancelMs);
        o.addProperty("cancel_on_release", cancelOnRelease);
        o.addProperty("claim_token", claimToken);
        o.addProperty("auto_suffix", autoSuffix);
        new JsonDoc(home.file(FILE), JsonDoc.Format.of(1), home.io()).write(o);
    }

    public Path nodesPath() {
        if (nodesDir != null && !nodesDir.isBlank()) return Path.of(nodesDir);
        return Path.of(System.getProperty("user.home", "."), ".msp", "nodes");
    }

    public boolean allows(String peerId) {
        return allowPeers.isEmpty() || allowPeers.contains(peerId);
    }

    public boolean loopback() {
        return "127.0.0.1".equals(host) || "::1".equals(host) || "localhost".equals(host);
    }

    private static String str(JsonObject o, String key, String def) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString() ? e.getAsString() : def;
    }

    private static boolean bool(JsonObject o, String key, boolean def) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean() ? e.getAsBoolean() : def;
    }

    private static int intg(JsonObject o, String key, int def) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsInt() : def;
    }

    private static long longg(JsonObject o, String key, long def) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsLong() : def;
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
