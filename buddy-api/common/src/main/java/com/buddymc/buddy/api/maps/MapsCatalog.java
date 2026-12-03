package com.buddymc.buddy.api.maps;

import com.buddymc.buddy.api.platform.Services;
import com.buddymc.buddy.api.platform.services.IPlatformHelper;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * Read-only MAPS catalog for the currently loaded mods.
 *
 * <p>P0 scope: discover each mod's {@code agent/modcard.json}, follow the
 * playbook manifest, index the listed Markdown/JSON nodes, and expose search
 * and get over MSP. Overlay layers are planned for P2.
 *
 * <p>No mod code is loaded or executed; only resources are read.
 */
public final class MapsCatalog {
    private static volatile MapsCatalog shared;

    private final List<MapsMod> mods;
    private final Map<String, MapsNode> byId;
    private final List<String> diagnostics;
    private final long generation;

    private MapsCatalog(List<MapsMod> mods, Map<String, MapsNode> byId,
                        List<String> diagnostics, long generation) {
        this.mods = List.copyOf(mods);
        this.byId = Map.copyOf(byId);
        this.diagnostics = List.copyOf(diagnostics);
        this.generation = generation;
    }

    /** Scan the current platform's loaded mods once; safe to call from any thread. */
    public static MapsCatalog shared() {
        MapsCatalog local = shared;
        if (local != null) return local;
        synchronized (MapsCatalog.class) {
            if (shared == null) shared = scanPlatform();
            return shared;
        }
    }

    public static void reload() {
        synchronized (MapsCatalog.class) {
            shared = null;
        }
    }

    public static MapsCatalog scanPlatform() {
        IPlatformHelper platform = Services.platform();
        Path overlayRoot = platform.getConfigDir().resolve("buddy").resolve("maps");
        MapsResourceSource source = (modId, path) -> {
            // P0 config drop-in: <config>/buddy/maps/<modid>/... mirrors the
            // files inside the mod's agent/ directory. Data-pack overlays are P2.
            String rel = path.startsWith("agent/") ? path.substring("agent/".length()) : path;
            Path overlay = overlayRoot.resolve(modId).resolve(rel);
            if (Files.isRegularFile(overlay)) return overlay;
            // 模组自己带的 agent/ 优先;没有就用 Buddy 内置的 P0 快照(buddy jar 里的 maps/<modId>/)。
            Path own = platform.modResource(modId, path);
            if (own != null) return own;
            return platform.modResource("buddy", "maps/" + modId + "/" + rel);
        };

        // A MAPS package can be tested before the target mod exists. If a
        // config drop-in has a modcard, include it as an overlay-only catalog
        // entry; it can describe knowledge, but cannot perform actions.
        java.util.LinkedHashSet<String> ids = new java.util.LinkedHashSet<>(platform.modIds());
        try (var dirs = Files.list(overlayRoot)) {
            dirs.filter(Files::isDirectory).forEach(dir -> {
                if (Files.isRegularFile(dir.resolve("modcard.json"))) {
                    ids.add(dir.getFileName().toString());
                }
            });
        } catch (Exception ignored) {
            // no config overlay yet
        }
        return scan(
                List.copyOf(ids),
                source,
                platform::modVersion,
                platform::modName
        );
    }

    /** Testable entry point; the source maps a mod-relative path to a file. */
    public static MapsCatalog scan(
            List<String> modIds,
            MapsResourceSource source
    ) {
        return scan(modIds, source, id -> null, id -> null);
    }

    public static MapsCatalog scan(
            List<String> modIds,
            MapsResourceSource source,
            Function<String, String> versions,
            Function<String, String> names
    ) {
        List<MapsMod> mods = new ArrayList<>();
        Map<String, MapsNode> byId = new LinkedHashMap<>();
        List<String> diagnostics = new ArrayList<>();
        Map<String, String> files = new LinkedHashMap<>();

        for (String modId : modIds) {
            try {
                Path cardPath = source.resource(modId, "agent/modcard.json");
                if (cardPath == null) {
                    cardPath = source.resource(modId, "assets/" + modId + "/agent/modcard.json");
                }
                if (cardPath == null) continue;

                JsonObject card = readJson(cardPath);
                if (card == null) {
                    diagnostics.add(modId + ": modcard.json is not valid JSON");
                    continue;
                }

                List<MapsNode> nodes = new ArrayList<>();
                Path manifestPath = source.resource(modId, "agent/playbook/manifest.json");
                if (manifestPath != null) {
                    JsonObject manifest = readJson(manifestPath);
                    JsonArray entries = manifest != null && manifest.has("entries")
                            && manifest.get("entries").isJsonArray()
                            ? manifest.getAsJsonArray("entries") : new JsonArray();
                    for (JsonElement el : entries) {
                        if (!el.isJsonObject()) continue;
                        MapsNode node = readNode(modId, el.getAsJsonObject(), source, files, diagnostics);
                        if (node == null) continue;
                        if (byId.putIfAbsent(node.id(), node) != null) {
                            diagnostics.add(modId + ": duplicate node id " + node.id());
                            continue;
                        }
                        nodes.add(node);
                    }
                } else {
                    diagnostics.add(modId + ": no agent/playbook/manifest.json");
                }

                JsonObject counts = nodeCounts(nodes);
                Path registry = source.resource(modId, "agent/knowledge/registry.json");
                if (registry != null) {
                    JsonObject reg = readJson(registry);
                    if (reg != null && reg.has("counts") && reg.get("counts").isJsonObject()) {
                        for (Map.Entry<String, JsonElement> e : reg.getAsJsonObject("counts").entrySet()) {
                            counts.add(e.getKey(), e.getValue());
                        }
                    }
                }

                String name = firstString(card, "name");
                if (name.isBlank()) name = names.apply(modId);
                String version = firstString(card, "version");
                if (version.isBlank()) version = versions.apply(modId);
                mods.add(new MapsMod(modId, name == null ? modId : name,
                        version == null ? "" : version, card, List.copyOf(nodes), counts, priorityCounts(nodes)));
            } catch (RuntimeException bad) {
                diagnostics.add(modId + ": " + bad.getMessage());
            }
        }

        mods.sort(Comparator.comparing(MapsMod::id));
        return new MapsCatalog(mods, byId, diagnostics, System.currentTimeMillis());
    }

    private static MapsNode readNode(
            String modId,
            JsonObject entry,
            MapsResourceSource source,
            Map<String, String> files,
            List<String> diagnostics
    ) {
        String id = firstString(entry, "id");
        if (id.isBlank()) {
            diagnostics.add(modId + ": manifest entry without id");
            return null;
        }
        String kind = firstString(entry, "kind");
        if (kind.isBlank()) kind = "section";
        String rel = firstString(entry, "path");
        if (rel.isBlank()) {
            diagnostics.add(modId + ": " + id + " has no path");
            return null;
        }

        String resource;
        try {
            Path base = Path.of("agent", "playbook");
            Path resolved = base.resolve(rel).normalize();
            resource = resolved.toString().replace('\\', '/');
        } catch (RuntimeException bad) {
            diagnostics.add(modId + ": bad path for " + id + ": " + rel);
            return null;
        }
        if (!resource.startsWith("agent/")) {
            diagnostics.add(modId + ": " + id + " escapes agent/: " + rel);
            return null;
        }
        Path file = source.resource(modId, resource);
        if (file == null) {
            diagnostics.add(modId + ": " + id + " missing " + resource);
            return null;
        }
        String body = files.computeIfAbsent(modId + "\0" + resource, ignored -> readText(file));
        String title = firstHeading(body);
        if (title.isBlank()) title = firstString(entry, "title");
        if (title.isBlank()) title = id;
        return new MapsNode(
                id,
                modId,
                kind,
                resource,
                firstString(entry, "priority").isBlank() ? "P2" : firstString(entry, "priority"),
                firstString(entry, "stage"),
                title,
                firstString(entry, "source"),
                firstString(entry, "confidence").isBlank() ? "medium" : firstString(entry, "confidence"),
                firstString(entry, "covered_by"),
                body
        );
    }

    private static JsonObject nodeCounts(List<MapsNode> nodes) {
        JsonObject out = new JsonObject();
        for (MapsNode node : nodes) {
            String key = switch (node.kind()) {
                case "section" -> "sections";
                case "procedure" -> "procedures";
                case "example" -> "examples";
                case "pitfall" -> "pitfalls";
                case "troubleshooting" -> "troubleshooting";
                default -> "other";
            };
            int n = out.has(key) ? out.get(key).getAsInt() : 0;
            out.addProperty(key, n + 1);
        }
        return out;
    }

    private static JsonObject priorityCounts(List<MapsNode> nodes) {
        JsonObject out = new JsonObject();
        for (MapsNode node : nodes) {
            String key = node.priority().isBlank() ? "P2" : node.priority();
            int n = out.has(key) ? out.get(key).getAsInt() : 0;
            out.addProperty(key, n + 1);
        }
        return out;
    }

    public JsonObject catalogJson() {
        JsonObject out = new JsonObject();
        out.addProperty("generation", generation);
        out.addProperty("mods_count", mods.size());
        JsonArray list = new JsonArray();
        for (MapsMod mod : mods) {
            JsonObject o = new JsonObject();
            o.addProperty("id", mod.id());
            o.addProperty("name", mod.name());
            o.addProperty("version", mod.version());
            o.add("counts", mod.counts());
            o.add("priorities", mod.priorities());
            if (mod.card().has("agent") && mod.card().get("agent").isJsonObject()) {
                JsonObject agent = mod.card().getAsJsonObject("agent");
                if (agent.has("one_liner")) o.addProperty("one_liner", agent.get("one_liner").getAsString());
            }
            list.add(o);
        }
        out.add("mods", list);
        JsonArray diag = new JsonArray();
        diagnostics.forEach(diag::add);
        out.add("diagnostics", diag);
        return out;
    }

    public JsonObject search(JsonObject query) {
        String mod = firstString(query, "mod");
        String kind = firstString(query, "kind");
        String priority = firstString(query, "priority");
        String stage = firstString(query, "stage");
        String needle = firstString(query, "query").toLowerCase(Locale.ROOT);
        int limit = query.has("limit") && query.get("limit").isJsonPrimitive()
                ? Math.max(1, Math.min(50, query.get("limit").getAsInt())) : 10;

        JsonArray hits = new JsonArray();
        for (MapsNode node : byId.values()) {
            if (!mod.isBlank() && !mod.equals(node.modId())) continue;
            if (!kind.isBlank() && !kind.equals(node.kind())) continue;
            if (!priority.isBlank() && !priority.equals(node.priority())) continue;
            if (!stage.isBlank() && !stage.equals(node.stage())) continue;
            if (!needle.isBlank()) {
                String text = (node.id() + "\n" + node.title() + "\n" + node.body()).toLowerCase(Locale.ROOT);
                if (!text.contains(needle)) continue;
            }
            hits.add(node.summary());
            if (hits.size() >= limit) break;
        }
        JsonObject out = new JsonObject();
        out.add("nodes", hits);
        return out;
    }

    public JsonObject get(String id, boolean body) {
        MapsNode node = byId.get(id);
        if (node == null) {
            JsonObject out = new JsonObject();
            out.addProperty("ok", false);
            out.addProperty("error", "no such MAPS node: " + id);
            return out;
        }
        JsonObject out = node.full(body);
        out.addProperty("ok", true);
        return out;
    }

    public JsonObject coverage(String modId) {
        JsonObject out = new JsonObject();
        JsonArray mods = new JsonArray();
        for (MapsMod mod : this.mods) {
            if (!modId.isBlank() && !modId.equals(mod.id())) continue;
            JsonObject o = new JsonObject();
            o.addProperty("id", mod.id());
            o.add("counts", mod.counts());
            o.add("priorities", mod.priorities());
            int deep = 0;
            for (MapsNode node : mod.nodes()) {
                if (node.coveredBy() != null && !node.coveredBy().isBlank()) deep++;
            }
            o.addProperty("deep_dives", deep);
            mods.add(o);
        }
        out.add("mods", mods);
        return out;
    }

    public List<String> diagnostics() {
        return diagnostics;
    }

    public long generation() {
        return generation;
    }

    private static String firstHeading(String body) {
        for (String line : body.split("\\R", 8)) {
            if (line.startsWith("# ")) return line.substring(2).trim();
        }
        return "";
    }

    private static JsonObject readJson(Path path) {
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8));
            return parsed.isJsonObject() ? parsed.getAsJsonObject() : null;
        } catch (Exception bad) {
            return null;
        }
    }

    private static String readText(Path path) {
        try {
            return Files.readString(path, StandardCharsets.UTF_8);
        } catch (Exception bad) {
            return "";
        }
    }

    private static String firstString(JsonObject o, String key) {
        return o != null && o.has(key) && o.get(key).isJsonPrimitive()
                && o.getAsJsonPrimitive(key).isString() ? o.get(key).getAsString() : "";
    }
}
