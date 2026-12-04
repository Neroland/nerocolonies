package za.co.neroland.nerocolonies.colony;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Forgetting buildings whose blueprint is gone (0.18.0): what goes, what stays, and tier chains. */
class OrphanRulesTest {

    private static Identifier id(String ns, String path) {
        return Identifier.fromNamespaceAndPath(ns, path);
    }

    private static final Identifier COTTAGE = id("nerocolonies", "neran_cottage");
    private static final Identifier GONE_OWN = id("nerocolonies", "renamed_away");
    private static final Identifier POST = id("examplemod", "relay_post");
    private static final Identifier POST_2 = id("examplemod", "relay_post_2");
    private static final Identifier SPIRE = id("examplemod", "signal_spire");

    /** Only the example mod's tier 1 and the shipped cottage are loaded. */
    private static Predicate<Identifier> orphan(Set<Identifier> loaded) {
        return blueprint -> OrphanRules.orphan(blueprint, loaded::contains);
    }

    @Test
    @DisplayName("a missing id is an orphan, except NeroColonies' own")
    void orphanRule() {
        Set<Identifier> loaded = Set.of(COTTAGE);
        assertTrue(OrphanRules.orphan(SPIRE, loaded::contains));
        assertFalse(OrphanRules.orphan(COTTAGE, loaded::contains));
        assertFalse(OrphanRules.orphan(GONE_OWN, loaded::contains), "a missing nerocolonies: id waits");
    }

    @Test
    @DisplayName("nothing gone, nothing forgotten")
    void noChange() {
        OrphanRules.Verdict verdict = OrphanRules.plan(List.of(COTTAGE, POST), POST_2, 1, List.of(SPIRE),
                List.of(COTTAGE, POST), orphan(Set.of(COTTAGE, POST, POST_2, SPIRE)));
        assertFalse(verdict.changes(2, 1));
        assertEquals(1, verdict.upgrading());
        assertEquals(List.of(0, 1), verdict.keepStructures());
    }

    @Test
    @DisplayName("a removed mod's buildings, plans and tallies go; everything else keeps its order")
    void removedMod() {
        OrphanRules.Verdict verdict = OrphanRules.plan(List.of(POST, COTTAGE, SPIRE, COTTAGE, GONE_OWN), null, -1,
                List.of(SPIRE, COTTAGE), List.of(POST, COTTAGE, SPIRE, GONE_OWN), orphan(Set.of(COTTAGE)));
        assertEquals(List.of(1, 3, 4), verdict.keepStructures());
        assertEquals(List.of(1), verdict.keepQueued());
        assertFalse(verdict.abandonActive());
        assertEquals(List.of(POST, SPIRE), verdict.orphans(), "sorted, each once, never nerocolonies:");
        assertTrue(verdict.changes(5, 2));
    }

    @Test
    @DisplayName("a higher tier gone: the building stays at its level and its upgrade under way is abandoned")
    void higherTierGone() {
        OrphanRules.Verdict verdict = OrphanRules.plan(List.of(COTTAGE, POST), POST_2, 1, List.of(),
                List.of(COTTAGE, POST), orphan(Set.of(COTTAGE, POST)));
        assertEquals(List.of(0, 1), verdict.keepStructures(), "the tier-1 building is kept");
        assertTrue(verdict.abandonActive());
        assertEquals(-1, verdict.upgrading());
        assertEquals(List.of(POST_2), verdict.orphans());
    }

    @Test
    @DisplayName("the current tier gone: the building is forgotten and an upgrade of it abandoned")
    void currentTierGone() {
        OrphanRules.Verdict verdict = OrphanRules.plan(List.of(POST, COTTAGE), POST_2, 0, List.of(),
                List.of(), orphan(Set.of(COTTAGE, POST_2)));
        assertEquals(List.of(1), verdict.keepStructures());
        assertTrue(verdict.abandonActive(), "it was upgrading a building that is gone");
    }

    @Test
    @DisplayName("an upgrade elsewhere survives, its index moved past the forgotten buildings")
    void upgradeRemapped() {
        Identifier cottage2 = id("nerocolonies", "neran_cottage_2");
        OrphanRules.Verdict verdict = OrphanRules.plan(List.of(SPIRE, POST, COTTAGE), cottage2, 2, List.of(),
                List.of(), orphan(Set.of(COTTAGE, cottage2)));
        assertEquals(List.of(2), verdict.keepStructures());
        assertFalse(verdict.abandonActive());
        assertEquals(0, verdict.upgrading());
    }

    @Test
    @DisplayName("applied to a plan: records and tallies go, applying again changes nothing")
    void appliedToPlan() {
        ColonyConstruction.Plan plan = new ColonyConstruction.Plan();
        plan.recordStructure(new ColonyConstruction.Structure(POST, BlockPos.ZERO, net.minecraft.world.level.block.Rotation.NONE, 1));
        plan.recordStructure(new ColonyConstruction.Structure(COTTAGE, new BlockPos(10, 0, 0),
                net.minecraft.world.level.block.Rotation.NONE, 1));
        plan.enqueue(new ColonyConstruction.Planned(SPIRE, new BlockPos(20, 0, 0),
                net.minecraft.world.level.block.Rotation.NONE));
        Predicate<Identifier> gone = orphan(Set.of(COTTAGE));

        OrphanRules.Verdict verdict = plan.forgetOrphans(gone);
        assertTrue(verdict != null);
        assertEquals(1, plan.structures().size());
        assertEquals(COTTAGE, plan.structures().get(0).blueprint());
        assertEquals(0, plan.builtCount(POST));
        assertEquals(1, plan.totalBuilt());
        assertTrue(plan.queue().isEmpty());
        assertEquals(null, plan.forgetOrphans(gone), "idempotent");
    }
}
