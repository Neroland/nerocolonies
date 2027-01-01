package za.co.neroland.nerocolonies.content;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import net.minecraft.resources.Identifier;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.WorkAccounting;

/**
 * The rules of <b>machine tending</b> (since 1.0.0) and its arithmetic. Pure: no registry, no server, no
 * loader, so every rule is unit-tested. {@code colony/MachineTending} is the world side.
 *
 * <h2>Which files load</h2>
 *
 * <p>A tending file loads when its namespace is NeroColonies' own or a loaded mod's (the same test as a wonder);
 * one in an absent mod's namespace or a plain datapack's loads nothing, one in {@code minecraft} is dropped.
 *
 * <h2>The shape of a file</h2>
 *
 * <ul>
 *   <li>one to {@link #MAX_BUILDINGS} buildings, each a loaded blueprint in the file's own namespace, none named
 *       twice and none named by an earlier file;</li>
 *   <li>one to {@link #MAX_MACHINES} machine rules, each for a different block in the file's own namespace or
 *       {@code nerolandcore} (never a colony Storage Crate or Colony Depot), and each block placed by every
 *       building the file names;</li>
 *   <li>every rule has at least one input, fuel or output line or is a power source (since 1.0.0, with a
 *       {@code share} of 1 to {@link #MAX_SHARE} energy a colony cycle); every stocked line keeps 1 to
 *       {@link #MAX_KEEP} in the machine and a reserve from 0 to {@link #MAX_RESERVE}; every face is
 *       {@code up}, {@code down} or {@code side}. A budget outside {@code 1..}{@link #MAX_BUDGET} is clamped,
 *       not fatal.</li>
 * </ul>
 *
 * <h2>Moving items</h2>
 *
 * <p>A stocked line is topped up to its {@code keep} only from what storage holds <em>above</em> its reserve, and
 * never past the machine's room or the machine's budget left this colony cycle ({@link #toInsert}). A line the
 * machine wants but storage cannot spare without going under its reserve goes on the needs list
 * ({@link #shortfall}). Outputs are the listed items, or, with none listed, anything that is not an input or fuel
 * ({@link #isOutput}). Every item moved in or out counts against one budget per machine per colony cycle, shared
 * by the Engineer and the cycle's fallback ({@link #budgetLeft}).
 *
 * <h2>Who moves them</h2>
 *
 * <p>An Engineer that tended a machine within {@link WorkAccounting#WINDOW_CYCLES} colony cycles keeps the colony
 * cycle's hands off it ({@link #fallbackDue}); a machine the fallback served this cycle is left to it until the
 * next ({@link #engineerMay}). So the same machine is never served twice by both in one window.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> nothing player-shaped.
 */
public final class TendingRules {

    /** The Engineer: the one trade that tends machines. */
    public static final Identifier ENGINEER = Identifier.fromNamespaceAndPath("nerocolonies", "engineer");

    public static final int MAX_BUILDINGS = 16;
    public static final int MAX_MACHINES = 16;
    public static final int MAX_KEEP = 256;
    public static final int MAX_RESERVE = 100_000;
    public static final int DEFAULT_BUDGET = 16;
    public static final int MAX_BUDGET = 256;
    /** The largest power share a rule may name, in energy per colony cycle (since 1.0.0). */
    public static final long MAX_SHARE = 10_000_000L;

    public static final String UP = "up";
    public static final String DOWN = "down";
    public static final String SIDE = "side";
    /** Every side of the machine, in turn (since 1.14.0): for machines that sort items by themselves. */
    public static final String ANY = "any";

    public static final String DEFAULT_INPUT_FACE = UP;
    public static final String DEFAULT_FUEL_FACE = SIDE;
    public static final String DEFAULT_OUTPUT_FACE = DOWN;

    /** The colony's own boxes: never a machine. */
    private static final Set<String> BOXES = Set.of("nerocolonies:storage_crate", "nerocolonies:colony_depot");

    private TendingRules() {
    }

    // --- loading -----------------------------------------------------------------------

    /** Whether a tending file in this namespace may load at all (the wonder rule). */
    public static boolean namespaceLoads(@Nullable String namespace, Predicate<String> modLoaded) {
        return WonderRules.namespaceLoads(namespace, modLoaded);
    }

    /** Every face a machine may be used through. */
    public static final java.util.List<String> FACES = java.util.List.of(ANY, UP, SIDE, DOWN);

    /** A face name normalised to {@code up}, {@code down}, {@code side} or {@code any}, or null when it is none. */
    @Nullable
    public static String face(@Nullable String text) {
        if (text == null) {
            return null;
        }
        String face = text.trim().toLowerCase(Locale.ROOT);
        return UP.equals(face) || DOWN.equals(face) || SIDE.equals(face) || ANY.equals(face) ? face : null;
    }

    /** A budget clamped to {@code 1..}{@value #MAX_BUDGET}. */
    public static int clampBudget(int budget) {
        return Math.clamp(budget, 1, MAX_BUDGET);
    }

    /** Whether a block may be a tended machine of a file in {@code namespace}. */
    public static boolean machineBlockAllowed(String namespace, Identifier block) {
        if (BOXES.contains(block.toString())) {
            return false;
        }
        return block.getNamespace().equals(namespace) || ModBuildingRules.CORE.equals(block.getNamespace());
    }

    /**
     * Why this file cannot be used, or {@code null} when it keeps every rule.
     *
     * @param machineCells for a blueprint id and a block id, how many cells of that blueprint place the block
     * @param claimed      the buildings earlier files already named
     */
    @Nullable
    public static String violation(TendingDefinition tending, Map<Identifier, Blueprint> blueprints,
            java.util.function.BiFunction<Blueprint, Identifier, Integer> machineCells, Set<Identifier> claimed) {
        String ns = tending.id().getNamespace();
        if (tending.buildings().isEmpty()) {
            return "names no building";
        }
        if (tending.buildings().size() > MAX_BUILDINGS) {
            return "names more than " + MAX_BUILDINGS + " buildings";
        }
        Set<Identifier> seen = new HashSet<>();
        for (Identifier building : tending.buildings()) {
            if (!building.getNamespace().equals(ns)) {
                return "names building " + building + " outside its own namespace";
            }
            if (!seen.add(building)) {
                return "names building " + building + " twice";
            }
            if (!blueprints.containsKey(building)) {
                return "names building " + building + ", which is not a loaded blueprint";
            }
            if (claimed.contains(building)) {
                return "names building " + building + ", which an earlier tending file already tends";
            }
        }
        if (tending.machines().isEmpty()) {
            return "lists no machine";
        }
        if (tending.machines().size() > MAX_MACHINES) {
            return "lists more than " + MAX_MACHINES + " machines";
        }
        Set<Identifier> blocks = new HashSet<>();
        for (TendingDefinition.Machine machine : tending.machines()) {
            String reason = machineViolation(ns, machine);
            if (reason != null) {
                return reason;
            }
            if (!blocks.add(machine.block())) {
                return "lists machine " + machine.block() + " twice";
            }
            for (Identifier building : tending.buildings()) {
                Integer cells = machineCells.apply(blueprints.get(building), machine.block());
                if (cells == null || cells <= 0) {
                    return "machine " + machine.block() + " is not placed by building " + building;
                }
            }
        }
        return null;
    }

    /** Why one machine rule is unusable, or null. Pure. */
    @Nullable
    public static String machineViolation(String namespace, TendingDefinition.Machine machine) {
        if (!machineBlockAllowed(namespace, machine.block())) {
            return "machine " + machine.block() + " is not a block of its own namespace or nerolandcore";
        }
        if (!machine.tended() && !machine.powerSource()) {
            return "machine " + machine.block() + " lists no input, fuel, output or power";
        }
        if (machine.powerSource() && !shareValid(machine.share())) {
            return "machine " + machine.block() + ": power share must be 1 to " + MAX_SHARE;
        }
        for (TendingDefinition.Stock stock : machine.stocked()) {
            if (stock.keep() < 1 || stock.keep() > MAX_KEEP) {
                return "machine " + machine.block() + ": keep for " + stock.target().label() + " must be 1 to "
                        + MAX_KEEP;
            }
            if (stock.reserve() < 0 || stock.reserve() > MAX_RESERVE) {
                return "machine " + machine.block() + ": reserve for " + stock.target().label() + " must be 0 to "
                        + MAX_RESERVE;
            }
            if (stock.face().isPresent() && face(stock.face().get()) == null) {
                return "machine " + machine.block() + ": unknown face '" + stock.face().get() + "'";
            }
        }
        if (machine.outputFace().isPresent() && face(machine.outputFace().get()) == null) {
            return "machine " + machine.block() + ": unknown output face '" + machine.outputFace().get() + "'";
        }
        return null;
    }

    /** Whether a power share is in range: 1 to {@value #MAX_SHARE} energy per colony cycle (since 1.0.0). */
    public static boolean shareValid(long share) {
        return share >= 1L && share <= MAX_SHARE;
    }

    /** Whether the budget is outside its range (reported, then clamped). */
    public static boolean budgetClamped(TendingDefinition.Machine machine) {
        return machine.budget() != clampBudget(machine.budget());
    }

    // --- arithmetic --------------------------------------------------------------------

    /**
     * How many of a stocked line to put in the machine now.
     *
     * @param inMachine  how many the machine holds (through that face)
     * @param keep       how many it should hold
     * @param stored     how many colony storage holds
     * @param reserve    how many storage keeps back
     * @param budgetLeft the machine's budget left this cycle
     * @param room       how many more the machine would take right now
     */
    public static int toInsert(int inMachine, int keep, int stored, int reserve, int budgetLeft, int room) {
        int want = keep - inMachine;
        int spare = stored - reserve;
        return Math.max(0, Math.min(Math.min(want, spare), Math.min(budgetLeft, room)));
    }

    /**
     * How short colony storage is of a stocked line, for the needs list: the machine wants more than storage
     * can spare above its reserve. Zero when the machine is full enough or storage can top it up whole.
     *
     * @return items storage would need on top of what it holds
     */
    public static int shortfall(int inMachine, int keep, int stored, int reserve) {
        int want = Math.max(0, keep - inMachine);
        if (want == 0) {
            return 0;
        }
        return Math.max(0, reserve + want - Math.max(0, stored));
    }

    /** Whether a stack is an output: one of the listed outputs, or (none listed) anything not stocked. */
    public static boolean isOutput(boolean outputsListed, boolean matchesListedOutput, boolean matchesStocked) {
        return outputsListed ? matchesListedOutput && !matchesStocked : !matchesStocked;
    }

    /** The colony cycle a game time falls in. */
    public static long cycleOf(long gameTime, int tickInterval) {
        return Math.floorDiv(gameTime, Math.max(1, tickInterval));
    }

    /** The budget left for a machine: its budget less what moved this cycle (nothing moved in another cycle). */
    public static int budgetLeft(int budget, long movedCycle, int moved, long nowCycle) {
        int used = movedCycle == nowCycle ? Math.max(0, moved) : 0;
        return Math.max(0, clampBudget(budget) - used);
    }

    /** Whether the colony cycle should serve a machine: no Engineer tended it within the window. */
    public static boolean fallbackDue(long lastNeran, long now, long window) {
        return !WorkAccounting.recent(lastNeran, now, window);
    }

    /** Whether an Engineer may serve a machine now: the fallback did not serve it this cycle. */
    public static boolean engineerMay(long fallbackCycle, long nowCycle) {
        return fallbackCycle != nowCycle;
    }

    // --- the guard ---------------------------------------------------------------------

    /** What a tending access found at a machine position. */
    public enum Access {
        /** A machine this colony built, in its claim, loaded, the expected block, with an inventory. */
        OK,
        /** Not a machine of a finished building this colony owns. */
        NOT_OWNED,
        /** Another dimension than the colony's. */
        OTHER_DIMENSION,
        /** The chunk is not loaded (tending never loads one). */
        UNLOADED,
        /** Outside the colony's claim. */
        OUTSIDE_CLAIM,
        /** Something else stands there now. */
        WRONG_BLOCK,
        /** The block keeps no inventory tending can use. */
        NO_INVENTORY
    }

    /** The guard, in the order its checks run. Every check must pass for {@link Access#OK}. */
    public static Access access(boolean owned, boolean sameDimension, boolean loaded, boolean inClaim,
            boolean expectedBlock, boolean inventory) {
        if (!owned) {
            return Access.NOT_OWNED;
        }
        if (!sameDimension) {
            return Access.OTHER_DIMENSION;
        }
        if (!loaded) {
            return Access.UNLOADED;
        }
        if (!inClaim) {
            return Access.OUTSIDE_CLAIM;
        }
        if (!expectedBlock) {
            return Access.WRONG_BLOCK;
        }
        return inventory ? Access.OK : Access.NO_INVENTORY;
    }

    /**
     * The buildings a tending file adds the Engineer to, in order, given what the loader accepted. A file whose
     * rules are all power sources (since 1.0.0) tends no items, so it opens no Engineer.
     */
    public static List<Identifier> tendedBuildings(Iterable<TendingDefinition> accepted) {
        List<Identifier> out = new java.util.ArrayList<>();
        for (TendingDefinition tending : accepted) {
            if (tendsItems(tending)) {
                out.addAll(tending.buildings());
            }
        }
        return List.copyOf(out);
    }

    /** Whether any rule of the file tends items (rather than only sharing power). */
    public static boolean tendsItems(TendingDefinition tending) {
        for (TendingDefinition.Machine machine : tending.machines()) {
            if (machine.tended()) {
                return true;
            }
        }
        return false;
    }

    /** Whether any rule of the file is a power source (since 1.0.0). */
    public static boolean sharesPower(TendingDefinition tending) {
        for (TendingDefinition.Machine machine : tending.machines()) {
            if (machine.powerSource()) {
                return true;
            }
        }
        return false;
    }
}
