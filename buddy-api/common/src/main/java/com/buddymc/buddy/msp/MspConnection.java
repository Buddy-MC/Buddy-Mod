package com.buddymc.buddy.msp;

import com.google.gson.JsonObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** 一条 MSP TCP 连接：握手、读循环、有界发送队列。 */
public final class MspConnection {
    private static final int HANDSHAKE_MS = 10_000;
    private static final int OUT_QUEUE = 256;

    private final MspServer server;
    private final Socket socket;
    private final boolean outbound;
    private final InputStream in;
    private final OutputStream out;
    private final BlockingQueue<byte[]> writeQueue = new ArrayBlockingQueue<>(OUT_QUEUE);
    private final AtomicBoolean closed = new AtomicBoolean();

    private volatile String peerId;
    private volatile JsonObject peerManifest = new JsonObject();
    private volatile long lastSeen = System.currentTimeMillis();
    private volatile long lastPing = System.currentTimeMillis();

    private Thread reader;
    private Thread writer;

    MspConnection(MspServer server, Socket socket, boolean outbound) throws IOException {
        this.server = server;
        this.socket = socket;
        this.outbound = outbound;
        socket.setTcpNoDelay(true);
        this.in = new BufferedInputStream(socket.getInputStream(), 32 * 1024);
        this.out = new BufferedOutputStream(socket.getOutputStream(), 32 * 1024);
    }

    void start() {
        writer = Thread.ofVirtual().name("buddy-msp-writer").start(this::writeLoop);
        reader = Thread.ofVirtual().name("buddy-msp-reader").start(this::readLoop);
    }

    public String peerId() {
        return peerId;
    }

    public JsonObject peerManifest() {
        return peerManifest;
    }

    public boolean isOpen() {
        return !closed.get() && peerId != null;
    }

    public long lastSeen() {
        return lastSeen;
    }

    public long lastPing() {
        return lastPing;
    }

    void markPing() {
        lastPing = System.currentTimeMillis();
    }

    void setPeer(String peerId, JsonObject manifest) {
        this.peerId = peerId;
        this.peerManifest = manifest == null ? new JsonObject() : manifest;
    }

    void setPeerManifest(JsonObject manifest) {
        this.peerManifest = manifest == null ? new JsonObject() : manifest;
    }

    public boolean send(MspSignal signal) {
        if (closed.get()) return false;
        byte[] frame;
        try {
            frame = MspCodec.frame(signal);
        } catch (RuntimeException bad) {
            return false;
        }
        if (!writeQueue.offer(frame)) {
            close();
            return false;
        }
        return true;
    }

    private void writeLoop() {
        try {
            while (!closed.get()) {
                byte[] frame = writeQueue.poll(1, TimeUnit.SECONDS);
                if (frame == null) continue;
                MspCodec.write(out, frame);
            }
        } catch (IOException | InterruptedException ignored) {
            close();
        }
    }

    private void readLoop() {
        try {
            socket.setSoTimeout(outbound ? HANDSHAKE_MS : HANDSHAKE_MS);
            if (outbound) {
                send(MspSignal.make(MspSignal.HELLO, server.nodeId())
                        .withPayload(payloadWithManifest()));
                MspSignal ack = awaitAck();
                if (ack == null) {
                    close();
                    return;
                }
            } else {
                MspSignal hello = MspCodec.read(in, server.maxFrameBytes());
                if (hello == null || !MspSignal.HELLO.equals(hello.type())) {
                    close();
                    return;
                }
                lastSeen = System.currentTimeMillis();
                String id = hello.source();
                if (!server.allowsPeer(id) || !MspServer.validNodeId(id) || id.equals(server.nodeId())) {
                    close();
                    return;
                }
                JsonObject manifest = manifestOf(hello);
                if (!server.finishHandshake(this, id, manifest, false)) {
                    close();
                    return;
                }
                send(MspSignal.make(MspSignal.ACK, server.nodeId())
                        .withTarget(id)
                        .withPayload(payloadWithManifest()));
            }
            socket.setSoTimeout(0);
            while (!closed.get()) {
                MspSignal sig = MspCodec.read(in, server.maxFrameBytes());
                if (sig == null) {
                    close();
                    return;
                }
                lastSeen = System.currentTimeMillis();
                server.dispatch(this, sig);
            }
        } catch (IOException | RuntimeException ignored) {
            close();
        }
    }

    /** 出站握手：等 ACK；ACK 之前收到的帧按 msp-ts 的宽容规则临时登记并分发。 */
    private MspSignal awaitAck() throws IOException {
        for (int i = 0; i < 64; i++) {
            MspSignal sig = MspCodec.read(in, server.maxFrameBytes());
            if (sig == null) return null;
            lastSeen = System.currentTimeMillis();
            if (MspSignal.ACK.equals(sig.type())) {
                String id = sig.source();
                if (!server.allowsPeer(id) || !MspServer.validNodeId(id) || id.equals(server.nodeId())) {
                    return null;
                }
                JsonObject manifest = manifestOf(sig);
                if (!server.finishHandshake(this, id, manifest, true)) return null;
                return sig;
            }
            String id = sig.source();
            if (MspServer.validNodeId(id) && !id.equals(server.nodeId()) && server.allowsPeer(id)) {
                server.registerTentative(this, id);
                server.dispatch(this, sig);
            }
        }
        return null;
    }

    private JsonObject payloadWithManifest() {
        JsonObject payload = new JsonObject();
        payload.add("manifest", server.manifestJson());
        return payload;
    }

    private static JsonObject manifestOf(MspSignal sig) {
        JsonObject p = sig.payload();
        return p != null && p.has("manifest") && p.get("manifest").isJsonObject()
                ? p.getAsJsonObject("manifest") : new JsonObject();
    }

    public void close() {
        if (!closed.compareAndSet(false, true)) return;
        try {
            socket.close();
        } catch (IOException ignored) {
        }
        if (writer != null) writer.interrupt();
        if (reader != null && reader != Thread.currentThread()) reader.interrupt();
        server.connectionClosed(this);
    }
}
