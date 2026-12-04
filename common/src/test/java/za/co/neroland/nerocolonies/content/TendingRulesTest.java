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
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.colony.WorkAccounting;

/** Machine tending (0.21.0): the file rules, the loader, the Engineer unlock, and the arithmetic. */
class TendingRulesTest {

    private static final Predicate<String> LOADED = Set.of("examplemod", "nerolandcore")::contains;

    private static Identifier id(String ns, String path) {
        return Identifier.fromNamespaceAndPath(ns, path);
    }

    /** {@code ns:path} to an id. */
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

    private static TendingDefinition fixture() throws IOException {
        try (Reader reader = Files.newBufferedReader(fixtures().resolve("tending/relay_post.json"),
                StandardCharsets.UTF_8)) {
            return TendingDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow()
                    .withId(id("examplemod", "relay_post"));
        }
    }

    private static TendingDefinition.Stock stock(String item, int keep, int reserve, String face) {
        return new TendingDefinition.Stock(new ItemTarget(Optional.of(parse(item)), Optional.empty(), 1),
                keep, reserve, Optional.ofNullable(face));
    }

    private static TendingDefinition.Machine machine(String block, List<TendingDefinition.Stock> inputs) {
        return new TendingDefinition.Machine(parse(block), inputs, List.of(), List.of(), Optional.empty(),
                TendingRules.DEFAULT_BUDGET);
    }

    private static TendingDefinition file(String path, List<String> buildings, TendingDefinition.Machine... machines) {
        List<Identifier> ids = new ArrayList<>();
        for (String building : buildings) {
            ids.add(parse(building));
        }
        return new TendingDefinition(parse(path), ids, List.of(machines));
    }

    private static String violation(TendingDefinition file, Map<Identifier, Blueprint> blueprints) {
        return TendingRules.violation(file, blueprints, (bp, block) -> bp == null ? 0 : bp.cellsOf(block).size(),
                Set.of());
    }

    // --- the fixture and the loader --------------------------------------------------------------

    @Test
    @DisplayName("the example tending file parses, keeps every rule and fills its defaults")
    void fixtureLoads() throws IOException {
        TendingDefinition relay = fixture();
        assertEquals(2, relay.buildings().size());
        TendingDefinition.Machine core = relay.machine(id("examplemod", "relay_core")).orElseThrow();
        assertEquals(24, core.clampedBudget());
        assertEquals(2, core.stocked().size(), "inputs, then fuel");
        assertEquals(TendingRules.UP, core.faceOf(core.inputs().get(0)), "inputs go in at the top by default");
        assertEquals(TendingRules.SIDE, core.faceOf(core.fuel().get(0)));
        assertEquals(TendingRules.DOWN, core.outputFaceOrDefault(), "outputs come out of the bottom by default");
        assertNull(violation(relay, blueprints()));
    }

    @Test
    @DisplayName("the loader keeps the fixture, and adds the Engineer to exactly the buildings it names")
    void loaderAndEngineer() throws IOException {
        Map<Identifier, Blueprint> blueprints = blueprints();
        List<ValidationIssue> issues = new ArrayList<>();
        Map<Identifier, TendingDefinition> parsed = new LinkedHashMap<>();
        parsed.put(id("examplemod", "relay_post"), fixture());
        Map<Identifier, TendingDefinition> loaded = ColonyDefinitions.validateTending(parsed, blueprints, issues,
                LOADED);
        assertEquals(1, loaded.size());
        assertTrue(issues.isEmpty(), issues.toString());
        Map<Identifier, TendingDefinition> index = ColonyDefinitions.indexTending(loaded);
        assertEquals(Set.of(id("examplemod", "relay_post"), id("examplemod", "relay_post_2")), index.keySet());

        Map<Identifier, Blueprint> withEngineer = ColonyDefinitions.withEngineer(blueprints, loaded);
        assertTrue(withEngineer.get(id("examplemod", "relay_post")).unlocks().contains(TendingRules.ENGINEER));
        assertTrue(withEngineer.get(id("examplemod", "relay_post_2")).unlocks().contains(TendingRules.ENGINEER));
        assertFalse(withEngineer.get(id("examplemod", "signal_spire")).unlocks().contains(TendingRules.ENGINEER),
                "a building no tending file names opens no Engineer");
        assertEquals(1, ColonyDefinitions.withEngineer(withEngineer, loaded).get(id("examplemod", "relay_post"))
                .unlocks().stream().filter(TendingRules.ENGINEER::equals).count(), "added once");
        assertTrue(ColonyDefinitions.withEngineer(blueprints, Map.of()) == blueprints, "nothing tended: unchanged");
    }

    @Test
    @DisplayName("minecraft is dropped with a reason; an absent mod's namespace loads nothing, quietly")
    void namespaces() throws IOException {
        Map<Identifier, Blueprint> blueprints = blueprints();
        Map<Identifier, TendingDefinition> parsed = new LinkedHashMap<>();
        parsed.put(id("minecraft", "furnace_room"), file("minecraft:furnace_room", List.of("minecraft:x")));
        parsed.put(id("absentmod", "shop"), file("absentmod:shop", List.of("absentmod:shop_1")));
        List<ValidationIssue> issues = new ArrayList<>();
        assertTrue(ColonyDefinitions.validateTending(parsed, blueprints, issues, LOADED).isEmpty());
        assertEquals(1, issues.size(), issues.toString());
        assertEquals(ValidationIssue.Severity.DROPPED, issues.get(0).severity());
        assertEquals(id("minecraft", "furnace_room"), issues.get(0).id());
    }

    @Test
    @DisplayName("a building named by two files is tended by the first id only; the second is dropped")
    void claimedOnce() throws IOException {
        Map<Identifier, TendingDefinition> parsed = new LinkedHashMap<>();
        TendingDefinition.Machine core = machine("examplemod:relay_core",
                List.of(stock("examplemod:signal_crystal", 4, 0, null)));
        parsed.put(id("examplemod", "z_second"), file("examplemod:z_second", List.of("examplemod:relay_post"), core));
        parsed.put(id("examplemod", "a_first"), file("examplemod:a_first", List.of("examplemod:relay_post"), core));
        List<ValidationIssue> issues = new ArrayList<>();
        Map<Identifier, TendingDefinition> loaded = ColonyDefinitions.validateTending(parsed, blueprints(), issues,
                LOADED);
        assertEquals(Set.of(id("examplemod", "a_first")), loaded.keySet());
        assertEquals(1, issues.size());
        assertTrue(issues.get(0).detail().contains("earlier tending file"), issues.get(0).detail());
    }

    @Test
    @DisplayName("every broken file is refused, each for its own reason")
    void violations() throws IOException {
        Map<Identifier, Blueprint> bps = blueprints();
        TendingDefinition.Machine core = machine("examplemod:relay_core",
                List.of(stock("examplemod:signal_crystal", 4, 0, null)));
        assertTrue(violation(file("examplemod:t", List.of()), bps).contains("no building"));
        assertTrue(violation(file("examplemod:t", List.of("othermod:relay_post"), core), bps)
                .contains("outside its own namespace"));
        assertTrue(violation(file("examplemod:t", List.of("examplemod:nowhere"), core), bps)
                .contains("not a loaded blueprint"));
        assertTrue(violation(file("examplemod:t", List.of("examplemod:relay_post", "examplemod:relay_post"), core),
                bps).contains("twice"));
        assertTrue(violation(file("examplemod:t", List.of("examplemod:relay_post")), bps).contains("no machine"));
        assertTrue(violation(file("examplemod:t", List.of("examplemod:signal_spire"), core), bps)
                .contains("not placed by building"), "each machine must be in each named building");
        assertTrue(violation(file("examplemod:t", List.of("examplemod:relay_post"), core, core), bps)
                .contains("twice"));
        assertTrue(violation(file("examplemod:t", List.of("examplemod:relay_post"),
                machine("minecraft:furnace", List.of(stock("minecraft:coal", 4, 0, null)))), bps)
                .contains("own namespace or nerolandcore"), "never a vanilla block");
        assertTrue(violation(file("examplemod:t", List.of("examplemod:relay_post"),
                machine("examplemod:relay_core", List.of())), bps).contains("no input, fuel, output or power"));
        assertTrue(violation(file("examplemod:t", List.of("examplemod:relay_post"),
                machine("examplemod:relay_core", List.of(stock("examplemod:signal_crystal", 0, 0, null)))), bps)
                .contains("keep"));
        assertTrue(violation(file("examplemod:t", List.of("examplemod:relay_post"),
                machine("examplemod:relay_core", List.of(stock("examplemod:signal_crystal", 4, -1, null)))), bps)
                .contains("reserve"));
        assertTrue(violation(file("examplemod:t", List.of("examplemod:relay_post"),
                machine("examplemod:relay_core", List.of(stock("examplemod:signal_crystal", 4, 0, "north")))), bps)
                .contains("unknown face"));
    }

    @Test
    @DisplayName("a colony box is never a machine, even in NeroColonies' own namespace")
    void boxesAreNotMachines() {
        assertFalse(TendingRules.machineBlockAllowed("nerocolonies", id("nerocolonies", "storage_crate")));
        assertFalse(TendingRules.machineBlockAllowed("nerocolonies", id("nerocolonies", "colony_depot")));
        assertTrue(TendingRules.machineBlockAllowed("examplemod", id("nerolandcore", "grinder")));
        assertTrue(TendingRules.machineBlockAllowed("examplemod", id("examplemod", "grinder")));
        assertFalse(TendingRules.machineBlockAllowed("examplemod", id("othermod", "grinder")));
    }

    @Test
    @DisplayName("a budget out of range is clamped, not fatal")
    void budgets() {
        assertEquals(1, TendingRules.clampBudget(0));
        assertEquals(TendingRules.MAX_BUDGET, TendingRules.clampBudget(10_000));
        assertEquals(40, TendingRules.clampBudget(40));
        TendingDefinition.Machine big = new TendingDefinition.Machine(id("examplemod", "relay_core"), List.of(),
                List.of(), List.of(new ItemTarget(Optional.of(id("examplemod", "signal_dust")), Optional.empty(), 1)),
                Optional.empty(), 999);
        assertTrue(TendingRules.budgetClamped(big));
        assertEquals(TendingRules.MAX_BUDGET, big.clampedBudget());
    }

    @Test
    @DisplayName("faces are up, down or side, case-insensitive")
    void faces() {
        assertEquals("up", TendingRules.face(" UP "));
        assertEquals("side", TendingRules.face("side"));
        assertNull(TendingRules.face("north"));
        assertNull(TendingRules.face(null));
    }

    // --- the machine cells --------------------------------------------------------------------

    @Test
    @DisplayName("a machine's cells are the blueprint cells that place its block")
    void cells() throws IOException {
        Blueprint post = blueprints().get(id("examplemod", "relay_post"));
        assertNotNull(post);
        assertEquals(List.of(new BlockPos(1, 1, 1)), post.cellsOf(id("examplemod", "relay_core")));
        assertTrue(post.cellsOf(id("examplemod", "nothing")).isEmpty());
        assertEquals(2, blueprints().get(id("examplemod", "relay_post_2")).cellsOf(id("examplemod", "relay_core"))
                .size());
    }

    // --- reserve and budget maths -------------------------------------------------------------

    @Test
    @DisplayName("an input is topped up only from what storage holds above its reserve, within room and budget")
    void insertMaths() {
        assertEquals(8, TendingRules.toInsert(0, 8, 100, 4, 16, 64), "the whole keep");
        assertEquals(3, TendingRules.toInsert(5, 8, 100, 4, 16, 64), "only what is missing");
        assertEquals(2, TendingRules.toInsert(0, 8, 6, 4, 16, 64), "never under the reserve");
        assertEquals(0, TendingRules.toInsert(0, 8, 4, 4, 16, 64), "storage at its reserve: nothing");
        assertEquals(0, TendingRules.toInsert(0, 8, 2, 4, 16, 64), "storage under its reserve: nothing");
        assertEquals(5, TendingRules.toInsert(0, 8, 100, 4, 5, 64), "the budget left");
        assertEquals(1, TendingRules.toInsert(0, 8, 100, 4, 16, 1), "the room in the machine");
        assertEquals(0, TendingRules.toInsert(9, 8, 100, 4, 16, 64), "over-full: never negative");
    }

    @Test
    @DisplayName("the needs list shows a machine's line only when storage cannot spare all it wants")
    void shortfall() {
        assertEquals(0, TendingRules.shortfall(8, 8, 0, 4), "the machine is full");
        assertEquals(0, TendingRules.shortfall(0, 8, 12, 4), "storage can spare all of it");
        assertEquals(1, TendingRules.shortfall(0, 8, 11, 4));
        assertEquals(12, TendingRules.shortfall(0, 8, 0, 4), "reserve plus what the machine wants");
        assertEquals(6, TendingRules.shortfall(6, 8, 0, 4));
    }

    @Test
    @DisplayName("outputs are the listed items, or anything that is not an input or fuel")
    void outputs() {
        assertTrue(TendingRules.isOutput(true, true, false));
        assertFalse(TendingRules.isOutput(true, false, false), "listed outputs only");
        assertFalse(TendingRules.isOutput(true, true, true), "never take an input back out");
        assertTrue(TendingRules.isOutput(false, false, false), "none listed: anything not stocked");
        assertFalse(TendingRules.isOutput(false, false, true));
    }

    @Test
    @DisplayName("one budget per machine per colony cycle, starting afresh each cycle")
    void budgetPerCycle() {
        assertEquals(10, TendingRules.cycleOf(2_000, 200));
        assertEquals(10, TendingRules.cycleOf(2_199, 200));
        assertEquals(11, TendingRules.cycleOf(2_200, 200));
        assertEquals(6, TendingRules.budgetLeft(16, 10, 10, 10), "moved this cycle");
        assertEquals(16, TendingRules.budgetLeft(16, 9, 10, 10), "moved last cycle: a fresh budget");
        assertEquals(0, TendingRules.budgetLeft(16, 10, 40, 10), "never negative");
    }

    // --- Engineer and fallback --------------------------------------------------------------------

    @Test
    @DisplayName("the colony cycle serves a machine only when no Engineer has tended it within the window")
    void fallbackAccounting() {
        long window = WorkAccounting.window(200);
        assertTrue(TendingRules.fallbackDue(WorkAccounting.NEVER, 1_000, window), "never tended: the cycle does it");
        assertFalse(TendingRules.fallbackDue(1_000, 1_000 + window, window), "tended within the window");
        assertTrue(TendingRules.fallbackDue(1_000, 1_001 + window, window), "the window has passed");
        assertTrue(TendingRules.fallbackDue(5_000, 1_000, window), "a clock that went back does not count");
        assertFalse(TendingRules.engineerMay(10, 10), "the cycle served it this cycle: the Engineer waits");
        assertTrue(TendingRules.engineerMay(9, 10));
        assertTrue(TendingRules.engineerMay(Long.MIN_VALUE, 10), "never served by the cycle");
    }

    // --- the guard -------------------------------------------------------------------------------

    @Test
    @DisplayName("every guard check must pass, and the first that fails is the answer")
    void guard() {
        assertEquals(TendingRules.Access.OK, TendingRules.access(true, true, true, true, true, true));
        assertEquals(TendingRules.Access.NOT_OWNED, TendingRules.access(false, true, true, true, true, true));
        assertEquals(TendingRules.Access.OTHER_DIMENSION, TendingRules.access(true, false, true, true, true, true));
        assertEquals(TendingRules.Access.UNLOADED, TendingRules.access(true, true, false, true, true, true));
        assertEquals(TendingRules.Access.OUTSIDE_CLAIM, TendingRules.access(true, true, true, false, true, true));
        assertEquals(TendingRules.Access.WRONG_BLOCK, TendingRules.access(true, true, true, true, false, true));
        assertEquals(TendingRules.Access.NO_INVENTORY, TendingRules.access(true, true, true, true, true, false));
        assertEquals(TendingRules.Access.NOT_OWNED, TendingRules.access(false, false, false, false, false, false),
                "a cell no colony building placed is never touched, whatever is there");
    }
}
