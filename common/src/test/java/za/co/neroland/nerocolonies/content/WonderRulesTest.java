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

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.colony.ColonyStage;
import za.co.neroland.nerocolonies.colony.ColonyType;

/** Wonders (0.20.0): the phase chain, the stage gate, the effect numbers and the overlay's reach. */
class WonderRulesTest {

    private static final Predicate<String> LOADED = Set.of("examplemod", "nerolandcore")::contains;

    private static Identifier id(String ns, String path) {
        return Identifier.fromNamespaceAndPath(ns, path);
    }

    private static Blueprint phase(String path, int level, int width, String next) {
        String row = "#".repeat(width);
        String body = "{ \"stage\": \"thriving\", \"category\": \"landmark\", \"level\": " + level
                + ", \"palette\": { \"#\": \"nerolandcore:starsteel_block\" }, \"layers\": [ [ \"" + row + "\", \""
                + row + "\" ] ], \"materials\": [ { \"item\": \"nerolandcore:starsteel_block\", \"count\": 4 } ]"
                + (next == null ? "" : ", \"upgrade_to\": \"examplemod:" + next + "\"") + " }";
        return Blueprint.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(body)).getOrThrow()
                .withId(id("examplemod", path));
    }

    private static Map<Identifier, Blueprint> map(Blueprint... blueprints) {
        Map<Identifier, Blueprint> out = new LinkedHashMap<>();
        for (Blueprint blueprint : blueprints) {
            out.put(blueprint.id(), blueprint);
        }
        return out;
    }

    private static Map<Identifier, Blueprint> chain() {
        return map(phase("tower_1", 1, 5, "tower_2"), phase("tower_2", 2, 7, "tower_3"), phase("tower_3", 3, 9, null));
    }

    private static WonderDefinition.Step step(int radius, double relief) {
        return new WonderDefinition.Step(radius, relief, Optional.empty());
    }

    private static WonderDefinition wonder(List<String> phases, ColonyStage stage, List<WonderDefinition.Step> steps) {
        List<Identifier> ids = new ArrayList<>();
        for (String p : phases) {
            ids.add(id("examplemod", p));
        }
        return new WonderDefinition(id("examplemod", "tower"), "", ids, stage, List.of(),
                steps == null ? Optional.empty() : Optional.of(new WonderDefinition.Effect("terraform", steps)));
    }

    private static final List<String> PHASES = List.of("tower_1", "tower_2", "tower_3");

    private static final List<WonderDefinition.Step> STEPS = List.of(step(16, 0.25), step(32, 0.5), step(64, 1.0));

    @Test
    @DisplayName("a chain of levels 1 to 3, each upgrading to the next, is a wonder")
    void validChain() {
        WonderDefinition tower = wonder(PHASES, ColonyStage.THRIVING, STEPS);
        assertNull(WonderRules.violation(tower, chain(), Set.of()));
        assertNull(WonderRules.effectViolation(tower));
        assertFalse(WonderRules.unknownEffect(tower));
        assertEquals(3, tower.phaseCount());
        assertEquals(2, tower.phaseOf(id("examplemod", "tower_2")));
        assertEquals(0, tower.phaseOf(id("examplemod", "elsewhere")));
        assertEquals("wonder.examplemod.tower", tower.nameKey());
    }

    @Test
    @DisplayName("phases out of order, missing, shared, foreign or shrinking are refused")
    void brokenChains() {
        Map<Identifier, Blueprint> chain = chain();
        assertNotNull(WonderRules.violation(wonder(List.of("tower_2", "tower_3"), ColonyStage.THRIVING, null),
                chain, Set.of()), "the first phase must be level 1");
        assertNotNull(WonderRules.violation(wonder(List.of("tower_1", "tower_3"), ColonyStage.THRIVING, null),
                chain, Set.of()), "each phase upgrades to the next");
        assertNotNull(WonderRules.violation(wonder(List.of("tower_1", "tower_2"), ColonyStage.THRIVING, null),
                chain, Set.of()), "the last phase upgrades to nothing");
        assertNotNull(WonderRules.violation(wonder(List.of("tower_1", "tower_2", "tower_3", "tower_4"),
                ColonyStage.THRIVING, null), chain, Set.of()), "a missing phase");
        assertNotNull(WonderRules.violation(wonder(PHASES, ColonyStage.THRIVING, null), chain,
                Set.of(id("examplemod", "tower_2"))), "a phase another wonder took");
        assertNotNull(WonderRules.violation(wonder(List.of(), ColonyStage.THRIVING, null), chain, Set.of()));
        assertNotNull(WonderRules.violation(wonder(PHASES, ColonyStage.FOUNDING, null), chain, Set.of()));
        WonderDefinition foreign = new WonderDefinition(id("othermod", "tower"), "",
                List.of(id("examplemod", "tower_1")), ColonyStage.THRIVING, List.of(), Optional.empty());
        assertNotNull(WonderRules.violation(foreign, chain, Set.of()), "phases stay in the wonder's namespace");
        Map<Identifier, Blueprint> shrinking = map(phase("tower_1", 1, 9, "tower_2"), phase("tower_2", 2, 5, null));
        String reason = WonderRules.violation(wonder(List.of("tower_1", "tower_2"), ColonyStage.THRIVING, null),
                shrinking, Set.of());
        assertNotNull(reason);
        assertTrue(reason.contains("narrower"), reason);
    }

    @Test
    @DisplayName("a terraform effect needs one step per phase, radius 1 to 256 and relief 0 to 1, never falling")
    void effectNumbers() {
        assertNotNull(WonderRules.effectViolation(wonder(PHASES, ColonyStage.THRIVING, STEPS.subList(0, 2))));
        assertNotNull(WonderRules.effectViolation(wonder(PHASES, ColonyStage.THRIVING,
                List.of(step(16, 0.25), step(8, 0.5), step(64, 1.0)))), "radius falls");
        assertNotNull(WonderRules.effectViolation(wonder(PHASES, ColonyStage.THRIVING,
                List.of(step(16, 0.5), step(32, 0.25), step(64, 1.0)))), "relief falls");
        assertNotNull(WonderRules.effectViolation(wonder(PHASES, ColonyStage.THRIVING,
                List.of(step(0, 0.25), step(32, 0.5), step(64, 1.0)))), "radius 0");
        assertNotNull(WonderRules.effectViolation(wonder(PHASES, ColonyStage.THRIVING,
                List.of(step(16, 0.25), step(32, 0.5), step(300, 1.0)))), "radius over 256");
        assertNotNull(WonderRules.effectViolation(wonder(PHASES, ColonyStage.THRIVING,
                List.of(step(16, 0.25), step(32, 0.5), step(64, 1.5)))), "relief over 1");
        assertNotNull(WonderRules.effectViolation(wonder(PHASES, ColonyStage.THRIVING,
                List.of(step(16, 0.25), step(32, 0.5), new WonderDefinition.Step(64, 1.0, Optional.of(4))))));
        assertNull(WonderRules.effectViolation(wonder(PHASES, ColonyStage.THRIVING, null)), "no effect is fine");
        WonderDefinition odd = new WonderDefinition(id("examplemod", "tower"), "", List.of(id("examplemod", "tower_1")),
                ColonyStage.THRIVING, List.of(),
                Optional.of(new WonderDefinition.Effect("rainbow", List.of())));
        assertTrue(WonderRules.unknownEffect(odd));
        assertNull(WonderRules.effectViolation(odd), "an unknown type is ignored, not fatal");
        assertFalse(odd.withoutEffect().effect().isPresent());
        assertTrue(new WonderDefinition.Effect("nerocolonies:Terraform", List.of()).terraform());
    }

    @Test
    @DisplayName("a wonder starts at its stage, once per colony, and only for its colony types")
    void stageGate() {
        WonderDefinition tower = wonder(PHASES, ColonyStage.THRIVING, STEPS);
        assertFalse(WonderRules.mayStart(tower, ColonyStage.GROWING, 0));
        assertTrue(WonderRules.mayStart(tower, ColonyStage.THRIVING, 0));
        assertTrue(WonderRules.mayStart(tower, ColonyStage.METROPOLIS, 0));
        assertFalse(WonderRules.mayStart(tower, ColonyStage.THRIVING, 1), "at most one of each wonder");
        WonderDefinition lunar = tower.withColonyTypes(List.of("lunar_outpost"));
        assertTrue(lunar.availableTo(ColonyType.LUNAR_OUTPOST));
        assertFalse(lunar.availableTo(ColonyType.GENERIC));
        assertTrue(tower.availableTo(ColonyType.GENERIC), "no filter admits every type");
    }

    @Test
    @DisplayName("each completed phase sets the radius, stage and relief; the last relieves all demand")
    void phaseEffects() {
        WonderDefinition tower = wonder(PHASES, ColonyStage.THRIVING, STEPS);
        assertEquals(0, WonderRules.phaseRadius(tower, 0));
        assertEquals(16, WonderRules.phaseRadius(tower, 1));
        assertEquals(64, WonderRules.phaseRadius(tower, 3));
        assertEquals(0, WonderRules.phaseRadius(tower, 4));
        assertEquals(1, WonderRules.overlayStage(tower, 1));
        assertEquals(3, WonderRules.overlayStage(tower, 3));
        assertEquals(0.0D, WonderRules.relief(tower, 0));
        assertEquals(0.5D, WonderRules.relief(tower, 2));
        assertEquals(1000L, WonderRules.relievedDemand(1000L, 0.0D));
        assertEquals(750L, WonderRules.relievedDemand(1000L, 0.25D));
        assertEquals(0L, WonderRules.relievedDemand(1000L, WonderRules.relief(tower, 3)), "final phase: no demand");
        assertEquals(0L, WonderRules.relievedDemand(0L, 0.5D));
        assertEquals(0.0D, WonderRules.relief(tower.withoutEffect(), 3), "no effect, no relief");
    }

    @Test
    @DisplayName("the overlay stays inside the claim unless allowed, and never enters another claim")
    void reach() {
        WonderRules.Claim own = new WonderRules.Claim(0, 0, 48);
        // a wonder at the centre of a 48-radius claim: the claim edge is 48 away
        assertEquals(48, WonderRules.targetRadius(96, 0, 0, own, false, List.of()));
        assertEquals(16, WonderRules.targetRadius(16, 0, 0, own, false, List.of()));
        // off-centre: the nearest edge counts
        assertEquals(38, WonderRules.targetRadius(96, 10, -5, own, false, List.of()));
        // past the claim when the server allows it
        assertEquals(96, WonderRules.targetRadius(96, 0, 0, own, true, List.of()));
        // a neighbour's claim 100 blocks east with radius 40: its edge is 60 away, the disc stops short of it
        WonderRules.Claim east = new WonderRules.Claim(100, 0, 40);
        assertEquals(59, WonderRules.targetRadius(96, 0, 0, own, true, List.of(east)));
        // a diagonal neighbour: gap (10, 10), so r * r < 200
        WonderRules.Claim corner = new WonderRules.Claim(60, 60, 50);
        assertEquals(14, WonderRules.targetRadius(96, 0, 0, own, true, List.of(corner)));
        // inside another claim (a misplaced centre): nothing at all
        assertEquals(0, WonderRules.targetRadius(96, 100, 0, own, true, List.of(east)));
        assertEquals(-1L, WonderRules.clearOf(100, 0, 40, 100, 0));
        assertTrue(WonderRules.ownLimit(0, 0, 48, 60, 0) < 0);
        assertEquals(256, WonderRules.targetRadius(1000, 0, 0, own, true, List.of()), "capped at 256");
    }

    @Test
    @DisplayName("the ring spreads a few blocks a cycle and pulls back at once")
    void rings() {
        assertEquals(2, WonderRules.nextRing(0, 64, 2));
        assertEquals(64, WonderRules.nextRing(63, 64, 2));
        assertEquals(64, WonderRules.nextRing(64, 64, 2));
        assertEquals(10, WonderRules.nextRing(40, 10, 2), "a smaller target is reached at once");
        assertEquals(5, WonderRules.nextRing(5, 64, 0), "a step of 0 holds the ring");
        assertEquals(0, WonderRules.nextRing(5, -3, 2));
    }

    @Test
    @DisplayName("wonders load for NeroColonies or a loaded mod, never vanilla or a plain datapack")
    void namespaces() {
        assertTrue(WonderRules.namespaceLoads("nerocolonies", LOADED));
        assertTrue(WonderRules.namespaceLoads("examplemod", LOADED));
        assertFalse(WonderRules.namespaceLoads("minecraft", ns -> true));
        assertFalse(WonderRules.namespaceLoads("my_server_pack", LOADED));
        assertFalse(WonderRules.namespaceLoads(null, LOADED));
    }

    @Test
    @DisplayName("loading keeps valid wonders, drops broken ones, and gives each phase to the first wonder by id")
    void loading() {
        Map<Identifier, Blueprint> chain = chain();
        Map<Identifier, WonderDefinition> parsed = new LinkedHashMap<>();
        WonderDefinition tower = wonder(PHASES, ColonyStage.THRIVING, STEPS);
        parsed.put(id("examplemod", "z_copy"), tower.withId(id("examplemod", "z_copy")));
        parsed.put(id("examplemod", "tower"), tower);
        parsed.put(id("examplemod", "broken"), wonder(List.of("tower_3"), ColonyStage.THRIVING, null)
                .withId(id("examplemod", "broken")));
        parsed.put(id("absentmod", "thing"), tower.withId(id("absentmod", "thing")));
        parsed.put(id("examplemod", "odd"), new WonderDefinition(id("examplemod", "odd"), "",
                List.of(), ColonyStage.THRIVING, List.of(), Optional.empty()));
        List<ValidationIssue> issues = new ArrayList<>();
        Map<Identifier, WonderDefinition> kept = ColonyDefinitions.validateWonders(parsed, chain, issues, LOADED);
        assertEquals(Set.of(id("examplemod", "tower")), kept.keySet());
        assertEquals(3, issues.size(), issues.toString());
        assertTrue(issues.stream().allMatch(i -> i.severity() == ValidationIssue.Severity.DROPPED));
        assertTrue(issues.stream().noneMatch(i -> i.id().getNamespace().equals("absentmod")),
                "an absent mod's wonder is skipped quietly");
        Map<Identifier, WonderDefinition> index = ColonyDefinitions.indexWonderPhases(kept);
        assertEquals(3, index.size());
        assertEquals(id("examplemod", "tower"), index.get(id("examplemod", "tower_2")).id());
    }

    @Test
    @DisplayName("the example mod's wonder fixture parses and passes against its blueprints")
    void fixture() throws IOException {
        Path root = ModBuildingFixturesTest.repoRoot().resolve("common/src/test/resources/data/examplemod/nerocolonies");
        Map<Identifier, Blueprint> blueprints = ModBuildingFixturesTest.parseAll("examplemod",
                root.resolve("blueprints"));
        WonderDefinition parsed;
        try (Reader reader = Files.newBufferedReader(root.resolve("wonders/beacon_tower.json"), StandardCharsets.UTF_8)) {
            parsed = WonderDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow()
                    .withId(id("examplemod", "beacon_tower"));
        }
        assertEquals(2, parsed.phaseCount());
        assertEquals(ColonyStage.THRIVING, parsed.minStage());
        assertTrue(parsed.terraforms());
        assertNull(WonderRules.violation(parsed, blueprints, Set.of()));
        assertNull(WonderRules.effectViolation(parsed));
        assertEquals(3, WonderRules.overlayStage(parsed, 2));
        assertEquals(0L, WonderRules.relievedDemand(500L, WonderRules.relief(parsed, 2)));
    }
}
