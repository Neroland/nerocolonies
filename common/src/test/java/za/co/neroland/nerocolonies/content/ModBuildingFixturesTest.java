package za.co.neroland.nerocolonies.content;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.colony.ColonyProgress;
import za.co.neroland.nerocolonies.colony.ColonyType;

/**
 * The example mod's buildings under {@code common/src/test/resources} (NeroColonies ships none of its own), the
 * rejects beside them, and the shipped catalogue, which the mod-building rules must leave exactly as it was.
 */
class ModBuildingFixturesTest {

    static Path repoRoot() {
        Path dir = Path.of("").toAbsolutePath();
        while (dir != null && !Files.isDirectory(dir.resolve("common").resolve("src").resolve("main"))) {
            dir = dir.getParent();
        }
        assertNotNull(dir, "repository root not found");
        return dir;
    }

    private static Path fixtures() {
        return repoRoot().resolve("common/src/test/resources/data/examplemod/nerocolonies/blueprints");
    }

    private static Map<Identifier, Blueprint> parseAll(String namespace, Path dir) throws IOException {
        Map<Identifier, Blueprint> out = new TreeMap<>((a, b) -> a.toString().compareTo(b.toString()));
        List<Path> files;
        try (Stream<Path> walk = Files.walk(dir)) {
            files = walk.filter(p -> p.toString().endsWith(".json")).sorted().toList();
        }
        for (Path file : files) {
            String path = dir.relativize(file).toString().replace('\\', '/');
            Identifier id = Identifier.fromNamespaceAndPath(namespace, path.substring(0, path.length() - 5));
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                out.put(id, Blueprint.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow()
                        .withId(id));
            }
        }
        return out;
    }

    @Test
    @DisplayName("the example mod's buildings parse and keep the purity rule")
    void fixturesPass() throws IOException {
        List<ModBuildingValidator.Result> results = ModBuildingValidator.validateDirectory("examplemod", fixtures());
        assertEquals(3, results.size());
        for (ModBuildingValidator.Result result : results) {
            assertTrue(result.ok(), result.id() + ": " + result.problems());
        }
        Map<Identifier, Blueprint> parsed = parseAll("examplemod", fixtures());
        Blueprint post = parsed.get(Identifier.fromNamespaceAndPath("examplemod", "relay_post"));
        assertNotNull(post);
        assertEquals("examplemod:relay_post_2", post.upgradeTo().map(Identifier::toString).orElse(""));
        assertTrue(ColonyProgress.starterWorksFor(parsed.values(), ColonyType.GENERIC).isEmpty(),
                "a mod building is never a Starter Works, so it never holds a colony in Founding");
    }

    @Test
    @DisplayName("every reject is refused, each for its own reason")
    void rejectsFail() throws IOException {
        List<ModBuildingValidator.Result> results = ModBuildingValidator.validateDirectory("examplemod",
                repoRoot().resolve("common/src/test/resources/modbuilding_rejects"));
        Map<String, String> expected = Map.of(
                "common_tag", "c:ingots/iron",
                "foreign_upgrade", "nerocolonies:neran_cottage_2",
                "no_materials", "no materials",
                "starter", "Starter Works",
                "vanilla_block", "minecraft:oak_planks");
        assertEquals(expected.size(), results.size());
        for (ModBuildingValidator.Result result : results) {
            assertFalse(result.ok(), result.id() + " should be refused");
            String want = expected.get(result.id().getPath());
            assertNotNull(want, "unexpected reject " + result.id());
            assertTrue(result.problems().get(0).contains(want), result.id() + ": " + result.problems());
        }
    }

    @Test
    @DisplayName("the shipped blueprints are never mod buildings and pass the load's mod-building step untouched")
    void shippedUnaffected() throws IOException {
        Map<Identifier, Blueprint> shipped = parseAll("nerocolonies",
                repoRoot().resolve("common/src/main/resources/data/nerocolonies/nerocolonies/blueprints"));
        assertTrue(shipped.size() >= 60, "the shipped catalogue: " + shipped.size());
        List<ValidationIssue> issues = new ArrayList<>();
        Set<Identifier> recorded = new HashSet<>();
        for (Blueprint blueprint : shipped.values()) {
            // Even if every namespace were a loaded mod, nerocolonies: is never a mod building.
            assertFalse(ModBuildingRules.isModBuilding(blueprint.id(), ns -> true), blueprint.id().toString());
            assertTrue(ColonyDefinitions.acceptModBuilding(blueprint, ns -> true, issues, recorded));
        }
        assertTrue(issues.isEmpty(), issues.toString());
        assertTrue(recorded.isEmpty());
    }
}
