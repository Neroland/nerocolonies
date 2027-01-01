package za.co.neroland.nerocolonies.colony;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.designs.DesignCosts;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.Blueprint;
import za.co.neroland.nerocolonies.content.ItemTarget;
import za.co.neroland.nerolandcore.plan.PlanBlocks;

/**
 * Self-maintenance (since 1.0.0): the colony notices damage to what it built and its Nerans repair it from
 * colony storage. The decisions are {@link RepairRules}' (pure); the queue is a {@link RepairQueue}.
 *
 * <h2>Buildings</h2>
 *
 * <p>Each colony cycle a budgeted survey ({@code repairSurveyBlocksPerCycle} cells) walks the colony's finished
 * buildings round-robin against their blueprints, in the style each was built in, continuing where it stopped.
 * Only loaded chunks are read (nothing is ever loaded for it); a building under upgrade, or one whose plot is the
 * active construction site, is passed over, and so is every cell inside the active site. A damaged cell (see
 * {@link RepairRules#decide}) goes on the colony's repair queue; a queued cell found sound or changed by somebody
 * else leaves it.
 *
 * <p>Builders (when nothing is under construction, before paths) and Masons (when their workshop has no batch)
 * repair one queued cell per stroke, walking into reach first: the cell is checked again, one item of its
 * material is taken from colony storage (the blueprint's matching material, else the block's own item, see
 * {@link RepairRules#material}), and the block is laid through {@link Construction#layBlock}, the build loop's own
 * placement. A cell whose material is not in store stays queued and shows on the Needs list.
 *
 * <h2>Paths, lights and work-site rings</h2>
 *
 * <p>A small share of the colony's laid path cells is checked each cycle: a dug-up cell that is path ground again
 * goes back on the pending list (laid by {@link PathWork#lay} as before), anything else leaves the laid list. Lights
 * that no longer stand leave the lit list, so the Lamplighter sets them again. Quarry and field rings are checked by
 * their own workers at most once a colony cycle ({@link #ringCheckDue}).
 *
 * <h2>Water and lava</h2>
 *
 * <p>A second budgeted pass, the fluid survey, walks each finished building's band (its footprint and
 * {@value FluidRules#MARGIN} block round it, up to its height) and queues the water and lava the colony may take
 * away ({@link FluidRules}, re-read by {@link Construction#fluidAction}). Builders and Masons clear a queued fluid
 * cell like any repair, with nothing taken from storage. {@link #sweepFluids} queues a whole colony at once for
 * {@code /nerocolonies colony clearfluids}. A wet building (one whose blueprint places fluid) is passed over.
 *
 * <h2>State</h2>
 *
 * <p>All of it is session memory: the queue (at most {@value #MAX_QUEUE} cells per colony), the survey cursor
 * and the ring-check times. Nothing is saved; after a restart the survey finds the damage again. Cleared with the
 * other JVM-lifetime caches ({@code ServerStateReset}) and when a colony is forgotten.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> nothing player-shaped is read or stored.
 */
public final class ColonyRepairs {

    /** Most cells queued for repair per colony. */
    public static final int MAX_QUEUE = 512;

    /** Laid path cells checked per colony cycle. */
    static final int PATH_CHECKS_PER_CYCLE = 32;

    /** Path lights checked per colony cycle. */
    static final int LIGHT_CHECKS_PER_CYCLE = 16;

    /** Most work-site ring check times remembered per colony. */
    private static final int MAX_RING_ENTRIES = 4 * ColonyWorkSites.MAX_SITES;

    /** Queued cells a Neran looks through for the nearest one it can repair now. */
    private static final int NEXT_CELL_SCAN = 64;

    /** Band cells {@code /nerocolonies colony clearfluids} looks at, at most (loaded chunks only). */
    public static final int FLUID_SWEEP_LIMIT = 65536;

    private static final Map<UUID, State> STATES = new java.util.concurrent.ConcurrentHashMap<>();

    private ColonyRepairs() {
    }

    /** One colony's repair memory. Never saved. */
    static final class State {

        final RepairQueue queue = new RepairQueue(MAX_QUEUE);
        /** The material each queued cell takes, by cell. */
        final Map<Long, ItemTarget> materials = new HashMap<>();
        /** Material labels storage held none of at the last check: their cells wait. */
        final java.util.Set<String> empty = new java.util.HashSet<>();
        /** What the queue is short of, from the last colony cycle. */
        List<Shortfall> shortfalls = List.of();
        RepairRules.Cursor cursor = RepairRules.Cursor.START;
        int pathCursor;
        int lightCursor;
        /** When each work site's ring was last checked, by the site's reserve corner. */
        final Map<Long, Long> ringChecked = new HashMap<>();
        /** Queued cells that hold water or lava to take away (no material), not a block to put back. */
        final java.util.Set<Long> fluids = new java.util.HashSet<>();
        /** Where the fluid survey stands: a structure and a cell of its band. */
        RepairRules.Cursor fluidCursor = RepairRules.Cursor.START;

        void drop(long cell) {
            this.queue.remove(cell);
            this.materials.remove(cell);
            this.fluids.remove(cell);
        }
    }

    /**
     * A material the repair queue needs more of than colony storage holds: {@code needed} for every queued
     * cell that takes it, {@code missing} of them not in store.
     */
    public record Shortfall(ItemTarget target, int needed, int missing) {
    }

    /** Counts for {@code /nerocolonies colony repairs}: cells queued, and how many of them wait for materials. */
    public record Counts(int queued, int waiting) {
    }

    /** Forgets a dissolved colony's repair memory. */
    public static void forget(UUID colonyId) {
        STATES.remove(colonyId);
    }

    /** Clears every colony's repair memory. Called when the server stops. */
    public static void clearCaches() {
        STATES.clear();
    }

    private static State state(UUID colonyId) {
        return STATES.computeIfAbsent(colonyId, key -> new State());
    }

    /** Whether this colony maintains itself now: self-repair on, its own dimension, not the gallery sandbox. */
    public static boolean enabled(ServerLevel level, Colony colony) {
        MinecraftServer server = level.getServer();
        return server != null && NeroColoniesConfig.SELF_REPAIR_ENABLED.get()
                && level.dimension().equals(colony.dimension())
                && !ColonyLife.isSandbox(server, colony.colonyId());
    }

    // --- the colony cycle ------------------------------------------------------------

    /** One colony cycle: survey the buildings, recount the materials, check paths and lights. */
    public static void tick(ServerLevel level, Colony colony) {
        if (!enabled(level, colony)) {
            return;
        }
        State st = state(colony.colonyId());
        survey(level, colony, st);
        surveyFluids(level, colony, st);
        recount(level.getServer(), colony, st);
        checkPaths(level, colony, st);
        checkLights(level, colony, st);
    }

    /** The budgeted survey: buildings round-robin, cells in build order. */
    static void survey(ServerLevel level, Colony colony, State st) {
        MinecraftServer server = level.getServer();
        ColonyConstruction.Plan plan = ColonyConstruction.get(server).peek(colony.colonyId());
        if (plan == null) {
            return;
        }
        List<ColonyConstruction.Structure> structures = plan.structures();
        int budget = RepairRules.surveyBudget(NeroColoniesConfig.REPAIR_SURVEY_BLOCKS_PER_CYCLE.get(),
                st.queue.size(), MAX_QUEUE);
        if (structures.isEmpty() || budget <= 0) {
            return;
        }
        boolean building = plan.active() != null;
        RepairRules.Cursor cursor = RepairRules.normalise(st.cursor, structures.size());
        // The look and build order of the building under the cursor, for this cycle only (a reload or a
        // style change is picked up next cycle).
        int lookIndex = -1;
        Blueprint look = null;
        List<BlockPos> order = List.of();
        int steps = 0;
        int hops = 0;
        while (steps < budget && hops <= structures.size() && !st.queue.isFull()) {
            ColonyConstruction.Structure structure = structures.get(cursor.structure());
            if (lookIndex != cursor.structure()) {
                lookIndex = cursor.structure();
                look = skipped(plan, structure) ? null
                        : ColonyStyles.look(server, structure.blueprint(), structure.styleOrNull());
                order = look == null || !look.hasGrid() ? List.of() : look.buildOrder();
            }
            steps++;
            if (look == null || cursor.cell() >= order.size()) {
                cursor = RepairRules.nextStructure(cursor, structures.size());
                hops++;
                continue;
            }
            BlockPos cell = order.get(cursor.cell());
            BlockPos pos = structure.origin().offset(look.rotate(cell, structure.rotation()));
            if (!level.isLoaded(pos)) {
                cursor = RepairRules.nextStructure(cursor, structures.size()); // away: try it on a later lap
                hops++;
                continue;
            }
            if (colony.contains(pos) && !(building && Construction.insideActiveSite(server, colony.colonyId(), pos))) {
                BlockState expected = look.stateAt(cell.getX(), cell.getY(), cell.getZ(), structure.rotation());
                if (expected != null) {
                    examine(level, st, look, structure, pos, expected);
                }
            }
            RepairRules.Cursor next = RepairRules.nextCell(cursor, order.size(), structures.size());
            if (next.structure() != cursor.structure()) {
                hops++;
            }
            cursor = next;
        }
        st.cursor = cursor;
    }

    /** Queues a damaged cell, or takes a cell that is sound (or somebody else's now) off the queue. */
    private static void examine(ServerLevel level, State st, Blueprint look, ColonyConstruction.Structure structure,
            BlockPos pos, BlockState expected) {
        long key = pos.asLong();
        RepairRules.Verdict verdict = RepairRules.decide(true, classify(level, pos, level.getBlockState(pos), expected));
        if (verdict != RepairRules.Verdict.REPAIR) {
            if (!st.fluids.contains(key)) {
                st.drop(key); // a fluid cell (the building's own block, waterlogged) is the fluid survey's
            }
            return;
        }
        if (st.fluids.contains(key)) {
            st.drop(key); // the block itself is gone now: it is put back, not drained
        }
        if (st.queue.contains(key)) {
            return;
        }
        if (secondHalfAlone(level, pos, expected)) {
            return; // put back together with the half that comes first
        }
        ItemTarget material = materialFor(look, expected);
        if (material != null && st.queue.offer(key, structure.origin().asLong())) {
            st.materials.put(key, material);
        }
    }

    // --- fluids around the buildings (since 1.0.0) ----------------------------------------

    /**
     * The fluid survey: the bands of the colony's finished buildings (footprint and one block round, up to the
     * height, see {@link FluidRules}) round-robin, top down, with the same budget as the block survey. Water and
     * lava the colony may take away go on the repair queue, for the Builders and Masons to clear.
     */
    static void surveyFluids(ServerLevel level, Colony colony, State st) {
        MinecraftServer server = level.getServer();
        if (!NeroColoniesConfig.FLUID_CLEARING_ENABLED.get()) {
            return;
        }
        ColonyConstruction.Plan plan = ColonyConstruction.get(server).peek(colony.colonyId());
        if (plan == null) {
            return;
        }
        List<ColonyConstruction.Structure> structures = plan.structures();
        int budget = RepairRules.surveyBudget(NeroColoniesConfig.REPAIR_SURVEY_BLOCKS_PER_CYCLE.get(),
                st.queue.size(), MAX_QUEUE);
        if (structures.isEmpty() || budget <= 0) {
            return;
        }
        boolean building = plan.active() != null;
        RepairRules.Cursor cursor = RepairRules.normalise(st.fluidCursor, structures.size());
        int bandIndex = -1;
        Construction.FluidBand band = null;
        int size = 0;
        int steps = 0;
        int hops = 0;
        while (steps < budget && hops <= structures.size() && !st.queue.isFull()) {
            ColonyConstruction.Structure structure = structures.get(cursor.structure());
            if (bandIndex != cursor.structure()) {
                bandIndex = cursor.structure();
                band = bandOf(server, plan, structure);
                size = band == null ? 0 : band.size();
            }
            steps++;
            if (band == null || cursor.cell() >= size) {
                cursor = RepairRules.nextStructure(cursor, structures.size());
                hops++;
                continue;
            }
            BlockPos pos = band.cell(cursor.cell());
            if (pos == null || !level.isLoaded(pos)) {
                cursor = RepairRules.nextStructure(cursor, structures.size());
                hops++;
                continue;
            }
            considerFluid(level, colony, st, band, structure, pos, building);
            RepairRules.Cursor next = RepairRules.nextCell(cursor, size, structures.size());
            if (next.structure() != cursor.structure()) {
                hops++;
            }
            cursor = next;
        }
        st.fluidCursor = cursor;
    }

    /** Queues one band cell's fluid, or lets go of a queued fluid cell that no longer needs clearing. */
    private static boolean considerFluid(ServerLevel level, Colony colony, State st, Construction.FluidBand band,
            ColonyConstruction.Structure structure, BlockPos pos, boolean building) {
        long key = pos.asLong();
        boolean clear = colony.contains(pos)
                && !(building && Construction.insideActiveSite(level.getServer(), colony.colonyId(), pos))
                && Construction.fluidAction(level, colony, band, pos) != FluidRules.Action.LEAVE;
        if (!clear) {
            if (st.fluids.contains(key)) {
                st.drop(key);
            }
            return false;
        }
        if (st.queue.contains(key)) {
            return false;
        }
        if (st.queue.offer(key, structure.origin().asLong())) {
            st.fluids.add(key);
            return true;
        }
        return false;
    }

    /** A finished building's fluid band, or null when it is passed over (under upgrade, wet, no grid). */
    @Nullable
    private static Construction.FluidBand bandOf(MinecraftServer server, ColonyConstruction.Plan plan,
            ColonyConstruction.Structure structure) {
        if (skipped(plan, structure)) {
            return null;
        }
        Blueprint look = ColonyStyles.look(server, structure.blueprint(), structure.styleOrNull());
        if (look == null || !look.hasGrid() || Construction.wet(look)) {
            return null;
        }
        return new Construction.FluidBand(look, structure.origin(), structure.rotation());
    }

    /** What {@code /nerocolonies colony clearfluids} did: buildings looked at, cells queued, queue now full. */
    public record FluidSweep(int buildings, int queued, boolean full) {
    }

    /**
     * Queues the water and lava around every finished building of the colony at once (loaded chunks only, at
     * most {@value #FLUID_SWEEP_LIMIT} cells), for the Builders and Masons to clear. Nothing is removed here.
     * The caller has checked the permission ({@link ColonyPermissions}).
     */
    public static FluidSweep sweepFluids(ServerLevel level, Colony colony) {
        MinecraftServer server = level.getServer();
        if (!enabled(level, colony) || !NeroColoniesConfig.FLUID_CLEARING_ENABLED.get()) {
            return new FluidSweep(0, 0, false);
        }
        ColonyConstruction.Plan plan = ColonyConstruction.get(server).peek(colony.colonyId());
        if (plan == null) {
            return new FluidSweep(0, 0, false);
        }
        State st = state(colony.colonyId());
        boolean building = plan.active() != null;
        int looked = 0;
        int buildings = 0;
        int queued = 0;
        for (ColonyConstruction.Structure structure : plan.structures()) {
            if (looked >= FLUID_SWEEP_LIMIT || st.queue.isFull()) {
                break;
            }
            Construction.FluidBand band = bandOf(server, plan, structure);
            if (band == null) {
                continue;
            }
            buildings++;
            int size = band.size();
            for (int i = 0; i < size && looked < FLUID_SWEEP_LIMIT && !st.queue.isFull(); i++) {
                looked++;
                BlockPos pos = band.cell(i);
                if (pos != null && level.isLoaded(pos)
                        && considerFluid(level, colony, st, band, structure, pos, building)) {
                    queued++;
                }
            }
        }
        return new FluidSweep(buildings, queued, st.queue.isFull());
    }

    /** Takes the fluid out of one queued fluid cell, re-checking everything first. */
    private static Result clearFluid(ServerLevel level, Colony colony, State st, long origin, BlockPos pos) {
        MinecraftServer server = level.getServer();
        long key = pos.asLong();
        if (!NeroColoniesConfig.FLUID_CLEARING_ENABLED.get()) {
            st.drop(key);
            return Result.DROPPED;
        }
        if (!level.isLoaded(pos)) {
            return Result.WAIT;
        }
        ColonyConstruction.Plan plan = ColonyConstruction.get(server).peek(colony.colonyId());
        Construction.FluidBand band = null;
        if (plan != null) {
            for (ColonyConstruction.Structure structure : plan.structures()) {
                if (structure.origin().asLong() == origin) {
                    band = bandOf(server, plan, structure);
                    break;
                }
            }
        }
        if (band == null || !band.contains(pos) || !colony.contains(pos)
                || Construction.insideActiveSite(server, colony.colonyId(), pos)) {
            st.drop(key);
            return Result.DROPPED;
        }
        FluidRules.Action action = Construction.fluidAction(level, colony, band, pos);
        if (action == FluidRules.Action.LEAVE) {
            st.drop(key);
            return Result.DROPPED;
        }
        boolean changed = Construction.applyFluid(level, colony, pos, action);
        st.drop(key);
        return changed ? Result.REPAIRED : Result.DROPPED;
    }

    /** What a cell holds, as {@link RepairRules} sees it. */
    static RepairRules.Found classify(ServerLevel level, BlockPos pos, BlockState found, BlockState expected) {
        if (found.is(expected.getBlock()) || RepairRules.aged(BuiltInRegistries.BLOCK.getKey(found.getBlock())
                .getPath(), BuiltInRegistries.BLOCK.getKey(expected.getBlock()).getPath())) {
            return RepairRules.Found.SAME; // any state: a tended machine running is never damage
        }
        boolean guarded = Construction.offLimits(found) || found.hasBlockEntity()
                || level.getBlockEntity(pos) != null;
        return RepairRules.classify(false, found.isAir(), found.is(BlockTags.FIRE), guarded,
                !found.getFluidState().isEmpty() && found.canBeReplaced(),
                found.canBeReplaced() || (found.is(Construction.VEGETATION) && !found.is(BlockTags.LOGS)));
    }

    /**
     * What a repaired block takes: one of the blueprint's material that the block's item matches, else one of the
     * block's own item, else null (the block has no item; the cell is left). Two for a double slab and one for each
     * candle since 2.0.0: with one for all of them, a repaired slab could be broken again for more than it cost.
     */
    @Nullable
    static ItemTarget materialFor(Blueprint look, BlockState expected) {
        Item item = expected.getBlock().asItem();
        boolean hasItem = item != Items.AIR;
        ItemTarget match = null;
        if (hasItem) {
            ItemStack stack = new ItemStack(item);
            for (ItemTarget material : look.materials()) {
                if (material.matches(stack)) {
                    match = material;
                    break;
                }
            }
        }
        int count = PlanBlocks.count(expected);
        return switch (RepairRules.material(match != null, hasItem)) {
            case BLUEPRINT -> match == null ? null : new ItemTarget(match.item(), match.tag(), count);
            case OWN_ITEM -> {
                ItemTarget own = WorkSiteWork.itemFor(expected.getBlock());
                yield own == null ? null : new ItemTarget(own.item(), own.tag(), count);
            }
            case NONE -> null;
        };
    }

    /**
     * Whether this is the upper half of a door, the head of a bed or the like, and the half that belongs to it is
     * gone too. One item makes both, so the first half brings the second with it.
     */
    private static boolean secondHalfAlone(ServerLevel level, BlockPos pos, BlockState expected) {
        BlockPos other = PlanBlocks.isSecondHalf(expected) ? DesignCosts.otherHalf(expected) : null;
        return other != null && !DesignCosts.isOtherHalf(level.getBlockState(pos.offset(other)), expected);
    }

    /** The other half of a repaired door or bed, laid with the first for the one item both take. */
    private static void laySecondHalf(ServerLevel level, Colony colony, Target target, long origin, BlockPos pos) {
        BlockPos other = PlanBlocks.isSecondHalf(target.expected()) ? null : DesignCosts.otherHalf(target.expected());
        if (other == null) {
            return;
        }
        BlockPos there = pos.offset(other);
        ColonyConstruction.Plan plan = ColonyConstruction.get(level.getServer()).peek(colony.colonyId());
        Target second = plan == null || !level.isLoaded(there) ? null : target(level.getServer(), plan, origin, there);
        if (second == null || !DesignCosts.isOtherHalf(second.expected(), target.expected())
                || !colony.contains(there) || Construction.occupied(level, there)) {
            return;
        }
        BlockState found = level.getBlockState(there);
        if (RepairRules.decide(true, classify(level, there, found, second.expected()))
                == RepairRules.Verdict.REPAIR) {
            Construction.layBlock(level, colony, there, found, second.expected());
            State st = STATES.get(colony.colonyId());
            if (st != null) {
                st.drop(there.asLong());
            }
        }
    }

    /** A building passed over by the survey: under upgrade, or standing on a build site's plot. */
    private static boolean skipped(ColonyConstruction.Plan plan, ColonyConstruction.Structure structure) {
        ColonyConstruction.PlotRect plot = structure.plotOrNull();
        for (ColonyConstruction.Plan.Build build : plan.builds()) {
            ColonyConstruction.Structure target = build.upgradeTarget();
            if (target != null && target.origin().equals(structure.origin())) {
                return true;
            }
            ColonyConstruction.PlotRect activePlot = build.activePlot();
            if (activePlot != null && activePlot.equals(plot)) {
                return true;
            }
        }
        return false;
    }

    /** Tallies the queue's materials against colony storage: which labels have none, and what is short. */
    private static void recount(MinecraftServer server, Colony colony, State st) {
        Map<String, ItemTarget> targets = new LinkedHashMap<>();
        Map<String, Integer> needed = new HashMap<>();
        for (ItemTarget material : st.materials.values()) {
            String label = material.label();
            targets.putIfAbsent(label, material);
            needed.merge(label, material.count(), Integer::sum);
        }
        st.empty.clear();
        List<Shortfall> shortfalls = new ArrayList<>();
        for (Map.Entry<String, ItemTarget> entry : targets.entrySet()) {
            int want = needed.getOrDefault(entry.getKey(), 0);
            int have = ColonyStorage.count(server, colony.colonyId(), entry.getValue());
            if (have <= 0) {
                st.empty.add(entry.getKey());
            }
            if (have < want) {
                ItemTarget target = entry.getValue();
                shortfalls.add(new Shortfall(new ItemTarget(target.item(), target.tag(), want), want, want - have));
            }
        }
        st.shortfalls = List.copyOf(shortfalls);
    }

    // --- paths and lights ----------------------------------------------------------------

    /** A few laid path cells: a damaged one that is path ground again is queued again; anything else is let go. */
    private static void checkPaths(ServerLevel level, Colony colony, State st) {
        MinecraftServer server = level.getServer();
        if (!NeroColoniesConfig.PATHS_ENABLED.get()) {
            return;
        }
        ColonyPaths store = ColonyPaths.get(server);
        ColonyPaths.Network network = store.peek(colony.colonyId());
        if (network == null || network.laid().isEmpty()) {
            return;
        }
        List<ColonyConstruction.PlotRect> areas = Construction.groundAreas(server, colony.colonyId());
        List<Long> laid = network.laid();
        boolean changed = false;
        int index = Math.floorMod(st.pathCursor, laid.size());
        for (int n = 0; n < PATH_CHECKS_PER_CYCLE && !laid.isEmpty(); n++) {
            if (index >= laid.size()) {
                index = 0;
            }
            BlockPos cell = BlockPos.of(laid.get(index));
            if (!level.isLoaded(cell)) {
                index++;
                continue;
            }
            boolean isPath = level.getBlockState(cell).is(PathWork.PATHS);
            boolean allowed = colony.contains(cell) && !PathWork.insideAreas(areas, cell.getX(), cell.getZ());
            int delta = 0;
            boolean layable = false;
            BlockPos ground = cell;
            if (!isPath && allowed) {
                ground = new BlockPos(cell.getX(), Construction.groundAt(level, cell.getX(), cell.getZ()) - 1,
                        cell.getZ());
                delta = ground.getY() - cell.getY();
                layable = PathWork.layable(level, ground);
            }
            RepairRules.PathVerdict verdict = RepairRules.pathVerdict(isPath, allowed, delta, layable);
            if (verdict == RepairRules.PathVerdict.KEEP) {
                index++;
                continue;
            }
            if (verdict == RepairRules.PathVerdict.REQUEUE && !network.addPending(ground.asLong())
                    && network.pendingRoom() <= 0) {
                index++; // the pending list is full: try again later
                continue;
            }
            laid.remove(index); // laid again (and remembered again) by PathWork.lay, or let go
            changed = true;
        }
        st.pathCursor = index;
        if (changed) {
            store.touch();
        }
    }

    /** A few recorded path lights: one that no longer stands leaves the list, so the Lamplighter sets it again. */
    private static void checkLights(ServerLevel level, Colony colony, State st) {
        ColonyPaths store = ColonyPaths.get(level.getServer());
        ColonyPaths.Network network = store.peek(colony.colonyId());
        if (network == null || network.lit().isEmpty()) {
            return;
        }
        List<Long> lit = network.lit();
        boolean changed = false;
        int index = Math.floorMod(st.lightCursor, lit.size());
        for (int n = 0; n < LIGHT_CHECKS_PER_CYCLE && !lit.isEmpty(); n++) {
            if (index >= lit.size()) {
                index = 0;
            }
            if (PathLighting.lightGone(level, lit.get(index))) {
                lit.remove(index);
                changed = true;
            } else {
                index++;
            }
        }
        st.lightCursor = index;
        if (changed) {
            store.touch();
        }
    }

    // --- work-site rings ------------------------------------------------------------------

    /**
     * Whether a quarry or field ring may be checked for missing fences and lights now: self-repair is on and the
     * site's ring was not checked within the last colony cycle. Records the check.
     */
    public static boolean ringCheckDue(ServerLevel level, Colony colony, long siteKey) {
        if (!enabled(level, colony)) {
            return false;
        }
        State st = state(colony.colonyId());
        long now = level.getGameTime();
        Long last = st.ringChecked.get(siteKey);
        if (last != null && now >= last && now - last < Math.max(20, NeroColoniesConfig.colonyTickInterval())) {
            return false;
        }
        if (st.ringChecked.size() >= MAX_RING_ENTRIES) {
            st.ringChecked.clear();
        }
        st.ringChecked.put(siteKey, now);
        return true;
    }

    // --- the Nerans' strokes --------------------------------------------------------------

    /** What one repair stroke did. */
    public enum Result {
        /** The block was put back. */
        REPAIRED,
        /** Not now: away, somebody in the way, or no material in store. The cell stays queued. */
        WAIT,
        /** The cell is no longer the colony's to repair (sound, changed, gone). It left the queue. */
        DROPPED
    }

    /**
     * The queued cell nearest {@code near} that may be repaired now (loaded, its material in store), among the
     * first {@value #NEXT_CELL_SCAN} queued that are; or null.
     */
    @Nullable
    public static BlockPos nextCell(ServerLevel level, Colony colony, BlockPos near) {
        if (!enabled(level, colony) || Construction.workBlocker(colony) != null) {
            return null;
        }
        State st = STATES.get(colony.colonyId());
        if (st == null || st.queue.isEmpty()) {
            return null;
        }
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        int ready = 0;
        // Cells that wait for a material do not count, or a long list of them would hide one that could be done.
        for (Long packed : st.queue.first(MAX_QUEUE)) {
            ItemTarget material = st.materials.get(packed);
            boolean fluid = st.fluids.contains(packed); // nothing to pay with: water and lava are taken away
            if (!fluid && (material == null || st.empty.contains(material.label()))) {
                continue;
            }
            BlockPos cell = BlockPos.of(packed);
            if (!level.isLoaded(cell)) {
                continue;
            }
            if (++ready > NEXT_CELL_SCAN) {
                break;
            }
            double distance = cell.distSqr(near);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = cell;
            }
        }
        return best;
    }

    /** A queued cell nobody could reach goes to the back of the queue. */
    public static void defer(Colony colony, BlockPos cell) {
        State st = STATES.get(colony.colonyId());
        if (st != null) {
            st.queue.moveToBack(cell.asLong());
        }
    }

    /**
     * Repairs one queued cell, re-checking everything first: the building still stands and is not being rebuilt,
     * the cell is in the claim and off the active site, it is still damaged, nobody stands in it, and its
     * material is in store. The caller has walked the Neran into reach.
     */
    public static Result repair(ServerLevel level, Colony colony, BlockPos pos) {
        MinecraftServer server = level.getServer();
        if (server == null || !enabled(level, colony) || Construction.workBlocker(colony) != null) {
            return Result.WAIT;
        }
        State st = STATES.get(colony.colonyId());
        long key = pos.asLong();
        Long origin = st == null ? null : st.queue.originOf(key);
        if (st == null || origin == null) {
            return Result.DROPPED;
        }
        if (st.fluids.contains(key)) {
            return clearFluid(level, colony, st, origin, pos);
        }
        if (!level.isLoaded(pos)) {
            return Result.WAIT;
        }
        ColonyConstruction.Plan plan = ColonyConstruction.get(server).peek(colony.colonyId());
        Target target = plan == null ? null : target(server, plan, origin, pos);
        if (target == null || !colony.contains(pos) || Construction.insideActiveSite(server, colony.colonyId(), pos)) {
            st.drop(key);
            return Result.DROPPED;
        }
        BlockState found = level.getBlockState(pos);
        if (RepairRules.decide(true, classify(level, pos, found, target.expected())) != RepairRules.Verdict.REPAIR) {
            st.drop(key);
            return Result.DROPPED;
        }
        if (Construction.occupied(level, pos)) {
            MakeRoom.at(level, pos, null);
            return Result.WAIT; // never place a block into anybody
        }
        ItemTarget material = materialFor(target.look(), target.expected());
        if (material == null || !target.expected().canSurvive(level, pos)) { // found again once it has a hold
            st.drop(key);
            return Result.DROPPED;
        }
        if (!ColonyStorage.consume(server, colony.colonyId(), List.of(material))) {
            st.empty.add(material.label()); // waits until the next count finds some in store
            return Result.WAIT;
        }
        Construction.layBlock(level, colony, pos, found, target.expected());
        laySecondHalf(level, colony, target, origin, pos);
        st.drop(key);
        return Result.REPAIRED;
    }

    /** A queued cell's building look and the state its blueprint expects there. */
    private record Target(Blueprint look, BlockState expected) {
    }

    @Nullable
    private static Target target(MinecraftServer server, ColonyConstruction.Plan plan, long origin, BlockPos pos) {
        for (ColonyConstruction.Structure structure : plan.structures()) {
            if (structure.origin().asLong() != origin) {
                continue;
            }
            if (skipped(plan, structure)) {
                return null;
            }
            Blueprint look = ColonyStyles.look(server, structure.blueprint(), structure.styleOrNull());
            if (look == null || !look.hasGrid()) {
                return null;
            }
            int rx = pos.getX() - structure.origin().getX();
            int ry = pos.getY() - structure.origin().getY();
            int rz = pos.getZ() - structure.origin().getZ();
            if (rx < 0 || ry < 0 || rz < 0 || rx >= look.width(structure.rotation())
                    || rz >= look.depth(structure.rotation()) || ry >= look.height()) {
                return null;
            }
            BlockPos cell = Blueprint.unrotate(new BlockPos(rx, ry, rz), look.width(), look.depth(),
                    structure.rotation());
            BlockState expected = look.stateAt(cell.getX(), cell.getY(), cell.getZ(), structure.rotation());
            return expected == null ? null : new Target(look, expected);
        }
        return null;
    }

    // --- readouts ---------------------------------------------------------------------------

    /** What the repair queue is short of, as of the last colony cycle. Empty when nothing waits. */
    public static List<Shortfall> shortfalls(UUID colonyId) {
        State st = STATES.get(colonyId);
        return st == null ? List.of() : st.shortfalls;
    }

    /** Cells queued of the building whose corner this is (since 2.0.0). */
    public static int queuedAt(UUID colonyId, net.minecraft.core.BlockPos origin) {
        State st = STATES.get(colonyId);
        if (st == null) {
            return 0;
        }
        long corner = origin.asLong();
        int count = 0;
        for (long cell : st.queue.all()) {
            Long from = st.queue.originOf(cell);
            if (from != null && from == corner && !st.fluids.contains(cell)) {
                count++;
            }
        }
        return count;
    }

    /** Cells queued and cells waiting for materials, for the colony's members. Counts only. */
    public static Counts counts(UUID colonyId) {
        State st = STATES.get(colonyId);
        if (st == null) {
            return new Counts(0, 0);
        }
        int waiting = 0;
        for (Shortfall shortfall : st.shortfalls) {
            waiting += shortfall.missing();
        }
        return new Counts(st.queue.size(), Math.min(waiting, st.queue.size()));
    }
}
