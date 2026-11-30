package com.buddymc.buddy.msp;

import com.buddymc.buddy.api.agent.tool.BuddyTool;
import com.buddymc.buddy.api.maps.MapsCatalog;
import com.buddymc.buddy.api.mcp.server.ExternalHands;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Buddy 的 MSP 工具面。 */
final class MspTools {
    private static final Gson GSON = new Gson();

    private final MspMode mode;
    private final ExternalHands hands;

    MspTools(MspMode mode, ExternalHands hands) {
        this.mode = mode;
        this.hands = hands;
    }

    List<MspManifest.ToolSpec> specs() {
        List<MspManifest.ToolSpec> out = new ArrayList<>();
        out.add(tool("buddy_world", "Describe this Hand's world: stable world key, name, kind, capabilities and body-account model.",
                schema(object(), List.of())));
        out.add(tool("maps_catalog", "List installed mods that ship MAPS cards, with counts and priorities.",
                schema(object(), List.of())));
        out.add(tool("maps_search", "Search MAPS nodes by mod, kind, priority, stage or text; returns summaries.",
                schema(objectOf("mod", "string", "Mod id.", "kind", "string", "section/procedure/...",
                                "priority", "string", "P0/P1/P2", "stage", "string", "stage id",
                                "query", "string", "Text filter.", "limit", "integer", "Max results."),
                        List.of())));
        out.add(tool("maps_get", "Read one MAPS node by id, optionally with its body.",
                schema(objectOf("id", "string", "Node id, e.g. proc:watering-can.",
                                "body", "boolean", "Include the markdown body."), List.of("id"))));
        out.add(tool("maps_coverage", "Show MAPS coverage counts for one or all mods.",
                schema(objectOf("mod", "string", "Optional mod id."), List.of())));
        out.add(tool("maps_reload", "Rescan MAPS drop-in files and return the new catalog.",
                schema(object(), List.of())));
        out.add(tool("buddy_list", "List the live buddies and who has claimed them.",
                schema(object(), List.of())));
        out.add(tool("buddy_claim", "Claim a buddy for this connection before driving it.",
                schema(objectOf("companion", "string", "Buddy id or name.", "token", "string", "Optional claim token."),
                        List.of("companion"))));
        out.add(tool("buddy_release", "Release a buddy claimed by this connection.",
                schema(objectOf("companion", "string", "Buddy id or name."), List.of("companion"))));
        out.add(tool("buddy_tools", "List the body tools a buddy can run.",
                schema(object(), List.of())));
        out.add(tool("buddy_guide", "Read the body/tool/API guide for a buddy.",
                schema(objectOf("companion", "string", "Buddy id or name."), List.of("companion"))));
        out.add(tool("buddy_state", "Read a buddy's current <runtime_state>.",
                schema(objectOf("companion", "string", "Buddy id or name."), List.of("companion"))));
        out.add(tool("buddy_say", "Make a buddy speak in game. Requires a claim.",
                schema(objectOf("companion", "string", "Buddy id or name.", "text", "string", "What to say."),
                        List.of("companion", "text"))));
        out.add(tool("buddy_voice", "Speak a text chunk through the buddy's bound voice without adding a chat line. "
                        + "Use this for sentence-level streaming from the model; set reset=true at a new turn to stop "
                        + "the previous turn's audio. Requires a claim.",
                schema(objectOf("companion", "string", "Buddy id or name.",
                                "text", "string", "Text chunk to speak; omit when reset=true.",
                                "reset", "boolean", "Stop the previous turn before speaking."),
                        List.of("companion"))));
        out.add(tool("buddy_bubble", "Set the companion's head-bubble body text (client-side; no chat, no voice). "
                        + "Empty clears it.",
                schema(objectOf("companion", "string", "Buddy id or name.", "text", "string", "Full text to show."),
                        List.of("companion"))));
        out.add(tool("buddy_think", "Set the companion's head-bubble thinking status.",
                schema(objectOf("companion", "string", "Buddy id or name.", "thinking", "boolean", "Thinking or not."),
                        List.of("companion", "thinking"))));
        out.add(tool("buddy_create", "Summon a new buddy by name.",
                schema(objectOf("name", "string", "3-16 letters, digits or underscore."), List.of("name"))));
        out.add(tool("buddy_despawn", "Log a buddy out like a real player. Keeps playerdata and inventory; summon brings it back.",
                schema(objectOf("companion", "string", "Buddy id or name."), List.of("companion"))));
        out.add(tool("buddy_delete", "Dismiss a buddy permanently. Requires a claim.",
                schema(objectOf("companion", "string", "Buddy id or name."), List.of("companion"))));
        out.add(tool("buddy_call", "Run a quick body tool and wait up to a few seconds. Long tools: use buddy_do.",
                schema(objectOf("companion", "string", "Buddy id or name.", "tool", "string", "Body tool name.",
                        "args", "object", "Tool arguments.", "timeout_ms", "integer", "Max wait; capped by the node."),
                        List.of("companion", "tool"))));
        out.add(tool("buddy_do", "Submit a body tool asynchronously; returns a task id. Progress and completion arrive as buddy.task signals.",
                schema(objectOf("companion", "string", "Buddy id or name.", "tool", "string", "Body tool name.",
                        "args", "object", "Tool arguments."), List.of("companion", "tool"))));
        out.add(tool("buddy_task", "Read one task's state and result.",
                schema(objectOf("task_id", "string", "Task id from buddy_do / buddy_call."), List.of("task_id"))));
        out.add(tool("buddy_tasks", "List recent tasks, optionally for one buddy.",
                schema(objectOf("companion", "string", "Buddy id or name.", "limit", "integer", "How many (default 20)."),
                        List.of())));
        out.add(tool("buddy_wait", "Wait for a task to finish, or return its running state.",
                schema(objectOf("task_id", "string", "Task id.", "timeout_ms", "integer", "Max wait in ms."),
                        List.of("task_id"))));
        out.add(tool("buddy_cancel", "Cancel a queued or running task.",
                schema(objectOf("task_id", "string", "Task id."), List.of("task_id"))));
        return out;
    }

    JsonElement call(MspConnection conn, String name, JsonObject args) {
        return switch (name) {
            case "buddy_world" -> mode.worldDescriptor();
            case "maps_catalog" -> MapsCatalog.shared().catalogJson();
            case "maps_search" -> MapsCatalog.shared().search(args);
            case "maps_get" -> MapsCatalog.shared().get(required(args, "id"),
                    args.has("body") && args.get("body").getAsBoolean());
            case "maps_coverage" -> MapsCatalog.shared().coverage(optStr(args, "mod") == null
                    ? "" : optStr(args, "mod"));
            case "maps_reload" -> {
                MapsCatalog.reload();
                yield MapsCatalog.shared().catalogJson();
            }
            case "buddy_list" -> list();
            case "buddy_claim" -> mode.claim(conn, resolve(required(args, "companion")), optStr(args, "token"));
            case "buddy_release" -> {
                mode.release(conn, resolve(required(args, "companion")));
                JsonObject ok = new JsonObject();
                ok.addProperty("ok", true);
                yield ok;
            }
            case "buddy_tools" -> tools();
            case "buddy_guide" -> {
                UUID c = resolve(required(args, "companion"));
                JsonObject o = new JsonObject();
                o.addProperty("text", await(hands.guide(c), 15));
                yield o;
            }
            case "buddy_state" -> {
                UUID c = resolve(required(args, "companion"));
                JsonObject o = new JsonObject();
                o.addProperty("text", await(hands.runtimeState(c), 15));
                yield o;
            }
            case "buddy_say" -> {
                UUID c = requireClaim(conn, resolve(required(args, "companion")));
                JsonObject o = new JsonObject();
                o.addProperty("ok", Boolean.TRUE.equals(await(hands.say(c, required(args, "text")), 10)));
                yield o;
            }
            case "buddy_voice" -> {
                UUID c = requireClaim(conn, resolve(required(args, "companion")));
                boolean reset = args.has("reset") && args.get("reset").getAsBoolean();
                String text = optStr(args, "text");
                JsonObject o = new JsonObject();
                o.addProperty("ok", Boolean.TRUE.equals(await(hands.voice(c, text, reset), 10)));
                yield o;
            }
            case "buddy_bubble" -> {
                UUID c = requireClaim(conn, resolve(required(args, "companion")));
                JsonObject o = new JsonObject();
                o.addProperty("ok", Boolean.TRUE.equals(await(hands.bubble(c, optStr(args, "text")), 10)));
                yield o;
            }
            case "buddy_think" -> {
                UUID c = requireClaim(conn, resolve(required(args, "companion")));
                boolean thinking = args.has("thinking") && args.get("thinking").getAsBoolean();
                JsonObject o = new JsonObject();
                o.addProperty("ok", Boolean.TRUE.equals(await(hands.think(c, thinking), 10)));
                yield o;
            }
            case "buddy_create" -> {
                JsonObject o = new JsonObject();
                o.addProperty("ok", Boolean.TRUE.equals(await(hands.create(required(args, "name")), 10)));
                yield o;
            }
            case "buddy_despawn" -> {
                UUID c = requireClaim(conn, resolve(required(args, "companion")));
                JsonObject o = new JsonObject();
                o.addProperty("ok", mode.despawn(c));
                yield o;
            }
            case "buddy_delete" -> {
                UUID c = requireClaim(conn, resolve(required(args, "companion")));
                JsonObject o = new JsonObject();
                o.addProperty("ok", Boolean.TRUE.equals(await(hands.delete(c), 10)));
                yield o;
            }
            case "buddy_call" -> call(conn, args);
            case "buddy_do" -> doTask(conn, args);
            case "buddy_task" -> mode.tasks().status(required(args, "task_id"));
            case "buddy_tasks" -> {
                UUID c = optStr(args, "companion") == null ? null : resolve(optStr(args, "companion"));
                int limit = optInt(args, "limit", 20);
                JsonArray a = new JsonArray();
                for (JsonObject t : mode.tasks().recent(c, limit)) a.add(t);
                JsonObject o = new JsonObject();
                o.add("tasks", a);
                yield o;
            }
            case "buddy_wait" -> mode.tasks().waitFor(required(args, "task_id"),
                    clamp(optInt(args, "timeout_ms", 4000), 100, 120_000));
            case "buddy_cancel" -> mode.tasks().cancel(required(args, "task_id"));
            default -> throw new IllegalArgumentException("unknown tool: " + name);
        };
    }

    private JsonObject list() {
        JsonArray a = new JsonArray();
        for (ExternalHands.Companion c : mode.companions()) {
            JsonObject o = new JsonObject();
            o.addProperty("companion", c.uuid().toString());
            o.addProperty("name", c.name());
            String by = mode.claimedByLabel(c.uuid());
            if (by != null) o.addProperty("claimed_by", by);
            a.add(o);
        }
        JsonObject out = new JsonObject();
        out.add("buddies", a);
        return out;
    }

    private JsonObject tools() {
        JsonArray a = new JsonArray();
        try {
            for (BuddyTool t : hands.tools().get(10, TimeUnit.SECONDS)) {
                JsonObject o = new JsonObject();
                o.addProperty("name", t.name());
                o.addProperty("description", t.description());
                o.add("inputSchema", GSON.toJsonTree(t.parameterSchema()));
                a.add(o);
            }
        } catch (Exception e) {
            throw new IllegalStateException("could not list body tools: " + e.getMessage(), e);
        }
        JsonObject out = new JsonObject();
        out.add("tools", a);
        return out;
    }

    private JsonObject call(MspConnection conn, JsonObject args) {
        UUID c = requireClaim(conn, resolve(required(args, "companion")));
        String tool = required(args, "tool");
        JsonObject toolArgs = args.has("args") && args.get("args").isJsonObject()
                ? args.getAsJsonObject("args") : new JsonObject();
        int wait = clamp(optInt(args, "timeout_ms", mode.config().syncWaitMs()), 100, 30_000);
        wait = Math.min(wait, mode.config().syncWaitMs());
        MspTasks.Task task = mode.tasks().submit(c, tool, toolArgs.toString());
        return mode.tasks().waitFor(task.id, wait);
    }

    private JsonObject doTask(MspConnection conn, JsonObject args) {
        UUID c = requireClaim(conn, resolve(required(args, "companion")));
        String tool = required(args, "tool");
        JsonObject toolArgs = args.has("args") && args.get("args").isJsonObject()
                ? args.getAsJsonObject("args") : new JsonObject();
        MspTasks.Task task = mode.tasks().submit(c, tool, toolArgs.toString());
        JsonObject o = new JsonObject();
        o.addProperty("task_id", task.id);
        o.addProperty("companion", c.toString());
        o.addProperty("state", "queued");
        return o;
    }

    private UUID resolve(String word) {
        if (word == null || word.isBlank()) throw new IllegalArgumentException("companion is required");
        try {
            UUID id = UUID.fromString(word);
            for (ExternalHands.Companion c : mode.companions()) {
                if (c.uuid().equals(id)) return id;
            }
            throw new IllegalArgumentException("no such buddy on this client: " + word);
        } catch (IllegalArgumentException notUuid) {
            // fall through to name
        }
        UUID found = null;
        for (ExternalHands.Companion c : mode.companions()) {
            if (c.name().equals(word) || c.name().equalsIgnoreCase(word)) {
                if (found != null) throw new IllegalArgumentException("ambiguous buddy name: " + word);
                found = c.uuid();
            }
        }
        if (found == null) throw new IllegalArgumentException("no such buddy: " + word);
        return found;
    }

    private UUID requireClaim(MspConnection conn, UUID companion) {
        if (!mode.claimedBy(conn, companion)) {
            throw new IllegalStateException("buddy is not claimed by this connection; call buddy_claim first");
        }
        return companion;
    }

    private static String required(JsonObject args, String key) {
        String v = optStr(args, key);
        if (v == null || v.isBlank()) throw new IllegalArgumentException("missing argument: " + key);
        return v;
    }

    private static String optStr(JsonObject args, String key) {
        JsonElement e = args.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString() ? e.getAsString() : null;
    }

    private static int optInt(JsonObject args, String key, int def) {
        JsonElement e = args.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsInt() : def;
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    @SuppressWarnings("unchecked")
    private static <T> T await(CompletableFuture<T> future, int seconds) {
        try {
            return future.get(seconds, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new IllegalStateException(e.getMessage() == null ? e.toString() : e.getMessage(), e);
        }
    }

    private static MspManifest.ToolSpec tool(String name, String description, JsonObject schema) {
        return new MspManifest.ToolSpec(name, description, schema);
    }

    private static JsonObject object() {
        JsonObject o = new JsonObject();
        o.addProperty("type", "object");
        o.add("properties", new JsonObject());
        o.addProperty("additionalProperties", false);
        return o;
    }

    private static JsonObject objectOf(String... kv) {
        JsonObject o = object();
        JsonObject props = new JsonObject();
        for (int i = 0; i + 2 < kv.length; i += 3) {
            JsonObject p = new JsonObject();
            p.addProperty("type", kv[i + 1]);
            p.addProperty("description", kv[i + 2]);
            props.add(kv[i], p);
        }
        o.add("properties", props);
        o.addProperty("additionalProperties", true);
        return o;
    }

    private static JsonObject schema(JsonObject schema, List<String> required) {
        JsonArray req = new JsonArray();
        for (String r : required) req.add(r);
        schema.add("required", req);
        return schema;
    }
}
