package za.co.neroland.nerocolonies.colony;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.content.Blueprint;
import za.co.neroland.nerocolonies.content.ModBuildingRules;

/**
 * The planetary upgrade chains (0.19.0): NeroColonies ships level I of each of the twelve planetary buildings and
 * Nerospace ships levels II and III as mod buildings. Without Nerospace each level I stands alone on its own
 * footprint; with Nerospace checked out next to this repository the whole chain resolves, grows, fits the
 * default plot limit and keeps every NeroColonies block on its plot cell from level II to III.
 */
class PlanetaryChainsTest {

    private static final int MAX_FOOTPRINT = 32;
    private static final int MAX_HEIGHT = 40;

    private static Path repoRoot() {
        Path dir = Path.of("").toAbsolutePath();
        while (dir != null && !Files.isDirectory(dir.resolve("common").resolve("src").resolve("main"))) {
            dir = dir.getParent();
        }
        assertNotNull(dir, "repository root not found");
        return dir;
    }

    /** Nerospace's mod-building folder next to this checkout, or null. */
    private static Path nerospaceFolder() {
        Path parent = repoRoot().getParent();
        if (parent == null) {
            return null;
        }
        Path folder = parent.resolve("nerospace/common/src/main/resources/data/nerospace/nerocolonies/blueprints");
        return Files.isDirectory(folder) ? folder : null;
    }

    private record Loaded(Blueprint blueprint, JsonObject json) {
    }

    private static void load(String namespace, Path root, Map<Identifier, Loaded> out) throws IOException {
        List<Path> files;
        try (Stream<Path> walk = Files.walk(root)) {
            files = walk.filter(p -> p.toString().endsWith(".json")).sorted().toList();
        }
        for (Path file : files) {
            String rel = root.relativize(file).toString().replace('\\', '/');
            Identifier id = Identifier.fromNamespaceAndPath(namespace, rel.substring(0, rel.length() - 5));
            JsonObject json = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            out.put(id, new Loaded(Blueprint.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow().withId(id), json));
        }
    }

    private static Map<Identifier, Loaded> planetary() throws IOException {
        Map<Identifier, Loaded> out = new LinkedHashMap<>();
        load("nerocolonies", repoRoot().resolve(
                "common/src/main/resources/data/nerocolonies/nerocolonies/blueprints/planetary"), out);
        // the folder is planetary/, so the ids need that prefix
        Map<Identifier, Loaded> prefixed = new LinkedHashMap<>();
        out.forEach((id, loaded) -> {
            Identifier real = Identifier.fromNamespaceAndPath("nerocolonies", "planetary/" + id.getPath());
            prefixed.put(real, new Loaded(loaded.blueprint().withId(real), loaded.json()));
        });
        return prefixed;
    }

    private static Map<Identifier, Blueprint> blueprints(Map<Identifier, Loaded> loaded) {
        Map<Identifier, Blueprint> out = new LinkedHashMap<>();
        loaded.forEach((id, l) -> out.put(id, l.blueprint()));
        return out;
    }

    private static List<Blueprint> chain(Map<Identifier, Blueprint> all, Blueprint start) {
        List<Blueprint> chain = new ArrayList<>();
        Set<Identifier> seen = new HashSet<>();
        Blueprint at = start;
        while (at != null && seen.add(at.id())) {
            chain.add(at);
            at = at.upgradeTo().map(all::get).orElse(null);
        }
        return chain;
    }

    @Test
    @DisplayName("without Nerospace every planetary level I upgrades nowhere, quietly, and reserves only itself")
    void standsAloneWithoutNerospace() throws IOException {
        Map<Identifier, Blueprint> all = blueprints(planetary());
        assertEquals(12, all.size(), "twelve planetary level-I buildings");
        Set<String> namespaces = Set.of("nerocolonies");
        for (Blueprint blueprint : all.values()) {
            assertEquals(1, blueprint.level(), blueprint.id().toString());
            Identifier next = blueprint.upgradeTo().orElse(null);
            assertNotNull(next, blueprint.id() + " names its Nerospace level II");
            assertEquals("nerospace", next.getNamespace(), blueprint.id().toString());
            assertEquals(blueprint.id().getPath().substring("planetary/".length()) + "_2", next.getPath());
            assertTrue(ModBuildingRules.absentOptionalTarget(blueprint.id(), next, ns -> false, namespaces),
                    blueprint.id() + ": Nerospace absent, a quiet note");
            assertTrue(ModBuildingRules.absentOptionalTarget(blueprint.id(), next, "nerospace"::equals, namespaces),
                    blueprint.id() + ": an older Nerospace without blueprints, a quiet note");
            assertEquals(new Plots.Reserve(blueprint.width(), blueprint.depth()),
                    Plots.reserve(all, blueprint, MAX_FOOTPRINT, MAX_HEIGHT),
                    blueprint.id() + " reserves exactly its own footprint");
        }
    }

    @Test
    @DisplayName("with Nerospace every planetary chain resolves I to III, grows, fits and keeps its colony blocks")
    void chainsWithNerospace() throws IOException {
        Path folder = nerospaceFolder();
        Assumptions.assumeTrue(folder != null, "Nerospace is not checked out next to this repository");
        Map<Identifier, Loaded> loaded = planetary();
        load("nerospace", folder, loaded);
        Map<Identifier, Blueprint> all = blueprints(loaded);
        int chains = 0;
        for (Blueprint start : all.values()) {
            if (!"nerocolonies".equals(start.id().getNamespace())) {
                continue;
            }
            Identifier next = start.upgradeTo().orElseThrow();
            assertFalse(ModBuildingRules.absentOptionalTarget(start.id(), next, "nerospace"::equals,
                    Set.of("nerocolonies", "nerospace")), "present targets are never quiet");
            List<Blueprint> chain = chain(all, start);
            assertEquals(List.of(1, 2, 3), chain.stream().map(Blueprint::level).toList(), start.id() + " " + chain);
            for (int i = 1; i < chain.size(); i++) {
                assertFalse(Plots.shrinks(chain.get(i - 1), chain.get(i)), chain.get(i - 1).id() + " shrinks");
                assertTrue(ModBuildingRules.pure(chain.get(i)), chain.get(i).id() + " keeps the purity rule");
            }
            Blueprint top = chain.get(chain.size() - 1);
            Plots.Reserve reserve = Plots.reserve(all, start, MAX_FOOTPRINT, MAX_HEIGHT);
            assertEquals(new Plots.Reserve(top.width(), top.depth()), reserve, start.id() + " reserves its level III");
            assertTrue(reserve.width() <= MAX_FOOTPRINT && reserve.depth() <= MAX_FOOTPRINT);
            Map<String, Set<List<Integer>>> two = colonyBlocks(loaded.get(chain.get(1).id()).json(), reserve,
                    chain.get(1).width(), chain.get(1).depth());
            Map<String, Set<List<Integer>>> three = colonyBlocks(loaded.get(top.id()).json(), reserve, top.width(),
                    top.depth());
            assertFalse(two.isEmpty(), chain.get(1).id() + " houses or employs through NeroColonies blocks");
            for (Map.Entry<String, Set<List<Integer>>> entry : two.entrySet()) {
                assertTrue(three.getOrDefault(entry.getKey(), Set.of()).containsAll(entry.getValue()),
                        top.id() + " moves " + entry.getKey());
            }
            chains++;
        }
        assertEquals(12, chains);
    }

    /** Every {@code nerocolonies:} block as plot cells {@code [x, y, z]}, the level centred and south-aligned. */
    private static Map<String, Set<List<Integer>>> colonyBlocks(JsonObject json, Plots.Reserve reserve, int width,
            int depth) {
        Map<String, String> palette = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject("palette").entrySet()) {
            palette.put(entry.getKey(), entry.getValue().getAsString());
        }
        int x0 = (reserve.width() - width) / 2;
        int z0 = reserve.depth() - depth;
        Map<String, Set<List<Integer>>> out = new LinkedHashMap<>();
        JsonArray layers = json.getAsJsonArray("layers");
        for (int y = 0; y < layers.size(); y++) {
            JsonArray rows = layers.get(y).getAsJsonArray();
            for (int z = 0; z < rows.size(); z++) {
                String row = rows.get(z).getAsString();
                for (int x = 0; x < row.length(); x++) {
                    String state = palette.get(String.valueOf(row.charAt(x)));
                    if (state != null && state.startsWith("nerocolonies:")) {
                        String block = state.contains("[") ? state.substring(0, state.indexOf('[')) : state;
                        out.computeIfAbsent(block, k -> new HashSet<>()).add(List.of(x + x0, y, z + z0));
                    }
                }
            }
        }
        return out;
    }
}
