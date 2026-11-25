package com.buddymc.buddy.msp;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.List;

/** MSP 节点能力清单。 */
public final class MspManifest {
    private MspManifest() {
    }

    public record ToolSpec(String name, String description, JsonObject inputSchema) {
    }

    public record SignalSpec(String path, String description) {
    }

    public static JsonObject toJson(List<ToolSpec> tools, List<SignalSpec> signals) {
        JsonObject o = new JsonObject();
        o.addProperty("version", Math.max(1, tools.size() + signals.size()));
        JsonArray patterns = new JsonArray();
        patterns.add("msp/publish-subscribe");
        patterns.add("msp/request-reply");
        o.add("patterns", patterns);
        o.add("patternMetadata", new JsonObject());
        JsonArray caps = new JsonArray();
        caps.add("pub");
        caps.add("rep");
        caps.add("req");
        caps.add("sub");
        o.add("capabilities", caps);
        JsonArray sigs = new JsonArray();
        for (SignalSpec s : signals) {
            JsonObject e = new JsonObject();
            e.addProperty("path", s.path());
            e.addProperty("description", s.description());
            sigs.add(e);
        }
        o.add("signals", sigs);
        JsonArray ts = new JsonArray();
        for (ToolSpec t : tools) {
            JsonObject e = new JsonObject();
            e.addProperty("name", t.name());
            e.addProperty("description", t.description() == null ? "" : t.description());
            e.add("inputSchema", t.inputSchema() == null ? new JsonObject() : t.inputSchema());
            e.add("outputTypes", new JsonArray());
            e.add("annotations", new JsonObject());
            ts.add(e);
        }
        o.add("tools", ts);
        o.add("resources", new JsonArray());
        o.add("prompts", new JsonArray());
        JsonObject client = new JsonObject();
        client.addProperty("sampling", false);
        client.addProperty("elicitation", false);
        client.addProperty("roots", false);
        o.add("clientCapabilities", client);
        return o;
    }

    /** 空清单视为宽容（对端没给），声明了 req 才算能发调用。 */
    public static boolean peerCanRequest(JsonObject manifest) {
        if (manifest == null || manifest.size() == 0) return true;
        var caps = manifest.get("capabilities");
        if (caps == null || !caps.isJsonArray()) return true;
        for (var c : caps.getAsJsonArray()) {
            if (c.isJsonPrimitive() && "req".equals(c.getAsString())) return true;
        }
        return false;
    }
}
