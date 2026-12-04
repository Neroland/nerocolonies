package za.co.neroland.nerocolonies.content;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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

import za.co.neroland.nerolandcore.energy.NeroEnergyStorage;

/** Colony power sharing (1.0.0): the power field, its validation, the split, the cap and conservation. */
class PowerRulesTest {

    private static final Predicate<String> LOADED = Set.of("examplemod", "nerolandcore")::contains;

    private static Identifier id(String ns, String path) {
        return Identifier.fromNamespaceAndPath(ns, path);
    }

    private static Path fixtures() {
        return ModBuildingFixturesTest.repoRoot().resolve("common/src/test/resources/data/examplemod/nerocolonies");
    }

    private static Map<Identifier, Blueprint> blueprints() throws IOException {
        return ModBuildingFixturesTest.parseAll("examplemod", fixtures().resolve("blueprints"));
    }

    private static TendingDefinition tending(String name) throws IOException {
        try (Reader reader = Files.newBufferedReader(fixtures().resolve("tending/" + name + ".json"),
                StandardCharsets.UTF_8)) {
            return TendingDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow()
                    .withId(id("examplemod", name));
        }
    }

    private static TendingDefinition.Machine battery(long share) {
        return new TendingDefinition.Machine(id("examplemod", "battery"), List.of(), List.of(), List.of(),
                Optional.empty(), TendingRules.DEFAULT_BUDGET, Optional.of(new TendingDefinition.Power(share)));
    }

    private static String violation(TendingDefinition.Machine machine) throws IOException {
        TendingDefinition file = new TendingDefinition(id("examplemod", "t"), List.of(id("examplemod", "power_shed")),
                List.of(machine));
        return TendingRules.violation(file, blueprints(), (bp, block) -> bp == null ? 0 : bp.cellsOf(block).size(),
                Set.of());
    }

    /** A plain buffer with a per-call limit each way, like Core's EnergyBuffer. */
    private static final class Buffer implements NeroEnergyStorage {
        long amount;
        final long capacity;
        final long maxIn;
        final long maxOut;

        Buffer(long amount, long capacity, long maxIn, long maxOut) {
            this.amount = amount;
            this.capacity = capacity;
            this.maxIn = maxIn;
            this.maxOut = maxOut;
        }

        @Override
        public long getAmount() {
            return this.amount;
        }

        @Override
        public long getCapacity() {
            return this.capacity;
        }

        @Override
        public long insert(long maxAmount, boolean simulate) {
            long accepted = Math.max(0L, Math.min(maxAmount, Math.min(this.maxIn, this.capacity - this.amount)));
            if (!simulate) {
                this.amount += accepted;
            }
            return accepted;
        }

        @Override
        public long extract(long maxAmount, boolean simulate) {
            long removed = Math.max(0L, Math.min(maxAmount, Math.min(this.maxOut, this.amount)));
            if (!simulate) {
                this.amount -= removed;
            }
            return removed;
        }
    }

    /** A consumer whose simulation promises 1000 but which takes only 100 for real. */
    private static final class Fickle implements NeroEnergyStorage {
        long amount;

        @Override
        public long getAmount() {
            return this.amount;
        }

        @Override
        public long getCapacity() {
            return Long.MAX_VALUE;
        }

        @Override
        public long insert(long maxAmount, boolean simulate) {
            long accepted = Math.min(maxAmount, simulate ? 1_000L : 100L);
            if (!simulate) {
                this.amount += accepted;
            }
            return accepted;
        }

        @Override
        public long extract(long maxAmount, boolean simulate) {
            return 0L;
        }
    }

    // --- the field and its validation ----------------------------------------------------------

    @Test
    @DisplayName("the power fixture parses; a file without the field keeps the shape without power")
    void fixturesParse() throws IOException {
        TendingDefinition shed = tending("power_shed");
        TendingDefinition.Machine cell = shed.machine(id("examplemod", "battery")).orElseThrow();
        assertTrue(cell.powerSource());
        assertFalse(cell.tended(), "a power source only: never tended for items");
        assertEquals(4_000L, cell.share());
        assertNull(TendingRules.violation(shed, blueprints(), (bp, block) -> bp == null ? 0 : bp.cellsOf(block).size(),
                Set.of()));
        assertEquals(2, blueprints().get(id("examplemod", "power_shed")).cellsOf(id("examplemod", "battery")).size());

        TendingDefinition.Machine core = tending("relay_post").machine(id("examplemod", "relay_core")).orElseThrow();
        assertFalse(core.powerSource(), "no power field: not a power source");
        assertEquals(0L, core.share());
        assertTrue(core.tended());
    }

    @Test
    @DisplayName("a share is 1 to MAX_SHARE, and a power-only rule is allowed")
    void shares() throws IOException {
        assertNull(violation(battery(1L)));
        assertNull(violation(battery(TendingRules.MAX_SHARE)));
        assertTrue(violation(battery(0L)).contains("power share"));
        assertTrue(violation(battery(-5L)).contains("power share"));
        assertTrue(violation(battery(TendingRules.MAX_SHARE + 1)).contains("power share"));
        assertFalse(TendingRules.shareValid(0L));
        assertTrue(TendingRules.shareValid(10L));
    }

    @Test
    @DisplayName("a power source must be a block of the file's own namespace or nerolandcore")
    void ownBlocks() throws IOException {
        TendingDefinition.Machine foreign = new TendingDefinition.Machine(id("othermod", "battery"), List.of(),
                List.of(), List.of(), Optional.empty(), TendingRules.DEFAULT_BUDGET,
                Optional.of(new TendingDefinition.Power(100L)));
        assertTrue(violation(foreign).contains("own namespace or nerolandcore"));
        TendingDefinition.Machine unplaced = new TendingDefinition.Machine(id("examplemod", "relay_core"), List.of(),
                List.of(), List.of(), Optional.empty(), TendingRules.DEFAULT_BUDGET,
                Optional.of(new TendingDefinition.Power(100L)));
        assertTrue(violation(unplaced).contains("not placed by building"));
    }

    @Test
    @DisplayName("the loader keeps both fixtures; a power-only file opens no Engineer")
    void loaderAndEngineer() throws IOException {
        Map<Identifier, Blueprint> bps = blueprints();
        Map<Identifier, TendingDefinition> parsed = new LinkedHashMap<>();
        parsed.put(id("examplemod", "power_shed"), tending("power_shed"));
        parsed.put(id("examplemod", "relay_post"), tending("relay_post"));
        List<ValidationIssue> issues = new ArrayList<>();
        Map<Identifier, TendingDefinition> loaded = ColonyDefinitions.validateTending(parsed, bps, issues, LOADED);
        assertEquals(2, loaded.size());
        assertTrue(issues.isEmpty(), issues.toString());
        assertEquals(List.of(id("examplemod", "relay_post"), id("examplemod", "relay_post_2")),
                TendingRules.tendedBuildings(loaded.values()), "only the item-tending file's buildings");
        Map<Identifier, Blueprint> withEngineer = ColonyDefinitions.withEngineer(bps, loaded);
        assertFalse(withEngineer.get(id("examplemod", "power_shed")).unlocks().contains(TendingRules.ENGINEER));
        assertTrue(withEngineer.get(id("examplemod", "relay_post")).unlocks().contains(TendingRules.ENGINEER));
        assertTrue(TendingRules.sharesPower(tending("power_shed")));
        assertFalse(TendingRules.sharesPower(tending("relay_post")));
        assertFalse(TendingRules.tendsItems(tending("power_shed")));
    }

    // --- the gallery label -----------------------------------------------------------------------

    @Test
    @DisplayName("a gallery label names tended machines and power sources, at most two added lines")
    void labels() throws IOException {
        PowerRules.Label shed = PowerRules.label(tending("power_shed"));
        assertTrue(shed.tended().isEmpty());
        assertEquals(List.of(new PowerRules.Share(id("examplemod", "battery"), 4_000L)), shed.power());
        assertEquals(1, shed.lines());
        PowerRules.Label relay = PowerRules.label(tending("relay_post"));
        assertEquals(List.of(id("examplemod", "relay_core")), relay.tended());
        assertTrue(relay.power().isEmpty());
        TendingDefinition.Machine both = new TendingDefinition.Machine(id("examplemod", "battery"), List.of(),
                List.of(), List.of(new ItemTarget(Optional.of(id("examplemod", "used_cell")), Optional.empty(), 1)),
                Optional.empty(), TendingRules.DEFAULT_BUDGET, Optional.of(new TendingDefinition.Power(50L)));
        PowerRules.Label mixed = PowerRules.label(new TendingDefinition(id("examplemod", "m"),
                List.of(id("examplemod", "power_shed")), List.of(both)));
        assertEquals(2, mixed.lines());
        assertEquals(0, PowerRules.Label.NONE.lines());
    }

    // --- arithmetic --------------------------------------------------------------------------------

    @Test
    @DisplayName("the split is even, fills small rooms first, and gives the remainder to the first in order")
    void split() {
        assertArrayEquals(new long[] {4, 3, 3}, PowerRules.split(10, new long[] {5, 5, 5}));
        assertArrayEquals(new long[] {1, 5, 4}, PowerRules.split(10, new long[] {1, 100, 100}));
        assertArrayEquals(new long[] {10, 20}, PowerRules.split(100, new long[] {10, 20}), "never past a room");
        assertArrayEquals(new long[] {0}, PowerRules.split(0, new long[] {5}));
        assertArrayEquals(new long[] {0, 3}, PowerRules.split(3, new long[] {-4, 9}), "a negative room is none");
        assertArrayEquals(new long[0], PowerRules.split(7, new long[0]));
    }

    @Test
    @DisplayName("draws come from the sources in order, each up to what it has")
    void draws() {
        assertArrayEquals(new long[] {3, 3, 1}, PowerRules.draw(7, new long[] {3, 3, 3}));
        assertArrayEquals(new long[] {3, 0}, PowerRules.draw(100, new long[] {3, -2}));
        assertEquals(6L, PowerRules.sum(new long[] {3, -2, 3}));
        assertEquals(0L, PowerRules.left(5, 9));
        assertEquals(4L, PowerRules.left(5, 1));
    }

    // --- one cycle ----------------------------------------------------------------------------------

    @Test
    @DisplayName("a cycle moves energy in rounds, up to each source's share, and creates or loses none")
    void conservation() {
        Buffer source = new Buffer(10_000, 10_000, 1_000, 1_000);
        Buffer big = new Buffer(0, 50_000, 1_000, 1_000);
        Buffer small = new Buffer(0, 1_500, 1_000, 1_000);
        PowerRules.Outcome outcome = PowerRules.share(List.of(source), new long[] {4_000}, List.of(big, small),
                100_000);
        assertEquals(4_000L, outcome.delivered(), "the share, not the whole store");
        assertEquals(0L, outcome.stranded());
        assertArrayEquals(new long[] {4_000}, outcome.perSource());
        assertArrayEquals(new long[] {2_500, 1_500}, outcome.perConsumer(), "even, until the small one is full");
        assertEquals(4, outcome.rounds());
        assertEquals(2, outcome.consumersReached());
        assertEquals(6_000L, source.amount);
        assertEquals(10_000L, source.amount + big.amount + small.amount, "nothing created, nothing lost");
    }

    @Test
    @DisplayName("the colony's cap per cycle holds over every source")
    void cap() {
        Buffer source = new Buffer(10_000, 10_000, 1_000, 1_000);
        Buffer a = new Buffer(0, 50_000, 1_000, 1_000);
        Buffer b = new Buffer(0, 50_000, 1_000, 1_000);
        PowerRules.Outcome outcome = PowerRules.share(List.of(source), new long[] {4_000}, List.of(a, b), 2_500);
        assertEquals(2_500L, outcome.delivered());
        assertEquals(3, outcome.rounds());
        assertArrayEquals(new long[] {1_250, 1_250}, outcome.perConsumer());
        assertEquals(7_500L, source.amount);
        PowerRules.Outcome off = PowerRules.share(List.of(source), new long[] {4_000}, List.of(a, b), 0);
        assertEquals(0L, off.delivered(), "a cap of 0 stops sharing");
        assertEquals(7_500L, source.amount);
    }

    @Test
    @DisplayName("sources are drawn in order: the first is emptied before the next gives more")
    void sourceOrder() {
        Buffer first = new Buffer(500, 10_000, 1_000, 1_000);
        Buffer second = new Buffer(10_000, 10_000, 1_000, 1_000);
        Buffer sink = new Buffer(0, 100_000, 1_500, 1_500);
        PowerRules.Outcome outcome = PowerRules.share(List.of(first, second), new long[] {4_000, 4_000},
                List.of(sink), 100_000);
        assertArrayEquals(new long[] {500, 4_000}, outcome.perSource());
        assertEquals(4_500L, outcome.delivered());
        assertEquals(4, outcome.rounds());
        assertEquals(0L, first.amount);
        assertEquals(6_000L, second.amount);
        assertEquals(4_500L, sink.amount);
    }

    @Test
    @DisplayName("what a consumer did not take goes back to its source; what no source takes back is counted")
    void giveBack() {
        Buffer store = new Buffer(9_000, 10_000, 1_000, 1_000);
        Fickle fickle = new Fickle();
        PowerRules.Outcome kept = PowerRules.share(List.of(store), new long[] {1_000}, List.of(fickle), 100_000);
        assertEquals(0L, kept.stranded(), "a store takes back what it gave");
        assertEquals(kept.delivered(), fickle.amount);
        assertEquals(9_000L, store.amount + fickle.amount, "nothing created, nothing lost");
        assertEquals(kept.perSource()[0], kept.delivered());

        Buffer generator = new Buffer(5_000, 5_000, 0, 1_000);
        Fickle other = new Fickle();
        PowerRules.Outcome lost = PowerRules.share(List.of(generator), new long[] {1_000}, List.of(other), 100_000);
        assertEquals(100L, lost.delivered());
        assertEquals(900L, lost.stranded(), "a source that takes nothing back: the remainder shows");
        assertEquals(lost.delivered() + lost.stranded(), lost.perSource()[0]);
        assertEquals(4_000L, generator.amount);
        assertEquals(1, lost.rounds());
    }

    @Test
    @DisplayName("nothing to share from or to: nothing moves")
    void empty() {
        Buffer source = new Buffer(1_000, 1_000, 1_000, 1_000);
        assertEquals(0L, PowerRules.share(List.of(source), new long[] {500}, List.of(), 1_000).delivered());
        assertEquals(0L, PowerRules.share(List.of(), new long[0], List.of(source), 1_000).delivered());
        Buffer full = new Buffer(1_000, 1_000, 1_000, 1_000);
        PowerRules.Outcome none = PowerRules.share(List.of(source), new long[] {500}, List.of(full), 1_000);
        assertEquals(0L, none.delivered(), "a full consumer takes nothing");
        assertEquals(0, none.consumersReached());
        assertEquals(1_000L, source.amount);
    }

    // --- the guard ---------------------------------------------------------------------------------

    @Test
    @DisplayName("every guard check must pass, and the first that fails is the answer")
    void guard() {
        assertEquals(PowerRules.Access.OK, PowerRules.access(true, true, true, true, true, true));
        assertEquals(PowerRules.Access.NOT_OWNED, PowerRules.access(false, true, true, true, true, true));
        assertEquals(PowerRules.Access.OTHER_DIMENSION, PowerRules.access(true, false, true, true, true, true));
        assertEquals(PowerRules.Access.UNLOADED, PowerRules.access(true, true, false, true, true, true));
        assertEquals(PowerRules.Access.OUTSIDE_CLAIM, PowerRules.access(true, true, true, false, true, true));
        assertEquals(PowerRules.Access.WRONG_BLOCK, PowerRules.access(true, true, true, true, false, true));
        assertEquals(PowerRules.Access.NO_ENERGY, PowerRules.access(true, true, true, true, true, false));
        assertEquals(PowerRules.Access.NOT_OWNED, PowerRules.access(false, false, false, false, false, false),
                "a block no colony building placed is never touched, whatever is there");
    }
}
