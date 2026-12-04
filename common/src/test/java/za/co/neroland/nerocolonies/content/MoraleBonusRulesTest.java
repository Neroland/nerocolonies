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

/** Building morale (1.0.0): the file rules, the loader, the best-not-summed bonus and the cap. */
class MoraleBonusRulesTest {

    private static final Predicate<String> LOADED = Set.of("examplemod", "nerolandcore")::contains;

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

    private static MoraleBonusDefinition fixture() throws IOException {
        try (Reader reader = Files.newBufferedReader(fixtures().resolve("morale/relay_post.json"),
                StandardCharsets.UTF_8)) {
            return MoraleBonusDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow()
                    .withId(parse("examplemod:relay_post"));
        }
    }

    private static MoraleBonusDefinition.Entry entry(String building, int bonus) {
        return new MoraleBonusDefinition.Entry(parse(building), bonus);
    }

    private static MoraleBonusDefinition file(String id, MoraleBonusDefinition.Entry... entries) {
        return new MoraleBonusDefinition(parse(id), List.of(entries));
    }

    private static String violation(MoraleBonusDefinition file, Map<Identifier, Blueprint> blueprints) {
        return MoraleBonusRules.violation(file, blueprints, blueprints.keySet(), Set.of());
    }

    // --- the fixture and the loader --------------------------------------------------------------

    @Test
    @DisplayName("the example building morale file parses and keeps every rule")
    void fixtureParses() throws IOException {
        MoraleBonusDefinition file = fixture();
        assertEquals(2, file.buildings().size());
        assertEquals(2, file.entry(parse("examplemod:relay_post")).orElseThrow().bonus());
        assertEquals(4, file.entry(parse("examplemod:relay_post_2")).orElseThrow().bonus());
        assertFalse(file.entry(parse("examplemod:signal_spire")).isPresent());
        assertNull(violation(file, blueprints()));
    }

    @Test
    @DisplayName("the loader keeps a good file and indexes it by building")
    void loaderKeepsAndIndexes() throws IOException {
        Map<Identifier, Blueprint> blueprints = blueprints();
        Map<Identifier, MoraleBonusDefinition> parsed = new LinkedHashMap<>();
        parsed.put(parse("examplemod:relay_post"), fixture());
        List<ValidationIssue> issues = new ArrayList<>();
        Map<Identifier, MoraleBonusDefinition> loaded = ColonyDefinitions.validateMoraleBonuses(parsed, blueprints,
                blueprints.keySet(), issues, LOADED);
        assertTrue(issues.isEmpty(), issues.toString());
        assertEquals(1, loaded.size());
        Map<Identifier, MoraleBonusDefinition.Entry> index = ColonyDefinitions.indexMoraleBonuses(loaded);
        MoraleBonusDefinition.Entry second = index.get(parse("examplemod:relay_post_2"));
        assertNotNull(second);
        assertEquals(4, second.bonus());
        assertNull(index.get(parse("examplemod:signal_spire")));
    }

    @Test
    @DisplayName("a file in minecraft or nerocolonies is dropped; one in an absent mod loads nothing quietly")
    void namespaces() throws IOException {
        Map<Identifier, Blueprint> blueprints = blueprints();
        Map<Identifier, MoraleBonusDefinition> parsed = new LinkedHashMap<>();
        parsed.put(parse("minecraft:park"), file("minecraft:park", entry("minecraft:park", 2)));
        parsed.put(parse("nerocolonies:park"), file("nerocolonies:park", entry("nerocolonies:park", 2)));
        parsed.put(parse("absentmod:park"), file("absentmod:park", entry("absentmod:park", 2)));
        List<ValidationIssue> issues = new ArrayList<>();
        assertTrue(ColonyDefinitions.validateMoraleBonuses(parsed, blueprints, blueprints.keySet(), issues, LOADED)
                .isEmpty());
        assertEquals(2, issues.size(), "the absent mod's file is not an issue");
        for (ValidationIssue issue : issues) {
            assertEquals(ValidationIssue.Severity.DROPPED, issue.severity());
        }
        assertFalse(MoraleBonusRules.namespaceLoads("absentmod", LOADED));
        assertTrue(MoraleBonusRules.namespaceLoads("examplemod", LOADED));
    }

    @Test
    @DisplayName("a second file naming the same building is dropped; the first one stays")
    void claimedOnce() throws IOException {
        Map<Identifier, Blueprint> blueprints = blueprints();
        Map<Identifier, MoraleBonusDefinition> parsed = new LinkedHashMap<>();
        parsed.put(parse("examplemod:a_first"), file("examplemod:a_first", entry("examplemod:relay_post", 2)));
        parsed.put(parse("examplemod:b_second"), file("examplemod:b_second", entry("examplemod:relay_post", 3)));
        List<ValidationIssue> issues = new ArrayList<>();
        Map<Identifier, MoraleBonusDefinition> loaded = ColonyDefinitions.validateMoraleBonuses(parsed, blueprints,
                blueprints.keySet(), issues, LOADED);
        assertEquals(Set.of(parse("examplemod:a_first")), loaded.keySet());
        assertEquals(1, issues.size());
        assertTrue(issues.get(0).detail().contains("earlier building morale file"), issues.get(0).detail());
    }

    // --- the file rules --------------------------------------------------------------------------

    @Test
    @DisplayName("every file rule names its reason")
    void fileRules() throws IOException {
        Map<Identifier, Blueprint> bp = blueprints();
        String relay = "examplemod:relay_post";
        assertTrue(violation(file("examplemod:f"), bp).contains("names no building"));
        assertTrue(violation(file("examplemod:f", entry("otherns:relay_post", 2)), bp)
                .contains("outside its own namespace"));
        assertTrue(violation(file("examplemod:f", entry(relay, 2), entry(relay, 3)), bp).contains("twice"));
        assertTrue(violation(file("examplemod:f", entry(relay, 0)), bp).contains("bonus"));
        assertTrue(violation(file("examplemod:f", entry(relay, -1)), bp).contains("bonus"));
        assertTrue(violation(file("examplemod:f", entry(relay, MoraleBonusRules.MAX_BONUS + 1)), bp)
                .contains("bonus"));
        assertNull(violation(file("examplemod:f", entry(relay, 1)), bp));
        assertNull(violation(file("examplemod:f", entry(relay, MoraleBonusRules.MAX_BONUS)), bp));
        assertTrue(violation(file("examplemod:f", entry("examplemod:nothing", 2)), bp)
                .contains("not a loaded blueprint"));
        assertTrue(MoraleBonusRules.violation(file("examplemod:f", entry(relay, 2)), bp, Set.of(), Set.of())
                .contains("not a mod building"));
        String claimed = MoraleBonusRules.violation(file("examplemod:f", entry(relay, 2)), bp, bp.keySet(),
                Set.of(parse(relay)));
        assertNotNull(claimed);
        assertTrue(claimed.contains("earlier building morale file"));
    }

    @Test
    @DisplayName("too many buildings is a reason")
    void tooManyBuildings() throws IOException {
        List<MoraleBonusDefinition.Entry> entries = new ArrayList<>();
        for (int i = 0; i <= MoraleBonusRules.MAX_BUILDINGS; i++) {
            entries.add(entry("examplemod:park_" + i, 2));
        }
        MoraleBonusDefinition many = new MoraleBonusDefinition(parse("examplemod:f"), entries);
        assertTrue(violation(many, blueprints()).contains("more than " + MoraleBonusRules.MAX_BUILDINGS));
    }

    // --- the bonus -------------------------------------------------------------------------------

    @Test
    @DisplayName("the best morale building counts; morale buildings never add up")
    void bestNotSummed() {
        assertEquals(0, MoraleBonusRules.best(List.of()));
        assertEquals(3, MoraleBonusRules.best(List.of(3)));
        assertEquals(5, MoraleBonusRules.best(List.of(2, 5, 3)));
        assertEquals(4, MoraleBonusRules.best(List.of(4, 4, 4)), "three equal buildings cheer no more than one");
        assertEquals(MoraleBonusRules.MAX_BONUS, MoraleBonusRules.best(List.of(MoraleBonusRules.MAX_BONUS + 5)),
                "never above the largest bonus a file may hold");
        assertEquals(0, MoraleBonusRules.best(List.of(-3)), "never negative");
    }

    @Test
    @DisplayName("the server's cap cuts the bonus; a cap of 0 adds nothing")
    void cap() {
        assertEquals(5, MoraleBonusRules.bonus(List.of(2, 5), 10));
        assertEquals(3, MoraleBonusRules.bonus(List.of(2, 5), 3));
        assertEquals(0, MoraleBonusRules.bonus(List.of(2, 5), 0));
        assertEquals(0, MoraleBonusRules.bonus(List.of(2, 5), -1));
        assertEquals(0, MoraleBonusRules.bonus(List.of(), 10));
        assertEquals(4, MoraleBonusRules.capped(4, 10));
        assertEquals(2, MoraleBonusRules.capped(4, 2));
        assertEquals(0, MoraleBonusRules.capped(0, 10));
        assertEquals(MoraleBonusRules.MAX_BONUS, MoraleBonusRules.capped(50, 50));
    }
}
