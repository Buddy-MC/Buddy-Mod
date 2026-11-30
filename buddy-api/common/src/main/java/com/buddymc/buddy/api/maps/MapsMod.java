package com.buddymc.buddy.api.maps;

import com.google.gson.JsonObject;

import java.util.List;

/** A loaded mod with a MAPS card and its indexed nodes. */
public record MapsMod(
        String id,
        String name,
        String version,
        JsonObject card,
        List<MapsNode> nodes,
        JsonObject counts,
        JsonObject priorities
) {
}
