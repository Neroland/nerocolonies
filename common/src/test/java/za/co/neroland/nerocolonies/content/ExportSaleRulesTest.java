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

/** Export sales (0.24.0): the file rules, the loader, how much a sale takes and when one is due. */
class ExportSaleRulesTest {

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

    private static ExportSaleDefinition fixture() throws IOException {
        try (Reader reader = Files.newBufferedReader(fixtures().resolve("export_sales/relay_post.json"),
                StandardCharsets.UTF_8)) {
            return ExportSaleDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow()
                    .withId(parse("examplemod:relay_post"));
        }
    }

    private static ExportSaleDefinition.Post post(String building, int items) {
        return new ExportSaleDefinition.Post(parse(building), items);
    }

    private static ExportSaleDefinition file(String id, ExportSaleDefinition.Post... posts) {
        return new ExportSaleDefinition(parse(id), List.of(posts));
    }

    private static String violation(ExportSaleDefinition file, Map<Identifier, Blueprint> blueprints) {
        return ExportSaleRules.violation(file, blueprints, blueprints.keySet(), Set.of());
    }

    // --- the fixture and the loader --------------------------------------------------------------

    @Test
    @DisplayName("the example export sales file parses and keeps every rule")
    void fixtureParses() throws IOException {
        ExportSaleDefinition file = fixture();
        assertEquals(2, file.buildings().size());
        assertEquals(32, file.post(parse("examplemod:relay_post")).orElseThrow().itemsPerSale());
        assertEquals(64, file.post(parse("examplemod:relay_post_2")).orElseThrow().itemsPerSale());
        assertFalse(file.post(parse("examplemod:signal_spire")).isPresent());
        assertNull(violation(file, blueprints()));
    }

    @Test
    @DisplayName("the loader keeps a good file and indexes it by building")
    void loaderKeepsAndIndexes() throws IOException {
        Map<Identifier, Blueprint> blueprints = blueprints();
        Map<Identifier, ExportSaleDefinition> parsed = new LinkedHashMap<>();
        parsed.put(parse("examplemod:relay_post"), fixture());
        List<ValidationIssue> issues = new ArrayList<>();
        Map<Identifier, ExportSaleDefinition> loaded = ColonyDefinitions.validateExportSales(parsed, blueprints,
                blueprints.keySet(), issues, LOADED);
        assertTrue(issues.isEmpty(), issues.toString());
        assertEquals(1, loaded.size());
        Map<Identifier, ExportSaleDefinition.Post> index = ColonyDefinitions.indexExportSales(loaded);
        ExportSaleDefinition.Post second = index.get(parse("examplemod:relay_post_2"));
        assertNotNull(second);
        assertEquals(64, second.itemsPerSale());
        assertNull(index.get(parse("examplemod:signal_spire")));
    }

    @Test
    @DisplayName("a file in minecraft or nerocolonies is dropped; one in an absent mod loads nothing quietly")
    void namespaces() throws IOException {
        Map<Identifier, Blueprint> blueprints = blueprints();
        Map<Identifier, ExportSaleDefinition> parsed = new LinkedHashMap<>();
        parsed.put(parse("minecraft:market"), file("minecraft:market", post("minecraft:market", 8)));
        parsed.put(parse("nerocolonies:market"), file("nerocolonies:market", post("nerocolonies:market", 8)));
        parsed.put(parse("absentmod:market"), file("absentmod:market", post("absentmod:market", 8)));
        List<ValidationIssue> issues = new ArrayList<>();
        assertTrue(ColonyDefinitions.validateExportSales(parsed, blueprints, blueprints.keySet(), issues, LOADED)
                .isEmpty());
        assertEquals(2, issues.size(), "the absent mod's file is not an issue");
        for (ValidationIssue issue : issues) {
            assertEquals(ValidationIssue.Severity.DROPPED, issue.severity());
        }
        assertFalse(ExportSaleRules.namespaceLoads("absentmod", LOADED));
        assertTrue(ExportSaleRules.namespaceLoads("examplemod", LOADED));
    }

    @Test
    @DisplayName("a second file naming the same building is dropped; the first one stays")
    void claimedOnce() throws IOException {
        Map<Identifier, Blueprint> blueprints = blueprints();
        Map<Identifier, ExportSaleDefinition> parsed = new LinkedHashMap<>();
        parsed.put(parse("examplemod:a_first"), file("examplemod:a_first", post("examplemod:relay_post", 8)));
        parsed.put(parse("examplemod:b_second"), file("examplemod:b_second", post("examplemod:relay_post", 8)));
        List<ValidationIssue> issues = new ArrayList<>();
        Map<Identifier, ExportSaleDefinition> loaded = ColonyDefinitions.validateExportSales(parsed, blueprints,
                blueprints.keySet(), issues, LOADED);
        assertEquals(Set.of(parse("examplemod:a_first")), loaded.keySet());
        assertEquals(1, issues.size());
        assertTrue(issues.get(0).detail().contains("earlier export sales file"), issues.get(0).detail());
    }

    // --- the file rules --------------------------------------------------------------------------

    @Test
    @DisplayName("every file rule names its reason")
    void fileRules() throws IOException {
        Map<Identifier, Blueprint> bp = blueprints();
        String relay = "examplemod:relay_post";
        assertTrue(violation(file("examplemod:f"), bp).contains("names no building"));
        assertTrue(violation(file("examplemod:f", post("otherns:relay_post", 8)), bp)
                .contains("outside its own namespace"));
        assertTrue(violation(file("examplemod:f", post(relay, 8), post(relay, 16)), bp).contains("twice"));
        assertTrue(violation(file("examplemod:f", post(relay, 0)), bp).contains("items_per_sale"));
        assertTrue(violation(file("examplemod:f", post(relay, ExportSaleRules.MAX_ITEMS_PER_SALE + 1)), bp)
                .contains("items_per_sale"));
        assertNull(violation(file("examplemod:f", post(relay, ExportSaleRules.MAX_ITEMS_PER_SALE)), bp));
        assertTrue(violation(file("examplemod:f", post("examplemod:nothing", 8)), bp)
                .contains("not a loaded blueprint"));
        assertTrue(ExportSaleRules.violation(file("examplemod:f", post(relay, 8)), bp, Set.of(), Set.of())
                .contains("not a mod building"));
        String claimed = ExportSaleRules.violation(file("examplemod:f", post(relay, 8)), bp, bp.keySet(),
                Set.of(parse(relay)));
        assertNotNull(claimed);
        assertTrue(claimed.contains("earlier export sales file"));
    }

    @Test
    @DisplayName("too many buildings is a reason")
    void tooManyBuildings() throws IOException {
        List<ExportSaleDefinition.Post> posts = new ArrayList<>();
        for (int i = 0; i <= ExportSaleRules.MAX_BUILDINGS; i++) {
            posts.add(post("examplemod:market_" + i, 8));
        }
        ExportSaleDefinition many = new ExportSaleDefinition(parse("examplemod:f"), posts);
        assertTrue(violation(many, blueprints()).contains("more than " + ExportSaleRules.MAX_BUILDINGS));
    }

    // --- the sale --------------------------------------------------------------------------------

    @Test
    @DisplayName("a sale takes the best selling building's items_per_sale; selling buildings never stack")
    void itemsPerSale() {
        assertEquals(0, ExportSaleRules.itemsPerSale(List.of()));
        assertEquals(32, ExportSaleRules.itemsPerSale(List.of(32)));
        assertEquals(128, ExportSaleRules.itemsPerSale(List.of(32, 128, 64)));
        assertEquals(64, ExportSaleRules.itemsPerSale(List.of(64, 64)), "two buildings sell no faster than one");
    }

    @Test
    @DisplayName("a sale is due once a period has passed, at once the first time, never without a building")
    void due() {
        long period = 6000L;
        assertFalse(ExportSaleRules.due(0, 10_000L, ExportSaleRules.NEVER, period), "no selling building");
        assertFalse(ExportSaleRules.due(32, 10_000L, ExportSaleRules.NEVER, 0L), "no period");
        assertTrue(ExportSaleRules.due(32, 10_000L, ExportSaleRules.NEVER, period), "never sold this session");
        assertFalse(ExportSaleRules.due(32, 10_000L, 9_000L, period));
        assertFalse(ExportSaleRules.due(32, 14_999L, 9_000L, period));
        assertTrue(ExportSaleRules.due(32, 15_000L, 9_000L, period));
        assertTrue(ExportSaleRules.due(32, 100L, 9_000L, period), "a clock that went backwards counts as due");
    }

    @Test
    @DisplayName("a lot is cut to what the sale may still take, never below zero")
    void limit() {
        assertEquals(10, ExportSaleRules.limit(10, Integer.MAX_VALUE), "a sale by hand has no limit");
        assertEquals(4, ExportSaleRules.limit(10, 4));
        assertEquals(0, ExportSaleRules.limit(10, 0));
        assertEquals(0, ExportSaleRules.limit(10, -3));
        assertEquals(0, ExportSaleRules.limit(-1, 4));
    }
}
