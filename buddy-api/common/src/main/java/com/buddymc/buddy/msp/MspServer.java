package com.buddymc.buddy.msp;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

/** MSP 节点：监听、握手、去重、心跳、工具调用、信号广播。 */
public final class MspServer {
    public record Endpoint(String host, int port) {
    }

    public interface ToolHandler {
        JsonElement call(String tool, JsonObject args, MspConnection conn) throws Exception;
    }

    public interface Listener {
        void peerUp(MspConnection conn);

        void peerDown(MspConnection conn);
    }

    private static final Pattern NODE_ID = Pattern.compile("^[a-z0-9_-]+$");

    private final MspConfig config;
    private final JsonObject manifest;
    private final ToolHandler handler;
    private final Listener listener;
    private final String nodeId;
    private final int maxFrame;
    private final Map<String, MspConnection> connections = new ConcurrentHashMap<>();
    private final Object lock = new Object();
    private final AtomicBoolean stopped = new AtomicBoolean();
    private final ExecutorService calls = Executors.newVirtualThreadPerTaskExecutor();
    private final ScheduledExecutorService heartbeat = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "buddy-msp-heartbeat");
        t.setDaemon(true);
        return t;
    });
    private ServerSocket serverSocket;
    private Thread acceptThread;
    private Endpoint endpoint;

    public MspServer(MspConfig config, JsonObject manifest, ToolHandler handler, Listener listener) {
        this.config = config;
        this.manifest = manifest;
        this.handler = handler;
        this.listener = listener;
        this.nodeId = config.nodeId();
        this.maxFrame = config.maxFrameBytes();
    }

    public static boolean validNodeId(String id) {
        return id != null && NODE_ID.matcher(id).matches();
    }

    public String nodeId() {
        return nodeId;
    }

    public JsonObject manifestJson() {
        return manifest;
    }

    public int maxFrameBytes() {
        return maxFrame;
    }

    public boolean allowsPeer(String peerId) {
        return validNodeId(peerId) && config.allows(peerId) && !peerId.equals(nodeId);
    }

    public void start() throws IOException {
        try {
            serverSocket = new ServerSocket();
            serverSocket.setReuseAddress(true);
            serverSocket.bind(new InetSocketAddress(config.host(), config.port()));
            int port = serverSocket.getLocalPort();
            String advertised = config.host();
            if (advertised == null || advertised.isBlank() || "0.0.0.0".equals(advertised) || "::".equals(advertised)) {
                advertised = "127.0.0.1";
            }
            endpoint = new Endpoint(advertised, port);
            acceptThread = Thread.ofPlatform().daemon().name("buddy-msp-accept").start(this::acceptLoop);
            heartbeat.scheduleAtFixedRate(this::beat, 5, 5, TimeUnit.SECONDS);
        } catch (IOException | RuntimeException failed) {
            stop();
            throw failed;
        }
    }

    public Endpoint endpoint() {
        return endpoint;
    }

    private void acceptLoop() {
        while (!stopped.get()) {
            try {
                Socket socket = serverSocket.accept();
                socket.setTcpNoDelay(true);
                new MspConnection(this, socket, false).start();
            } catch (IOException e) {
                if (!stopped.get()) {
                    // 监听坏了就退出；异常原因在日志里由调用方记录
                }
                return;
            }
        }
    }

    public void dial(String nodeId, String host, int port) {
        if (stopped.get() || connections.containsKey(nodeId)) return;
        try {
            Socket socket = new Socket();
            socket.connect(new InetSocketAddress(host, port), 5000);
            socket.setTcpNoDelay(true);
            new MspConnection(this, socket, true).start();
        } catch (IOException ignored) {
        }
    }

    public void stop() {
        if (!stopped.compareAndSet(false, true)) return;
        heartbeat.shutdownNow();
        if (serverSocket != null) {
            try {
                serverSocket.close();
            } catch (IOException ignored) {
            }
        }
        for (MspConnection c : List.copyOf(connections.values())) c.close();
        calls.shutdownNow();
    }

    boolean finishHandshake(MspConnection conn, String peerId, JsonObject peerManifest, boolean outbound) {
        if (!allowsPeer(peerId)) return false;
        synchronized (lock) {
            MspConnection existing = connections.get(peerId);
            if (existing == null) {
                register(conn, peerId, peerManifest);
                return true;
            }
            if (existing == conn) {
                conn.setPeerManifest(peerManifest);
                return true;
            }
            boolean canonicalOutbound = nodeId.compareTo(peerId) < 0;
            if (outbound == canonicalOutbound) {
                connections.remove(peerId, existing);
                existing.close();
                register(conn, peerId, peerManifest);
                return true;
            }
            conn.close();
            return false;
        }
    }

    void registerTentative(MspConnection conn, String peerId) {
        if (!allowsPeer(peerId)) return;
        synchronized (lock) {
            if (!connections.containsKey(peerId)) register(conn, peerId, new JsonObject());
        }
    }

    private void register(MspConnection conn, String peerId, JsonObject peerManifest) {
        conn.setPeer(peerId, peerManifest);
        connections.put(peerId, conn);
        listener.peerUp(conn);
    }

    void connectionClosed(MspConnection conn) {
        String peerId = conn.peerId();
        if (peerId != null) connections.remove(peerId, conn);
        listener.peerDown(conn);
    }

    void dispatch(MspConnection conn, MspSignal sig) {
        if (sig.target() != null && !sig.target().equals(nodeId)) return;
        switch (sig.type()) {
            case MspSignal.TOOL_CALL -> {
                String reqid = sig.reqid();
                JsonObject payload = sig.payload();
                String tool = payload.has("tool") && payload.get("tool").isJsonPrimitive()
                        ? payload.get("tool").getAsString() : null;
                JsonObject args = payload.has("args") && payload.get("args").isJsonObject()
                        ? payload.getAsJsonObject("args") : new JsonObject();
                calls.submit(() -> {
                    JsonObject answer = new JsonObject();
                    try {
                        if (tool == null || tool.isBlank()) throw new IllegalArgumentException("missing tool");
                        JsonElement result = handler.call(tool, args, conn);
                        answer.add("content", new com.google.gson.JsonArray());
                        answer.add("structuredContent", result == null ? JsonNull.INSTANCE : result);
                    } catch (Throwable t) {
                        answer.add("content", new com.google.gson.JsonArray());
                        answer.addProperty("error", t.getMessage() == null ? t.toString() : t.getMessage());
                    }
                    conn.send(MspSignal.make(MspSignal.TOOL_RESULT, nodeId)
                            .withTarget(conn.peerId())
                            .withReqid(reqid)
                            .withPayload(answer));
                });
            }
            case MspSignal.PING -> conn.send(MspSignal.make(MspSignal.PONG, nodeId)
                    .withTarget(conn.peerId()));
            case MspSignal.PONG -> {
            }
            case MspSignal.MANIFEST_UPDATE -> {
                if (sig.payload().has("manifest") && sig.payload().get("manifest").isJsonObject()) {
                    conn.setPeerManifest(sig.payload().getAsJsonObject("manifest"));
                }
            }
            case MspSignal.SIGNAL -> {
            }
            case MspSignal.TOOL_RESULT, MspSignal.ERROR -> {
            }
            case MspSignal.HELLO, MspSignal.ACK -> conn.send(MspSignal.make(MspSignal.ERROR, nodeId)
                    .withTarget(conn.peerId())
                    .withReqid(sig.reqid())
                    .withPayload(error(-32600, "unexpected " + sig.type())));
            default -> conn.send(MspSignal.make(MspSignal.ERROR, nodeId)
                    .withTarget(conn.peerId())
                    .withReqid(sig.reqid())
                    .withPayload(error(-32600, "unknown signal type: " + sig.type())));
        }
    }

    private static JsonObject error(int code, String message) {
        JsonObject o = new JsonObject();
        o.addProperty("code", code);
        o.addProperty("message", message);
        return o;
    }

    private void beat() {
        long now = System.currentTimeMillis();
        for (MspConnection conn : List.copyOf(connections.values())) {
            if (now - conn.lastSeen() > 45_000L) {
                conn.close();
                continue;
            }
            if (now - conn.lastPing() > 15_000L) {
                conn.markPing();
                conn.send(MspSignal.make(MspSignal.PING, nodeId).withTarget(conn.peerId()));
            }
        }
    }

    public void publish(String path, JsonObject payload) {
        sendToAll(MspSignal.make(MspSignal.SIGNAL, nodeId).withPath(path).withPayload(payload));
    }

    public void sendToAll(MspSignal sig) {
        for (MspConnection conn : List.copyOf(connections.values())) conn.send(sig);
    }

    public boolean sendTo(String peerId, MspSignal sig) {
        MspConnection conn = connections.get(peerId);
        return conn != null && conn.send(sig);
    }

    public List<String> peers() {
        return List.copyOf(connections.keySet());
    }

    public boolean connected(String peerId) {
        return connections.containsKey(peerId);
    }

    public boolean hasPeers() {
        return !connections.isEmpty();
    }

    public MspConnection connection(String peerId) {
        return connections.get(peerId);
    }
}
