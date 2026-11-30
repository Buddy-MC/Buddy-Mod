package com.buddymc.buddy.api.maps;

import com.google.gson.JsonObject;

/** One indexed MAPS node. The body is kept for P0; later versions can lazy-load it. */
public record MapsNode(
        String id,
        String modId,
        String kind,
        String path,
        String priority,
        String stage,
        String title,
        String source,
        String confidence,
        String coveredBy,
        String body
) {
    public JsonObject summary() {
        JsonObject o = new JsonObject();
        o.addProperty("id", id);
        o.addProperty("mod", modId);
        o.addProperty("kind", kind);
        o.addProperty("priority", priority);
        o.addProperty("stage", stage);
        o.addProperty("title", title);
        o.addProperty("source", source);
        o.addProperty("confidence", confidence);
        if (coveredBy != null && !coveredBy.isBlank()) o.addProperty("covered_by", coveredBy);
        return o;
    }

    public JsonObject full(boolean withBody) {
        JsonObject o = summary();
        o.addProperty("path", path);
        if (withBody && body != null) o.addProperty("body", body);
        return o;
    }
}
