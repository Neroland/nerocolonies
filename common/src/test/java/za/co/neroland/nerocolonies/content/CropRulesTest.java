package za.co.neroland.nerocolonies.content;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Colony crops (0.23.0): the file rules, the loader, the resource cells, replanting and the needs rule. */
class CropRulesTest {

    private static final Predicate<String> LOADED = Set.of("examplemod", "nerolandcore")::contains;

    /** The example items and crop blocks "exist" in the test launch. */
    private static final Predicate<Identifier> ITEMS = Set.of(parse("examplemod:star_seed"),
            parse("examplemod:dust_seed"))::contains;
    private static final Predicate<Identifier> CROPS = Set.of(parse("examplemod:star_crop"),
            parse("examplemod:dust_crop"))::contains;

    private static Identifier parse(String text) {
        int colon = text.indexOf(':');
        return Identifier.fromNamespaceAndPath(text.substring(0, colon), text.substring(colon + 1));
    }

    private static Path fixtures() {
        return ModBuildingFixturesTest.repoRoot().resolve("common/src/test/resources/data/examplemod/nerocolonies");
    }

    private static Map<Identifier, Blueprint> blueprints() throws IOException {
        return ModBuildingFixturesTest.parseAll("examplemod", fixtures().resolve("blueprints"));
    }

    private static CropDefinition fixture() throws IOException {
        try (Reader reader = Files.newBufferedReader(fixtures().resolve("crops/relay_post.json"),
                StandardCharsets.UTF_8)) {
            return CropDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow()
                    .withId(parse("examplemod:relay_post"));
        }
    }

    private static CropDefinition.Crop crop(String seed, String block, int minFieldLevel, int keep) {
        return new CropDefinition.Crop(parse(seed), parse(block), minFieldLevel, keep);
    }

    private static CropDefinition file(String id, List<String> buildings, CropDefinition.Crop... crops) {
        List<Identifier> ids = new ArrayList<>();
        for (String building : buildings) {
            ids.add(parse(building));
        }
        return new CropDefinition(parse(id), ids, List.of(crops));
    }

    private static String violation(CropDefinition file, Map<Identifier, Blueprint> blueprints,
            Set<Identifier> claimed) {
        return CropRules.violation(file, blueprints, blueprints.keySet(), ITEMS, CROPS, claimed);
    }

    private static CropDefinition.Crop star() {
        return crop("examplemod:star_seed", "examplemod:star_crop", 3, 16);
    }

    // --- the fixture and the loader --------------------------------------------------------------

    @Test
    @DisplayName("the example crops file parses, keeps every rule and fills its defaults")
    void fixtureParses() throws IOException {
        CropDefinition file = fixture();
        assertEquals(List.of(parse("examplemod:relay_post"), parse("examplemod:relay_post_2")), file.buildings());
        assertEquals(2, file.crops().size());
        CropDefinition.Crop star = file.crops().get(0);
        assertEquals(CropRules.DEFAULT_MIN_FIELD_LEVEL, star.minFieldLevel(), "min_field_level defaults to 3");
        assertEquals(16, star.keep());
        assertEquals(1, file.crops().get(1).minFieldLevel());
        assertTrue(file.byCrop(parse("examplemod:dust_crop")).isPresent());
        assertFalse(file.byCrop(parse("examplemod:missing_crop")).isPresent());
        assertNull(violation(file, blueprints(), Set.of()));
    }

    @Test
    @DisplayName("the loader keeps a good file and indexes it by building")
    void loaderKeepsAndIndexes() throws IOException {
        Map<Identifier, Blueprint> blueprints = blueprints();
        Map<Identifier, CropDefinition> parsed = new LinkedHashMap<>();
        parsed.put(parse("examplemod:relay_post"), fixture());
        List<ValidationIssue> issues = new ArrayList<>();
        Map<Identifier, CropDefinition> loaded = ColonyDefinitions.validateCrops(parsed, blueprints,
                blueprints.keySet(), issues, LOADED, ITEMS, CROPS);
        assertTrue(issues.isEmpty(), issues.toString());
        assertEquals(1, loaded.size());
        Map<Identifier, CropDefinition> index = ColonyDefinitions.indexCrops(loaded);
        assertNotNull(index.get(parse("examplemod:relay_post")));
        assertNotNull(index.get(parse("examplemod:relay_post_2")));
        assertNull(index.get(parse("examplemod:signal_spire")));
    }

    @Test
    @DisplayName("a crops file in minecraft or nerocolonies is dropped; one in an absent mod loads nothing quietly")
    void namespaces() throws IOException {
        Map<Identifier, Blueprint> blueprints = blueprints();
        Map<Identifier, CropDefinition> parsed = new LinkedHashMap<>();
        parsed.put(parse("minecraft:wheat"), file("minecraft:wheat", List.of("minecraft:farm"), star()));
        parsed.put(parse("nerocolonies:farm"), file("nerocolonies:farm", List.of("nerocolonies:farm"), star()));
        parsed.put(parse("absentmod:farm"), file("absentmod:farm", List.of("absentmod:farm"), star()));
        List<ValidationIssue> issues = new ArrayList<>();
        assertTrue(ColonyDefinitions.validateCrops(parsed, blueprints, blueprints.keySet(), issues, LOADED, ITEMS,
                CROPS).isEmpty());
        assertEquals(2, issues.size(), "the absent mod's file is not an issue");
        for (ValidationIssue issue : issues) {
            assertEquals(ValidationIssue.Severity.DROPPED, issue.severity());
        }
        assertFalse(CropRules.namespaceLoads("absentmod", LOADED));
        assertTrue(CropRules.namespaceLoads("examplemod", LOADED));
    }

    @Test
    @DisplayName("a second file naming the same building is dropped; the first one stays")
    void claimedOnce() throws IOException {
        Map<Identifier, Blueprint> blueprints = blueprints();
        Map<Identifier, CropDefinition> parsed = new LinkedHashMap<>();
        parsed.put(parse("examplemod:a_first"), file("examplemod:a_first", List.of("examplemod:relay_post"), star()));
        parsed.put(parse("examplemod:b_second"),
                file("examplemod:b_second", List.of("examplemod:relay_post"), star()));
        List<ValidationIssue> issues = new ArrayList<>();
        Map<Identifier, CropDefinition> loaded = ColonyDefinitions.validateCrops(parsed, blueprints,
                blueprints.keySet(), issues, LOADED, ITEMS, CROPS);
        assertEquals(Set.of(parse("examplemod:a_first")), loaded.keySet());
        assertEquals(1, issues.size());
        assertTrue(issues.get(0).detail().contains("earlier crops file"), issues.get(0).detail());
    }

    // --- the file rules --------------------------------------------------------------------------

    @Test
    @DisplayName("every file rule names its reason")
    void fileRules() throws IOException {
        Map<Identifier, Blueprint> bp = blueprints();
        String post = "examplemod:relay_post";
        assertTrue(violation(file("examplemod:f", List.of(), star()), bp, Set.of()).contains("names no building"));
        assertTrue(violation(file("examplemod:f", List.of("otherns:relay_post"), star()), bp, Set.of())
                .contains("outside its own namespace"));
        assertTrue(violation(file("examplemod:f", List.of(post, post), star()), bp, Set.of()).contains("twice"));
        assertTrue(violation(file("examplemod:f", List.of("examplemod:nothing"), star()), bp, Set.of())
                .contains("not a loaded blueprint"));
        assertTrue(CropRules.violation(file("examplemod:f", List.of(post), star()), bp, Set.of(), ITEMS, CROPS,
                Set.of()).contains("not a mod building"));
        assertTrue(violation(file("examplemod:f", List.of(post)), bp, Set.of()).contains("lists no crop"));
        assertTrue(violation(file("examplemod:f", List.of(post), star(), star()), bp, Set.of())
                .contains("lists seed"));
        assertTrue(violation(file("examplemod:f", List.of(post), star(),
                crop("examplemod:dust_seed", "examplemod:star_crop", 3, 4)), bp, Set.of()).contains("lists crop"));
        assertTrue(violation(file("examplemod:f", List.of(post),
                crop("examplemod:no_seed", "examplemod:star_crop", 3, 4)), bp, Set.of())
                .contains("is not an item"));
        assertTrue(violation(file("examplemod:f", List.of(post),
                crop("examplemod:star_seed", "examplemod:entity_crop", 3, 4)), bp, Set.of())
                .contains("not a plain crop block"));
    }

    @Test
    @DisplayName("too many crops is a reason")
    void tooManyCrops() throws IOException {
        List<CropDefinition.Crop> crops = new ArrayList<>();
        for (int i = 0; i <= CropRules.MAX_CROPS; i++) {
            crops.add(crop("examplemod:seed_" + i, "examplemod:crop_" + i, 3, 1));
        }
        CropDefinition many = new CropDefinition(parse("examplemod:f"), List.of(parse("examplemod:relay_post")),
                crops);
        assertTrue(violation(many, blueprints(), Set.of()).contains("more than " + CropRules.MAX_CROPS));
    }

    @Test
    @DisplayName("one crop entry: own namespace, field level 1 to 3, keep 1 to 256")
    void cropRules() {
        assertNull(CropRules.cropViolation("examplemod", star()));
        assertNotNull(CropRules.cropViolation("examplemod", crop("minecraft:wheat_seeds", "examplemod:star_crop", 3, 1)));
        assertNotNull(CropRules.cropViolation("examplemod", crop("examplemod:star_seed", "minecraft:wheat", 3, 1)));
        assertNotNull(CropRules.cropViolation("examplemod", crop("examplemod:star_seed", "examplemod:star_crop", 0, 1)));
        assertNotNull(CropRules.cropViolation("examplemod", crop("examplemod:star_seed", "examplemod:star_crop", 4, 1)));
        assertNotNull(CropRules.cropViolation("examplemod", crop("examplemod:star_seed", "examplemod:star_crop", 3, 0)));
        assertNotNull(CropRules.cropViolation("examplemod",
                crop("examplemod:star_seed", "examplemod:star_crop", 3, CropRules.MAX_KEEP + 1)));
        assertNull(CropRules.cropViolation("examplemod",
                crop("examplemod:star_seed", "examplemod:star_crop", 1, CropRules.MAX_KEEP)));
    }

    // --- the field -------------------------------------------------------------------------------

    @Test
    @DisplayName("resource cells are the field's outer ring: 32, 40 and 48 cells for field levels 1, 2 and 3")
    void resourceCells() {
        int[] halves = {4, 5, 6}; // field sides 9, 11 and 13
        int[] expected = {32, 40, 48};
        for (int i = 0; i < halves.length; i++) {
            int half = halves[i];
            int counted = 0;
            for (int dz = -half; dz <= half; dz++) {
                for (int dx = -half; dx <= half; dx++) {
                    if (CropRules.resourceCell(dx, dz, half)) {
                        counted++;
                    }
                }
            }
            assertEquals(expected[i], counted, "half " + half);
            assertEquals(expected[i], CropRules.resourceCells(half));
        }
        assertFalse(CropRules.resourceCell(0, 0, 6), "the water is never a resource cell");
        assertFalse(CropRules.resourceCell(5, 5, 6), "inner cells grow food");
        assertTrue(CropRules.resourceCell(6, -2, 6));
        assertTrue(CropRules.resourceCell(-6, -6, 6));
        assertFalse(CropRules.resourceCell(7, 0, 6), "outside the field");
        assertFalse(CropRules.resourceCell(0, 0, 0));
        assertEquals(0, CropRules.resourceCells(0));
    }

    @Test
    @DisplayName("a crop grows only in fields of its min_field_level and up")
    void eligibility() {
        CropDefinition.Crop big = star();
        CropDefinition.Crop small = crop("examplemod:dust_seed", "examplemod:dust_crop", 1, 8);
        assertFalse(CropRules.eligible(big, 2));
        assertTrue(CropRules.eligible(big, 3));
        assertTrue(CropRules.eligible(small, 1));
        assertEquals(List.of(small), CropRules.eligible(List.of(big, small), 2));
        assertEquals(List.of(big, small), CropRules.eligible(List.of(big, small), 3));
        assertEquals(List.of(), CropRules.eligible(List.of(big, small), 0));
    }

    @Test
    @DisplayName("a bare cell takes a resource crop only on the ring with a seed in storage")
    void sowing() {
        assertTrue(CropRules.sowResource(true, true));
        assertFalse(CropRules.sowResource(true, false), "no seed: the ring grows food");
        assertFalse(CropRules.sowResource(false, true), "inner cells always grow food");
    }

    @Test
    @DisplayName("replanting after a harvest")
    void replant() {
        // A resource crop is replanted only on a ring cell of a field it may still grow in.
        assertEquals(CropRules.Replant.SAME, CropRules.replant(true, true, true, false));
        assertEquals(CropRules.Replant.NONE, CropRules.replant(true, true, false, true));
        assertEquals(CropRules.Replant.NONE, CropRules.replant(true, false, true, true));
        // A food crop gives way on the ring when a resource seed is stored; otherwise it is replanted.
        assertEquals(CropRules.Replant.RESOURCE, CropRules.replant(false, true, false, true));
        assertEquals(CropRules.Replant.SAME, CropRules.replant(false, true, false, false));
        assertEquals(CropRules.Replant.SAME, CropRules.replant(false, false, false, true));
    }

    @Test
    @DisplayName("the needs list asks for seeds only when none is stored and none is growing")
    void needs() {
        assertTrue(CropRules.needsSeeds(true, 0, false));
        assertFalse(CropRules.needsSeeds(true, 1, false));
        assertFalse(CropRules.needsSeeds(true, 0, true));
        assertFalse(CropRules.needsSeeds(false, 0, false), "no field big enough: nothing to ask for");
    }

    @Test
    @DisplayName("the seed choice per cell is stable and in range")
    void pick() {
        assertEquals(0, CropRules.pick(5, 9, 1));
        assertEquals(0, CropRules.pick(5, 9, 0));
        for (int x = -20; x <= 20; x++) {
            for (int z = -20; z <= 20; z++) {
                int choice = CropRules.pick(x, z, 3);
                assertTrue(choice >= 0 && choice < 3);
                assertEquals(choice, CropRules.pick(x, z, 3));
            }
        }
    }
}
