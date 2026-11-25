package com.buddymc.buddy.msp;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import java.util.stream.Stream;

/** 共享目录发现：1 秒扫一次，发现没连上的 tcp 端点就拨号（每 peer 至少间隔 5 秒）。 */
public final class MspDiscovery {
    public interface Dialer {
        void dial(String nodeId, String host, int port);
    }

    private final Path nodesDir;
    private final String selfId;
    private final List<String> allowPeers;
    private final Predicate<String> connected;
    private final Dialer dialer;
    private final long pollMs;
    private final long staleMs;
    private final ScheduledExecutorService scheduler;
    private final Map<String, Long> lastDial = new ConcurrentHashMap<>();

    public MspDiscovery(Path nodesDir, String selfId, List<String> allowPeers,
                        Predicate<String> connected, Dialer dialer) {
        this(nodesDir, selfId, allowPeers, connected, dialer, 1000L, 30_000L);
    }

    public MspDiscovery(Path nodesDir, String selfId, List<String> allowPeers,
                        Predicate<String> connected, Dialer dialer, long pollMs, long staleMs) {
        this.nodesDir = nodesDir;
        this.selfId = selfId;
        this.allowPeers = allowPeers;
        this.connected = connected;
        this.dialer = dialer;
        this.pollMs = Math.max(200L, pollMs);
        this.staleMs = Math.max(1000L, staleMs);
        this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "buddy-msp-discovery");
            t.setDaemon(true);
            return t;
        });
    }

    public void start() {
        scheduler.scheduleWithFixedDelay(this::scan, 0L, pollMs, TimeUnit.MILLISECONDS);
    }

    public void stop() {
        scheduler.shutdownNow();
    }

    private void scan() {
        if (!Files.isDirectory(nodesDir)) return;
        long now = System.currentTimeMillis();
        try (Stream<Path> files = Files.list(nodesDir)) {
            files.filter(p -> p.getFileName().toString().endsWith(".json")).forEach(p -> {
                try {
                    String text = Files.readString(p, StandardCharsets.UTF_8);
                    JsonObject o = JsonParser.parseString(text).getAsJsonObject();
                    JsonElement idEl = o.get("node_id");
                    if (idEl == null || !idEl.isJsonPrimitive()) return;
                    String id = idEl.getAsString();
                    if (id.equals(selfId) || !allowPeers.isEmpty() && !allowPeers.contains(id)) return;
                    if (connected.test(id)) return;
                    JsonElement tsEl = o.get("timestamp");
                    if (tsEl != null && tsEl.isJsonPrimitive() && tsEl.getAsJsonPrimitive().isNumber()) {
                        long age = now - (long) (tsEl.getAsDouble() * 1000.0);
                        if (age > staleMs) return;
                    }
                    JsonObject endpoint = o.getAsJsonObject("endpoint");
                    if (endpoint == null) return;
                    JsonElement type = endpoint.get("transport_type");
                    if (type == null || !"tcp".equals(type.getAsString())) return;
                    JsonObject address = endpoint.getAsJsonObject("address");
                    if (address == null) return;
                    String host = address.get("host").getAsString();
                    int port = address.get("port").getAsInt();
                    if (host == null || host.isBlank() || "0.0.0.0".equals(host) || "::".equals(host)) {
                        host = "127.0.0.1";
                    }
                    long prev = lastDial.getOrDefault(id, 0L);
                    if (now - prev < 5000L) return;
                    lastDial.put(id, now);
                    String dialHost = host;
                    Thread.ofVirtual().name("buddy-msp-dial-" + id).start(() -> {
                        try {
                            dialer.dial(id, dialHost, port);
                        } catch (RuntimeException ignored) {
                        }
                    });
                } catch (IOException | RuntimeException ignored) {
                    // 半个文件/坏声明：下一轮再看
                }
            });
        } catch (IOException ignored) {
        }
    }
}
