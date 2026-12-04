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
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.content.Blueprint;

/**
 * The shipped upgrade chains: every chain grows (never shrinks), its plot fits the default footprint limit,
 * the walk reaches its last level, and a working block of the NeroColonies namespace stands on the same plot
 * cell in every level of its chain, so an upgrade never has to move one.
 */
class ShippedPlotsTest {

    /** The default {@code maxBlueprintFootprint} and {@code maxBlueprintHeight}. */
    private static final int MAX_FOOTPRINT = 32;
    private static final int MAX_HEIGHT = 40;

    private static Path blueprintDir() {
        Path dir = Path.of("").toAbsolutePath();
        while (dir != null && !Files.isDirectory(dir.resolve("common").resolve("src").resolve("main"))) {
            dir = dir.getParent();
        }
        assertNotNull(dir, "repository root not found");
        return dir.resolve("common/src/main/resources/data/nerocolonies/nerocolonies/blueprints");
    }

    private record Shipped(Blueprint blueprint, JsonObject json) {
    }

    private static Map<Identifier, Shipped> shipped() throws IOException {
        Path root = blueprintDir();
        List<Path> files;
        try (Stream<Path> walk = Files.walk(root)) {
            files = walk.filter(p -> p.toString().endsWith(".json")).sorted().toList();
        }
        Map<Identifier, Shipped> out = new LinkedHashMap<>();
        for (Path file : files) {
            String rel = root.relativize(file).toString().replace('\\', '/');
            Identifier id = Identifier.fromNamespaceAndPath("nerocolonies", rel.substring(0, rel.length() - 5));
            JsonObject json = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            Blueprint blueprint = Blueprint.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow().withId(id);
            out.put(id, new Shipped(blueprint, json));
        }
        return out;
    }

    private static Map<Identifier, Blueprint> blueprints(Map<Identifier, Shipped> shipped) {
        Map<Identifier, Blueprint> out = new LinkedHashMap<>();
        shipped.forEach((id, s) -> out.put(id, s.blueprint()));
        return out;
    }

    /** The chain starting at {@code start}, following {@code upgrade_to} until it ends or repeats. */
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
    @DisplayName("Every shipped upgrade names a loaded blueprint that is at least as wide and as deep")
    void chainsNeverShrink() throws IOException {
        Map<Identifier, Blueprint> all = blueprints(shipped());
        for (Blueprint blueprint : all.values()) {
            Optional<Identifier> next = blueprint.upgradeTo();
            if (next.isEmpty()) {
                continue;
            }
            Blueprint successor = all.get(next.get());
            if (successor == null && !"nerocolonies".equals(next.get().getNamespace())) {
                continue; // a level another mod ships (0.19.0): PlanetaryChainsTest checks it with the sibling
            }
            assertNotNull(successor, blueprint.id() + " upgrades to a missing " + next.get());
            assertFalse(Plots.shrinks(blueprint, successor), blueprint.id() + " shrinks into " + successor.id());
        }
    }

    @Test
    @DisplayName("Every shipped chain's plot fits the default footprint limit and covers the whole chain")
    void reservesFitTheDefaultLimit() throws IOException {
        Map<Identifier, Blueprint> all = blueprints(shipped());
        int growing = 0;
        for (Blueprint blueprint : all.values()) {
            if (!blueprint.hasGrid() || blueprint.level() > 1) {
                continue;
            }
            Plots.Reserve reserve = Plots.reserve(all, blueprint, MAX_FOOTPRINT, MAX_HEIGHT);
            assertTrue(reserve.width() <= MAX_FOOTPRINT && reserve.depth() <= MAX_FOOTPRINT,
                    blueprint.id() + " reserves " + reserve);
            for (Blueprint level : chain(all, blueprint)) {
                assertTrue(reserve.fits(level.width(), level.depth()),
                        blueprint.id() + ": " + level.id() + " does not fit its plot " + reserve);
            }
            if (Plots.grows(reserve, blueprint)) {
                growing++;
            }
        }
        assertTrue(growing >= 3, "the Farm Plot, Mine Head and Lumber Yard chains grow");
    }

    @Test
    @DisplayName("A NeroColonies working block keeps its plot cell in every level of a growing chain")
    void workingBlocksStayPut() throws IOException {
        Map<Identifier, Shipped> shipped = shipped();
        Map<Identifier, Blueprint> all = blueprints(shipped);
        for (Blueprint start : all.values()) {
            if (!start.hasGrid() || start.level() > 1) {
                continue;
            }
            Plots.Reserve reserve = Plots.reserve(all, start, MAX_FOOTPRINT, MAX_HEIGHT);
            if (!Plots.grows(reserve, start)) {
                continue;
            }
            Map<String, Set<List<Integer>>> first = null;
            for (Blueprint level : chain(all, start)) {
                Map<String, Set<List<Integer>>> cells = modBlocks(shipped.get(level.id()).json(), reserve,
                        level.width(), level.depth());
                if (first == null) {
                    first = cells;
                    continue;
                }
                for (Map.Entry<String, Set<List<Integer>>> entry : first.entrySet()) {
                    Set<List<Integer>> later = cells.getOrDefault(entry.getKey(), Set.of());
                    assertTrue(later.containsAll(entry.getValue()), level.id() + " moves " + entry.getKey());
                }
            }
        }
    }

    /** Every {@code nerocolonies:} block in a blueprint, by block id, as plot cells {@code [x, y, z]}. */
    private static Map<String, Set<List<Integer>>> modBlocks(JsonObject json, Plots.Reserve reserve, int width,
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

    @Test
    @DisplayName("The Farm Plot grows 5, 9, 13 and its Farm Station stays on one plot cell")
    void farmPlotChain() throws IOException {
        Map<Identifier, Blueprint> all = blueprints(shipped());
        Blueprint farm = all.get(Identifier.fromNamespaceAndPath("nerocolonies", "farm_plot"));
        assertNotNull(farm);
        List<Blueprint> chain = chain(all, farm);
        assertEquals(List.of(5, 9, 13), chain.stream().map(Blueprint::width).toList());
        assertEquals(List.of(5, 9, 13), chain.stream().map(Blueprint::depth).toList());
        assertEquals(new Plots.Reserve(13, 13), Plots.reserve(all, farm, MAX_FOOTPRINT, MAX_HEIGHT));
    }
}
