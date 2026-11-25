package com.buddymc.buddy.msp;

import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** 共享目录宣告：&lt;nodesDir&gt;/&lt;nodeId&gt;.json，5 秒续租，停止时撤回。 */
public final class MspPresence {
    private final Path nodesDir;
    private final String nodeId;
    private final long renewMs;
    private final ScheduledExecutorService scheduler;
    private final AtomicBoolean stopped = new AtomicBoolean();
    private volatile String host;
    private volatile int port;

    public MspPresence(Path nodesDir, String nodeId) {
        this(nodesDir, nodeId, 5000L);
    }

    public MspPresence(Path nodesDir, String nodeId, long renewMs) {
        this.nodesDir = nodesDir;
        this.nodeId = nodeId;
        this.renewMs = Math.max(200L, renewMs);
        this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "buddy-msp-presence");
            t.setDaemon(true);
            return t;
        });
    }

    public void announce(String host, int port) {
        this.host = host;
        this.port = port;
        try {
            Files.createDirectories(nodesDir);
        } catch (IOException ignored) {
            return;
        }
        writeOnce();
        scheduler.scheduleAtFixedRate(this::writeOnce, renewMs, renewMs, TimeUnit.MILLISECONDS);
    }

    private void writeOnce() {
        if (stopped.get()) return;
        String h = host;
        int p = port;
        if (h == null) return;
        JsonObject decl = new JsonObject();
        decl.addProperty("node_id", nodeId);
        JsonObject endpoint = new JsonObject();
        endpoint.addProperty("transport_type", "tcp");
        JsonObject address = new JsonObject();
        address.addProperty("host", h);
        address.addProperty("port", p);
        endpoint.add("address", address);
        decl.add("endpoint", endpoint);
        decl.addProperty("timestamp", System.currentTimeMillis() / 1000.0);
        Path target = nodesDir.resolve(nodeId + ".json");
        Path tmp = nodesDir.resolve(nodeId + ".json.tmp");
        try {
            Files.writeString(tmp, decl.toString(), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException atomicFailed) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ignored) {
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignoredToo) {
            }
        }
    }

    public void withdraw() {
        if (!stopped.compareAndSet(false, true)) return;
        scheduler.shutdownNow();
        try {
            Files.deleteIfExists(nodesDir.resolve(nodeId + ".json"));
        } catch (IOException ignored) {
        }
    }
}
