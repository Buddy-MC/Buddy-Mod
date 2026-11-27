package com.buddymc.buddy.msp;

import com.buddymc.buddy.api.agent.llm.ToolOutcome;
import com.buddymc.buddy.api.mcp.server.ExternalHands;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;

/** 每只 Buddy 一个 FIFO 任务 worker；心跳、stalled、取消、最近任务。 */
public final class MspTasks {
    public enum State {QUEUED, RUNNING, DONE, FAILED, CANCELLED, STALLED}

    public static final class Task {
        final String id;
        final UUID companion;
        final String name;
        final String tool;
        final String argsJson;
        final long createdAt = System.currentTimeMillis();
        final CompletableFuture<Void> done = new CompletableFuture<>();
        volatile State state = State.QUEUED;
        volatile String result;
        volatile String error;
        volatile long startedAt;
        volatile long updatedAt = createdAt;
        volatile boolean stallNotified;
        volatile boolean cancelRequested;
        volatile long lastStateAt;

        Task(String id, UUID companion, String name, String tool, String argsJson) {
            this.id = id;
            this.companion = companion;
            this.name = name;
            this.tool = tool;
            this.argsJson = argsJson;
        }

        long elapsed() {
            return state == State.RUNNING || state == State.STALLED
                    ? System.currentTimeMillis() - (startedAt == 0 ? createdAt : startedAt)
                    : (updatedAt - createdAt);
        }

        boolean terminal() {
            return state == State.DONE || state == State.FAILED || state == State.CANCELLED;
        }
    }

    private final ExternalHands hands;
    private final MspPublisher publisher;
    private final Function<UUID, String> nameOf;
    private final long stallAfterMs;
    private final long autoCancelMs;
    private final Map<String, Task> tasks = new ConcurrentHashMap<>();
    private final Map<UUID, ExecutorService> workers = new ConcurrentHashMap<>();
    private final ScheduledExecutorService heartbeat;
    private final AtomicLong seq = new AtomicLong();
    private final AtomicBoolean stopped = new AtomicBoolean();

    public MspTasks(ExternalHands hands, MspPublisher publisher, Function<UUID, String> nameOf,
                    long stallAfterMs, long autoCancelMs) {
        this.hands = hands;
        this.publisher = publisher;
        this.nameOf = nameOf;
        this.stallAfterMs = stallAfterMs;
        this.autoCancelMs = autoCancelMs;
        this.heartbeat = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "buddy-msp-task-heartbeat");
            t.setDaemon(true);
            return t;
        });
            this.heartbeat.scheduleAtFixedRate(this::beat, 2, 2, TimeUnit.SECONDS);
    }

    public void start() {
    }

    public Task submit(UUID companion, String tool, String argsJson) {
        if (stopped.get()) throw new IllegalStateException("task runner is stopped");
        String id = "t-" + seq.incrementAndGet();
        Task task = new Task(id, companion, nameOf.apply(companion), tool,
                argsJson == null || argsJson.isBlank() ? "{}" : argsJson);
        tasks.put(id, task);
        worker(companion).execute(() -> run(task));
        return task;
    }

    private ExecutorService worker(UUID companion) {
        return workers.computeIfAbsent(companion, c -> Executors.newSingleThreadExecutor(
                r -> Thread.ofVirtual().name("buddy-task-" + c).unstarted(r)));
    }

    private void run(Task task) {
        if (stopped.get() || task.state != State.QUEUED) {
            finish(task, State.CANCELLED, null, "task was cancelled");
            return;
        }
        task.state = State.RUNNING;
        task.startedAt = System.currentTimeMillis();
        task.updatedAt = task.startedAt;
        publish(task, "started");
        String result = null;
        try {
            result = hands.invoke(task.companion, task.tool, task.argsJson).get();
            if (task.cancelRequested) {
                finish(task, State.CANCELLED, null, "cancelled by the external brain");
                return;
            }
            if (ToolOutcome.failed(result)) {
                finish(task, State.FAILED, result, ToolOutcome.modelText(result));
            } else {
                finish(task, State.DONE, result, null);
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            finish(task, task.cancelRequested ? State.CANCELLED : State.FAILED, null,
                    task.cancelRequested ? "cancelled by the external brain" : "interrupted");
        } catch (Exception failed) {
            String message = failed.getMessage() == null ? failed.toString() : failed.getMessage();
            finish(task, task.cancelRequested ? State.CANCELLED : State.FAILED, result, message);
        }
    }

    private void finish(Task task, State state, String result, String error) {
        synchronized (task) {
            if (task.terminal()) return;
            task.state = state;
            task.result = result;
            task.error = error;
            task.updatedAt = System.currentTimeMillis();
        }
        publish(task, state.name().toLowerCase());
        task.done.complete(null);
    }

    public JsonObject status(String id) {
        Task task = tasks.get(id);
        if (task == null) throw new IllegalArgumentException("unknown task: " + id);
        return json(task, task.state.name().toLowerCase());
    }

    public List<JsonObject> recent(UUID companion, int limit) {
        int n = Math.max(1, Math.min(200, limit));
        List<Task> list = new ArrayList<>();
        for (Task t : tasks.values()) {
            if (companion == null || companion.equals(t.companion)) list.add(t);
        }
        list.sort(Comparator.comparingLong((Task t) -> t.createdAt).reversed());
        List<JsonObject> out = new ArrayList<>();
        for (int i = 0; i < Math.min(n, list.size()); i++) {
            Task t = list.get(i);
            out.add(json(t, t.state.name().toLowerCase()));
        }
        return out;
    }

    public JsonObject waitFor(String id, long timeoutMs) {
        Task task = tasks.get(id);
        if (task == null) throw new IllegalArgumentException("unknown task: " + id);
        try {
            task.done.get(Math.max(50L, timeoutMs), TimeUnit.MILLISECONDS);
        } catch (TimeoutException ignored) {
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception ignored) {
        }
        return json(task, task.state.name().toLowerCase());
    }

    public JsonObject cancel(String id) {
        Task task = tasks.get(id);
        if (task == null) throw new IllegalArgumentException("unknown task: " + id);
        if (task.terminal()) return json(task, task.state.name().toLowerCase());
        task.cancelRequested = true;
        synchronized (task) {
            if (task.state == State.QUEUED) {
                task.state = State.CANCELLED;
                task.updatedAt = System.currentTimeMillis();
                task.done.complete(null);
                publish(task, "cancelled");
                return json(task, "cancelled");
            }
            task.state = State.CANCELLED;
            task.updatedAt = System.currentTimeMillis();
        }
        task.done.complete(null);
        publish(task, "cancelled");
        try {
            hands.cancel(task.companion);
        } catch (RuntimeException ignored) {
        }
        return json(task, "cancelled");
    }

    public void cancelRunning(UUID companion) {
        for (Task t : List.copyOf(tasks.values())) {
            if (t.companion.equals(companion) && !t.terminal()) cancel(t.id);
        }
    }

    public int running() {
        int n = 0;
        for (Task t : tasks.values()) {
            if (t.state == State.RUNNING || t.state == State.STALLED) n++;
        }
        return n;
    }

    /** 不发信号，只取内部状态；任务释放时用。 */
    public int runningFor(UUID companion) {
        int n = 0;
        for (Task t : tasks.values()) {
            if (t.companion.equals(companion) && (t.state == State.RUNNING || t.state == State.STALLED)) n++;
        }
        return n;
    }

    private void beat() {
        if (stopped.get()) return;
        long now = System.currentTimeMillis();
        for (Task t : tasks.values()) {
            if (t.state != State.RUNNING && t.state != State.STALLED) continue;
            long elapsed = now - (t.startedAt == 0 ? t.createdAt : t.startedAt);
            JsonObject p = new JsonObject();
            p.addProperty("task_id", t.id);
            p.addProperty("companion", t.companion.toString());
            p.addProperty("name", t.name == null ? "" : t.name);
            p.addProperty("tool", t.tool);
            p.addProperty("elapsed_ms", elapsed);
            p.addProperty("heartbeat", true);
            publisher.publish("buddy.task.progress", p);

            if (stallAfterMs > 0 && elapsed > stallAfterMs && !t.stallNotified) {
                t.stallNotified = true;
                t.state = State.STALLED;
                publish(t, "stalled");
            }
            if (autoCancelMs > 0 && elapsed > autoCancelMs && !t.cancelRequested) {
                cancel(t.id);
                continue;
            }
            if (now - t.lastStateAt > 5000L) {
                t.lastStateAt = now;
                Thread.ofVirtual().start(() -> {
                    try {
                        String text = hands.runtimeState(t.companion).get(5, TimeUnit.SECONDS);
                        if (text != null && !text.isBlank()) {
                            JsonObject state = new JsonObject();
                            state.addProperty("task_id", t.id);
                            state.addProperty("companion", t.companion.toString());
                            state.addProperty("name", t.name == null ? "" : t.name);
                            state.addProperty("tool", t.tool);
                            state.addProperty("elapsed_ms", System.currentTimeMillis()
                                    - (t.startedAt == 0 ? t.createdAt : t.startedAt));
                            state.addProperty("state_text", truncate(text));
                            publisher.publish("buddy.task.progress", state);
                        }
                    } catch (Exception ignored) {
                    }
                });
            }
        }
    }

    private static String truncate(String text) {
        return text.length() <= 2048 ? text : text.substring(0, 2048) + "…";
    }

    private void publish(Task task, String state) {
        JsonObject o = json(task, state);
        // started is lifecycle noise; terminal/stalled states must wake the brain or it waits forever.
        publisher.publish("started".equals(state) ? "buddy.task" : "buddy.task.result", o);
    }

    private JsonObject json(Task task, String state) {
        JsonObject o = new JsonObject();
        o.addProperty("task_id", task.id);
        o.addProperty("companion", task.companion.toString());
        o.addProperty("name", task.name == null ? "" : task.name);
        o.addProperty("tool", task.tool);
        o.addProperty("state", state);
        o.addProperty("elapsed_ms", task.elapsed());
        if (task.result != null) o.add("result", parseOrString(task.result));
        if (task.error != null) o.addProperty("error", task.error);
        return o;
    }

    private static JsonElement parseOrString(String text) {
        if (text == null) return com.google.gson.JsonNull.INSTANCE;
        try {
            return JsonParser.parseString(text);
        } catch (RuntimeException notJson) {
            return new com.google.gson.JsonPrimitive(text);
        }
    }

    public void stop() {
        if (!stopped.compareAndSet(false, true)) return;
        heartbeat.shutdownNow();
        for (Task t : List.copyOf(tasks.values())) {
            if (!t.terminal()) {
                t.cancelRequested = true;
                finish(t, State.CANCELLED, null, "MSP node stopped");
            }
        }
        for (ExecutorService e : workers.values()) e.shutdownNow();
        workers.clear();
    }
}
