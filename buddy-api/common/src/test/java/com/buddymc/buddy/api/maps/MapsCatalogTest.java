package com.buddymc.buddy.api.maps;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MapsCatalogTest {

    @TempDir
    Path root;

    @Test
    void scansCardManifestAndRegistry() throws Exception {
        write("agent/modcard.json", """
                {"schema":1,"id":"testmod","name":"Test Mod","version":"1.2.3",
                 "agent":{"one_liner":"test one liner"}}
                """);
        write("agent/playbook/manifest.json", """
                {"schema":1,"mod":"testmod","entries":[
                  {"id":"guide:p1-01","kind":"section","path":"sections/p1-01.md",
                   "priority":"P0","stage":"stage:farm","source":"guide:1-2"},
                  {"id":"proc:a","kind":"procedure","path":"procedures/a.md",
                   "priority":"P0","stage":"stage:farm","covered_by":""}
                ]}
                """);
        write("agent/playbook/sections/p1-01.md", "# Section One\n\nDo the farm thing.\n");
        write("agent/playbook/procedures/a.md", "# Procedure A\n\nid: proc:a\n");
        write("agent/knowledge/registry.json", """
                {"schema":1,"counts":{"items":2,"blocks":1}}
                """);

        MapsCatalog catalog = MapsCatalog.scan(List.of("testmod"),
                (modId, path) -> root.resolve(path));

        JsonObject card = catalog.catalogJson();
        assertEquals(1, card.getAsJsonArray("mods").size());
        assertEquals(2, card.getAsJsonArray("mods").get(0).getAsJsonObject()
                .getAsJsonObject("counts").get("items").getAsInt());
        assertEquals(2, card.getAsJsonArray("mods").get(0).getAsJsonObject()
                .getAsJsonObject("counts").get("sections").getAsInt()
                + card.getAsJsonArray("mods").get(0).getAsJsonObject()
                .getAsJsonObject("counts").get("procedures").getAsInt());

        JsonObject search = catalog.search(JsonParser.parseString("""
                {"kind":"section","priority":"P0","query":"farm"}
                """).getAsJsonObject());
        assertEquals(1, search.getAsJsonArray("nodes").size());

        JsonObject hit = catalog.get("guide:p1-01", true);
        assertEquals(true, hit.get("ok").getAsBoolean());
        assertTrue(hit.get("body").getAsString().contains("farm thing"));

        JsonObject coverage = catalog.coverage("testmod");
        assertEquals(1, coverage.getAsJsonArray("mods").size());
        assertEquals(0, coverage.getAsJsonArray("mods").get(0).getAsJsonObject()
                .get("deep_dives").getAsInt());
    }

    @Test
    void scansTheFullFlavorExampleWhenPresent() throws Exception {
        Path example = Path.of("..", "..", "..", "MAPS", "examples",
                "flavor-immersed-daily-argo");
        Assumptions.assumeTrue(Files.exists(example.resolve("modcard.json")),
                "MAPS example checkout is not beside Buddy-Mod");

        Path agent = root.resolve("agent");
        Files.createDirectories(agent);
        Files.copy(example.resolve("modcard.json"), agent.resolve("modcard.json"));
        copyTree(example.resolve("playbook"), agent.resolve("playbook"));
        copyTree(example.resolve("knowledge"), agent.resolve("knowledge"));

        MapsCatalog catalog = MapsCatalog.scan(List.of("flavor_immersed_daily_argo"),
                (modId, path) -> root.resolve(path));

        JsonObject mod = catalog.catalogJson().getAsJsonArray("mods").get(0).getAsJsonObject();
        assertEquals(56, mod.getAsJsonObject("counts").get("sections").getAsInt());
        assertEquals(484, mod.getAsJsonObject("counts").get("items").getAsInt());
        assertEquals(6, catalog.coverage("flavor_immersed_daily_argo")
                .getAsJsonArray("mods").get(0).getAsJsonObject().get("deep_dives").getAsInt());

        JsonObject rain = catalog.search(JsonParser.parseString("""
                {"mod":"flavor_immersed_daily_argo","kind":"section","priority":"P0","query":"洒水壶"}
                """).getAsJsonObject());
        assertTrue(rain.getAsJsonArray("nodes").size() >= 1);
    }

    @Test
    void scansTheFullFlavorParentExampleWhenPresent() throws Exception {
        Path example = Path.of("..", "..", "..", "MAPS", "examples",
                "flavor-immersed-daily");
        Assumptions.assumeTrue(Files.exists(example.resolve("modcard.json")),
                "MAPS parent example checkout is not beside Buddy-Mod");

        Path parentRoot = root.resolve("parent-root");
        Path agent = parentRoot.resolve("agent");
        Files.createDirectories(agent);
        Files.copy(example.resolve("modcard.json"), agent.resolve("modcard.json"));
        copyTree(example.resolve("playbook"), agent.resolve("playbook"));
        copyTree(example.resolve("knowledge"), agent.resolve("knowledge"));

        MapsCatalog catalog = MapsCatalog.scan(List.of("flavor_immersed_daily"),
                (modId, path) -> parentRoot.resolve(path));

        JsonObject mod = catalog.catalogJson().getAsJsonArray("mods").get(0).getAsJsonObject();
        JsonObject counts = mod.getAsJsonObject("counts");
        assertEquals(18, counts.get("sections").getAsInt());
        assertEquals(11, counts.get("procedures").getAsInt());
        assertEquals(4, counts.get("pitfalls").getAsInt());
        assertEquals(27, counts.get("items").getAsInt());
        assertEquals(24, counts.get("blocks").getAsInt());
        assertEquals(10, catalog.coverage("flavor_immersed_daily")
                .getAsJsonArray("mods").get(0).getAsJsonObject().get("deep_dives").getAsInt());

        JsonObject board = catalog.search(JsonParser.parseString("""
                {"mod":"flavor_immersed_daily","kind":"procedure","query":"砧板"}
                """).getAsJsonObject());
        assertTrue(board.getAsJsonArray("nodes").size() >= 1);
    }

    private static void copyTree(Path from, Path to) throws Exception {
        Files.walk(from).forEach(source -> {
            try {
                Path target = to.resolve(from.relativize(source).toString());
                if (Files.isDirectory(source)) {
                    Files.createDirectories(target);
                } else {
                    Files.createDirectories(target.getParent());
                    Files.copy(source, target);
                }
            } catch (Exception bad) {
                throw new RuntimeException(bad);
            }
        });
    }

    private void write(String path, String text) throws Exception {
        Path file = root.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }
}
