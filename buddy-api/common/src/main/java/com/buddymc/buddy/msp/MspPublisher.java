package com.buddymc.buddy.msp;

import com.google.gson.JsonObject;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 所有信号串行发出；只入队，不做 socket I/O。 */
public final class MspPublisher {
    private final MspServer server;
    private final ExecutorService exec = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "buddy-msp-publisher");
        t.setDaemon(true);
        return t;
    });

    public MspPublisher(MspServer server) {
        this.server = server;
    }

    public void publish(String path, JsonObject payload) {
        exec.execute(() -> {
            try {
                server.publish(path, payload == null ? new JsonObject() : payload);
            } catch (RuntimeException ignored) {
            }
        });
    }

    public void close() {
        exec.shutdownNow();
    }
}
