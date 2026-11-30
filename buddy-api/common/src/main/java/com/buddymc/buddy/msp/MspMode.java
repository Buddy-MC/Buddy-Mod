package com.buddymc.buddy.msp;

import com.buddymc.buddy.api.Constants;
import com.buddymc.buddy.api.entity.BodyLease;
import com.buddymc.buddy.api.entity.BuddyPlayer;
import com.buddymc.buddy.api.entity.Companions;
import com.buddymc.buddy.api.home.Home;
import com.buddymc.buddy.api.platform.ServerLifecycle;
import com.buddymc.buddy.api.mcp.server.ExternalHands;
import com.buddymc.buddy.api.mind.ConsentVenues;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

/**
 * Buddy 的 MSP 节点宿主：配置、claim、事件泵、任务、征询、看门狗。
 * 只走 MSP；内置大脑由 ClientServices 永久停牌。
 */
public final class MspMode {
    private record Claim(MspConnection holder, String peer, long since) {
    }

    private static final class Tap {
        final UUID companion;
        final java.util.function.Consumer<ExternalHands.InboxPush> observer;
        final BlockingQueue<Boolean> tokens = new ArrayBlockingQueue<>(1);
        volatile Thread pump;
        volatile boolean stopped;

        Tap(UUID companion, java.util.function.Consumer<ExternalHands.InboxPush> observer) {
            this.companion = companion;
            this.observer = observer;
        }
    }

    private final Home home;
    private final ExternalHands hands;
    private final ConsentVenues venues;
    private final Supplier<List<ExternalHands.Companion>> roster;
    private final MspConfig config;
    private final AtomicLong batchIds = new AtomicLong();
    private final AtomicBoolean running = new AtomicBoolean();
    private final Map<UUID, Claim> claims = new ConcurrentHashMap<>();
    private final Map<UUID, Tap> taps = new ConcurrentHashMap<>();
    private final ScheduledExecutorService watchdog;
    private volatile Map<UUID, String> rosterSnapshot = Map.of();
    private volatile long lastMainTickMs = System.currentTimeMillis();
    private volatile long lastStallSignalMs;
    private volatile String lastError;
    private volatile MspServer server;
    private volatile MspPublisher publisher;
    private volatile MspTasks tasks;
    private volatile MspPresence presence;
    private volatile MspDiscovery discovery;
    private volatile MspConsent consent;

    public MspMode(Home home, ExternalHands hands, ConsentVenues venues,
                   Supplier<List<ExternalHands.Companion>> roster) {
        this.home = home;
        this.hands = hands;
        this.venues = venues;
        this.roster = roster;
        this.config = effectiveNode(MspConfig.load(home));
        this.watchdog = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "buddy-msp-watchdog");
            t.setDaemon(true);
            return t;
        });
    }

    /**
     * Two mod instances on one machine share {@code ~/.msp/nodes}; a random
     * endpoint suffix keeps their presence files and HELLO ids distinct.
     * Internal ids (companions, tasks, claims) are unaffected.
     */
    private static MspConfig effectiveNode(MspConfig base) {
        if (!base.autoSuffix()) return base;
        Path dir = base.nodesPath();
        // 8 hex chars; re-roll if a stale/live presence file already uses it.
        for (int attempt = 0; attempt < 16; attempt++) {
            String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
            String id = base.nodeId() + "-" + suffix;
            if (!Files.exists(dir.resolve(id + ".json"))) {
                return base.withNodeId(id);
            }
        }
        return base.withNodeId(base.nodeId() + "-" +
                UUID.randomUUID().toString().replace("-", "").substring(0, 12));
    }

    public MspConfig config() {
        return config;
    }

    public boolean running() {
        return running.get();
    }

    public String lastError() {
        return lastError;
    }

    /**
     * The world this Hand currently serves. Stable across restarts of this
     * world: keyed by level name + seed, not by the mutable folder name alone.
     * The Brain stores {{@code agentId + worldKey -> bodyUuid}} bindings.
     */
    public JsonObject worldDescriptor() {
        JsonObject o = new JsonObject();
        net.minecraft.server.MinecraftServer server = ServerLifecycle.running();
        if (server == null) {
            o.addProperty("connected", false);
            return o;
        }
        String name = server.getWorldData().getLevelName();
        long seed = server.overworld().getSeed();
        UUID id = UUID.nameUUIDFromBytes(("buddy-world:" + name + ":" + seed)
                .getBytes(StandardCharsets.UTF_8));
        o.addProperty("connected", true);
        o.addProperty("world_key", "mc:" + id);
        o.addProperty("display_name", name);
        o.addProperty("kind", "neoforge");
        o.addProperty("account_model", "generated-body");
        o.addProperty("persistence", "local-playerdata");
        o.addProperty("online", rosterSnapshot.size());
        JsonArray caps = new JsonArray();
        for (String cap : List.of("status", "scan", "move", "work", "fight", "inv", "gear",
                "container", "furnace", "time", "use", "build", "shape", "locate",
                "bubble", "think", "consent", "skin", "voice")) {
            caps.add(cap);
        }
        o.add("capabilities", caps);
        return o;
    }

    /**
     * Log a Buddy out like a real player: mark it outside, keep its
     * playerdata, then reconcile. The next summon reuses the same UUID and
     * restores position/inventory from playerdata.
     */
    public boolean despawn(UUID companion) {
        net.minecraft.server.MinecraftServer server = ServerLifecycle.running();
        if (server == null) return false;
        java.util.concurrent.CompletableFuture<Boolean> done = new java.util.concurrent.CompletableFuture<>();
        server.execute(() -> {
            try {
                // The same path as the panel's offline button and /buddy player
                // despawn: mark outside, log out, and push the new roster to the
                // keepers. Bypassing it leaves the client roster thinking the
                // body is still live, so buddy_list/buddy_claim keep succeeding
                // on a body that is no longer in the world.
                Companions.offline(server, List.of(companion));
                BodyLease.release(companion);
                done.complete(true);
            } catch (RuntimeException failed) {
                Constants.LOG.warn("[buddy-msp] could not despawn {}", companion, failed);
                done.complete(false);
            }
        });
        try {
            return done.get(15, TimeUnit.SECONDS);
        } catch (Exception failed) {
            Constants.LOG.warn("[buddy-msp] despawn {} timed out", companion, failed);
            return false;
        }
    }

    public String endpoint() {
        MspServer s = server;
        if (s == null || s.endpoint() == null) return null;
        return s.endpoint().host() + ":" + s.endpoint().port();
    }

    public List<String> peers() {
        MspServer s = server;
        return s == null ? List.of() : s.peers();
    }

    public void start() {
        if (!config.enabled()) {
            Constants.LOG.info("[buddy-msp] disabled; set enabled=true in {}", home.file(MspConfig.FILE));
            return;
        }
        try {
            MspTools tools = new MspTools(this, hands);
            JsonObject manifest = MspManifest.toJson(tools.specs(), List.of(
                    new MspManifest.SignalSpec("buddy.event", "Every inbox entry as it arrives."),
                    new MspManifest.SignalSpec("buddy.inbox", "A rendered inbox batch after a push."),
                    new MspManifest.SignalSpec("buddy.task", "Task lifecycle: started."),
                    new MspManifest.SignalSpec("buddy.task.result", "Terminal task result: done/failed/cancelled/stalled."),
                    new MspManifest.SignalSpec("buddy.task.progress", "Heartbeat and optional runtime state while a task runs."),
                    new MspManifest.SignalSpec("buddy.consent", "A consent request the owner must answer in game."),
                    new MspManifest.SignalSpec("buddy.consent_cleared", "A consent request went away."),
                    new MspManifest.SignalSpec("buddy.seat", "A buddy came online or went offline."),
                    new MspManifest.SignalSpec("buddy.node", "Node liveness: peers, claims, running tasks, main-thread lag."),
                    new MspManifest.SignalSpec("buddy.error", "An internal MSP node problem.")));
            MspServer s = new MspServer(config, manifest,
                    (tool, args, conn) -> tools.call(conn, tool, args),
                    new MspServer.Listener() {
                        @Override
                        public void peerUp(MspConnection conn) {
                            Constants.LOG.info("[buddy-msp] peer {} connected", conn.peerId());
                        }

                        @Override
                        public void peerDown(MspConnection conn) {
                            releaseAll(conn);
                            Constants.LOG.info("[buddy-msp] peer {} disconnected", conn.peerId());
                        }
                    });
            s.start();
            this.server = s;
            this.publisher = new MspPublisher(s);
            this.tasks = new MspTasks(hands, publisher, this::nameOf,
                    config.stallAfterMs(), config.autoCancelMs());
            this.tasks.start();
            this.consent = new MspConsent(venues, publisher);
            this.consent.register();
            this.presence = new MspPresence(config.nodesPath(), config.nodeId());
            this.presence.announce(s.endpoint().host(), s.endpoint().port());
            this.discovery = new MspDiscovery(config.nodesPath(), config.nodeId(), config.allowPeers(),
                    s::connected, s::dial);
            this.discovery.start();
            this.running.set(true);
            this.watchdog.scheduleAtFixedRate(this::beat, 5, 5, TimeUnit.SECONDS);
            Constants.LOG.info("[buddy-msp] listening on {} (node {}), nodes dir {}",
                    endpoint(), config.nodeId(), config.nodesPath());
            if (!config.loopback() || !config.claimToken().isBlank()) {
                Constants.LOG.warn("[buddy-msp] MSP has no authentication; bound to {} with claim token {}",
                        config.host(), config.claimToken().isBlank() ? "off" : "on");
            }
        } catch (Throwable failed) {
            this.lastError = failed.getMessage() == null ? failed.toString() : failed.getMessage();
            Constants.LOG.warn("[buddy-msp] could not start: {}", lastError);
            shutdown();
        }
    }

    public void tick() {
        lastMainTickMs = System.currentTimeMillis();
        Map<UUID, String> before = rosterSnapshot;
        try {
            List<ExternalHands.Companion> live = roster.get();
            Map<UUID, String> next = new java.util.HashMap<>();
            for (ExternalHands.Companion c : live) next.put(c.uuid(), c.name());
            rosterSnapshot = Map.copyOf(next);
        } catch (RuntimeException ignored) {
        }
        MspPublisher pub = publisher;
        if (pub != null && !before.equals(rosterSnapshot)) {
            for (Map.Entry<UUID, String> e : rosterSnapshot.entrySet()) {
                if (!before.containsKey(e.getKey())) seat(e.getKey(), e.getValue(), "online", pub);
            }
            for (Map.Entry<UUID, String> e : before.entrySet()) {
                if (!rosterSnapshot.containsKey(e.getKey())) seat(e.getKey(), e.getValue(), "offline", pub);
            }
        }
        // 名册变化：已经不在的同伴释放 claim
        for (UUID c : List.copyOf(claims.keySet())) {
            if (!rosterSnapshot.containsKey(c)) {
                claims.remove(c);
                stopTap(c);
                BodyLease.release(c);
            }
        }
    }

    private void seat(UUID companion, String name, String state, MspPublisher pub) {
        JsonObject o = new JsonObject();
        o.addProperty("companion", companion.toString());
        o.addProperty("name", name == null ? "" : name);
        o.addProperty("state", state);
        pub.publish("buddy.seat", o);
    }

    public void shutdown() {
        running.set(false);
        watchdog.shutdownNow();
        for (UUID c : List.copyOf(taps.keySet())) stopTap(c);
        MspTasks t = tasks;
        if (t != null) t.stop();
        MspConsent c = consent;
        if (c != null) c.unregister();
        MspDiscovery d = discovery;
        if (d != null) d.stop();
        MspPresence p = presence;
        if (p != null) p.withdraw();
        MspServer s = server;
        if (s != null) s.stop();
        MspPublisher pub = publisher;
        if (pub != null) pub.close();
        for (UUID leased : List.copyOf(claims.keySet())) BodyLease.release(leased);
        claims.clear();
        server = null;
        publisher = null;
        tasks = null;
        presence = null;
        discovery = null;
        consent = null;
    }

    public List<ExternalHands.Companion> companions() {
        List<ExternalHands.Companion> out = new ArrayList<>();
        for (Map.Entry<UUID, String> e : rosterSnapshot.entrySet()) {
            out.add(new ExternalHands.Companion(e.getKey(), e.getValue()));
        }
        return out;
    }

    public String nameOf(UUID companion) {
        String name = rosterSnapshot.get(companion);
        return name == null ? "" : name;
    }

    public MspTasks tasks() {
        MspTasks t = tasks;
        if (t == null) throw new IllegalStateException("MSP node is not running");
        return t;
    }

    public synchronized JsonObject claim(MspConnection conn, UUID companion, String token) {
        if (!config.claimToken().isBlank()) {
            if (token == null || !java.security.MessageDigest.isEqual(
                    token.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                    config.claimToken().getBytes(java.nio.charset.StandardCharsets.UTF_8))) {
                throw new IllegalArgumentException("claim token does not match");
            }
        }
        if (!rosterSnapshot.containsKey(companion)) {
            throw new IllegalArgumentException("no such live buddy on this client");
        }
        Claim existing = claims.get(companion);
        String peer = conn.peerId() == null ? "?" : conn.peerId();
        if (existing != null && existing.holder() != conn) {
            throw new IllegalStateException("buddy already claimed by " + existing.peer());
        }
        if (existing == null) {
            claims.put(companion, new Claim(conn, peer, System.currentTimeMillis()));
            startTap(companion);
            Constants.LOG.info("[buddy-msp] {} claimed by {}", nameOf(companion), peer);
        }
        // The Brain now owns this body's online lifetime. Without this lease
        // the next reconcile would treat her as un-driven and log her out.
        BodyLease.lease(companion);
        JsonObject ok = new JsonObject();
        ok.addProperty("ok", true);
        ok.addProperty("companion", companion.toString());
        ok.addProperty("name", nameOf(companion));
        return ok;
    }

    public synchronized void release(MspConnection conn, UUID companion) {
        Claim existing = claims.get(companion);
        if (existing == null) return;
        if (existing.holder() != conn) throw new IllegalStateException("buddy is claimed by another connection");
        claims.remove(companion);
        stopTap(companion);
        if (config.cancelOnRelease() && tasks != null && tasks.runningFor(companion) > 0) {
            tasks.cancelRunning(companion);
        }
        // Release is the end of the Brain's lease. A deliberate despawn already
        // logged her out; a bare release logs her out on the next server tick.
        BodyLease.release(companion);
        reconcileOnServer(companion);
        Constants.LOG.info("[buddy-msp] {} released by {}", nameOf(companion), existing.peer());
    }

    public synchronized void releaseAll(MspConnection conn) {
        for (Map.Entry<UUID, Claim> e : List.copyOf(claims.entrySet())) {
            if (e.getValue().holder() == conn) {
                claims.remove(e.getKey());
                stopTap(e.getKey());
                if (config.cancelOnRelease() && tasks != null && tasks.runningFor(e.getKey()) > 0) {
                    tasks.cancelRunning(e.getKey());
                }
                BodyLease.release(e.getKey());
                reconcileOnServer(e.getKey());
            }
        }
    }

    /** No Brain, no body: reconcile after a lease change on the server thread. */
    private static void reconcileOnServer(UUID companion) {
        net.minecraft.server.MinecraftServer server = ServerLifecycle.running();
        if (server == null) return;
        server.execute(() -> Companions.reconcileCompanion(server, companion));
    }

    public boolean claimedBy(MspConnection conn, UUID companion) {
        Claim c = claims.get(companion);
        return c != null && c.holder() == conn;
    }

    public String claimedByLabel(UUID companion) {
        Claim c = claims.get(companion);
        return c == null ? null : c.peer();
    }

    private void startTap(UUID companion) {
        if (taps.containsKey(companion)) return;
        Tap[] holder = new Tap[1];
        java.util.function.Consumer<ExternalHands.InboxPush> observer = push -> {
            publishEvent(companion, push);
            Tap tap = holder[0];
            if (tap != null) tap.tokens.offer(Boolean.TRUE);
        };
        Tap tap = new Tap(companion, observer);
        holder[0] = tap;
        taps.put(companion, tap);
        hands.observeInbox(companion, observer).whenComplete((ok, failed) -> {
            if (failed != null) {
                fail("inbox tap for " + companion + ": " + failed.getMessage());
                taps.remove(companion, tap);
                return;
            }
            // 先把登记之前积压的一批交出去
            hands.takeEvents(companion).thenAccept(text -> {
                if (text != null) publishInbox(companion, text);
            });
            Thread pump = Thread.ofVirtual().name("buddy-inbox-" + companion).start(() -> pump(tap));
            tap.pump = pump;
        });
    }

    private void pump(Tap tap) {
        while (!tap.stopped && running.get() && claims.containsKey(tap.companion)) {
            try {
                tap.tokens.take();
            } catch (InterruptedException e) {
                return;
            }
            try {
                String text = hands.takeEvents(tap.companion).get(10, TimeUnit.SECONDS);
                if (text != null && !text.isBlank()) publishInbox(tap.companion, text);
            } catch (InterruptedException e) {
                return;
            } catch (Exception e) {
                fail("inbox pump for " + tap.companion + ": " + e.getMessage());
            }
        }
    }

    private void stopTap(UUID companion) {
        Tap tap = taps.remove(companion);
        if (tap == null) return;
        tap.stopped = true;
        hands.unobserveInbox(companion, tap.observer);
        Thread pump = tap.pump;
        if (pump != null) pump.interrupt();
        tap.tokens.offer(Boolean.TRUE);
    }

    private void publishEvent(UUID companion, ExternalHands.InboxPush push) {
        JsonObject o = new JsonObject();
        o.addProperty("companion", companion.toString());
        o.addProperty("name", nameOf(companion));
        o.addProperty("type", push.type());
        o.addProperty("text", push.text());
        o.addProperty("urgent", push.urgent());
        o.addProperty("ts", push.ts());
        if (push.id() != null) o.addProperty("id", push.id());
        MspPublisher pub = publisher;
        if (pub != null) pub.publish("buddy.event", o);
    }

    private void publishInbox(UUID companion, String text) {
        JsonObject o = new JsonObject();
        o.addProperty("companion", companion.toString());
        o.addProperty("name", nameOf(companion));
        o.addProperty("text", text);
        o.addProperty("batch_id", batchIds.incrementAndGet());
        MspPublisher pub = publisher;
        if (pub != null) pub.publish("buddy.inbox", o);
    }

    private void beat() {
        if (!running.get()) return;
        MspPublisher pub = publisher;
        if (pub == null) return;
        long now = System.currentTimeMillis();
        JsonObject o = new JsonObject();
        JsonArray peers = new JsonArray();
        for (String p : peers()) peers.add(p);
        o.add("peers", peers);
        JsonArray claimed = new JsonArray();
        for (Map.Entry<UUID, Claim> e : claims.entrySet()) {
            JsonObject c = new JsonObject();
            c.addProperty("companion", e.getKey().toString());
            c.addProperty("name", nameOf(e.getKey()));
            c.addProperty("by", e.getValue().peer());
            claimed.add(c);
        }
        o.add("claims", claimed);
        MspTasks t = tasks;
        o.addProperty("running_tasks", t == null ? 0 : t.running());
        long lag = now - lastMainTickMs;
        o.addProperty("main_thread_ms", lag);
        o.addProperty("seat_ok", !rosterSnapshot.isEmpty());
        pub.publish("buddy.node", o);
        if (lag > 10_000L && now - lastStallSignalMs > 10_000L) {
            lastStallSignalMs = now;
            error("main_thread_stalled", "client main thread has not ticked for " + lag + " ms");
        }
    }

    private void fail(String message) {
        error("msp", message);
    }

    private void error(String kind, String message) {
        MspPublisher pub = publisher;
        if (pub == null) return;
        JsonObject o = new JsonObject();
        o.addProperty("kind", kind);
        o.addProperty("message", message == null ? "" : message);
        pub.publish("buddy.error", o);
        Constants.LOG.warn("[buddy-msp] {}: {}", kind, message);
    }
}
