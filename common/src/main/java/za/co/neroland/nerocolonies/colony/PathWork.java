package za.co.neroland.nerocolonies.colony;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.Blueprint;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.content.ColonyStyle;
import za.co.neroland.nerocolonies.content.ItemTarget;

/**
 * The colony's paths in the world: planning a route from each finished building's front door to the
 * beacon ({@link Paths} does the search), and laying it one ground block at a time.
 *
 * <h2>Where a path may go</h2>
 *
 * <p>A column carries a path only when it is inside the claim and loaded (nothing is ever loaded or
 * generated for a path), off every building's ground (its plot, else its footprint) and off the active
 * site, its ground block is in {@code nerocolonies:path_ground} or already in {@code nerocolonies:paths},
 * that block is not protected and has no block entity, there is no fluid in it or just above it, and the
 * two cells above are air or {@code nerocolonies:clearable_vegetation} (but never a log, so a path never
 * leaves a tree floating). Vegetation in the way goes to colony storage when the cell is laid.
 *
 * <h2>What is laid</h2>
 *
 * <ul>
 *   <li><b>Trodden path</b> (from Settled): ground in {@code nerocolonies:trodden_ground} becomes
 *       {@code minecraft:dirt_path}, free, and yields nothing (as with a shovel). Other ground waits for
 *       the paved grade.</li>
 *   <li><b>Paved road</b> (from Thriving): the colony style's look of {@code minecraft:cobblestone}. Each
 *       block takes one of that item from colony storage; with none in store the cell waits. The block
 *       it replaces goes to colony storage. Trodden cells are paved later, after new cells.</li>
 * </ul>
 *
 * <p>{@link #lay} is the one write path, used by the Builders ({@link #layByHand}) and by the colony
 * cycle when no Builder laid a cell ({@link #tick}).
 *
 * <p><b>Privacy (POPIA/GDPR):</b> nothing player-shaped is read or stored.
 */
public final class PathWork {

    /** Blocks that count as a colony path (laid, or anything a pack wants Nerans to treat as one). */
    public static final TagKey<Block> PATHS = TagKey.create(Registries.BLOCK,
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "paths"));

    /** Ground a path may be laid on. */
    public static final TagKey<Block> PATH_GROUND = TagKey.create(Registries.BLOCK,
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "path_ground"));

    /** Ground the trodden grade turns into a dirt path (what a shovel would). */
    public static final TagKey<Block> TRODDEN_GROUND = TagKey.create(Registries.BLOCK,
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "trodden_ground"));

    /** The standard block of a paved road; a colony style may swap it. */
    public static final Identifier PAVING = Identifier.withDefaultNamespace("cobblestone");

    /** Pending cells looked at per call when choosing what to lay next. */
    private static final int SCAN_LIMIT = 64;

    /** Pending cells a Builder looks through (cheap reads) for one it can lay now. */
    private static final int NEXT_CELL_SCAN = 256;

    /**
     * When a Builder last laid a path cell for each colony, in game time. Session-only: while it is within
     * the last colony cycle, the cycle leaves the laying to the Builders.
     */
    private static final Map<UUID, Long> HAND_LAID = new java.util.concurrent.ConcurrentHashMap<>();

    private PathWork() {
    }

    /** What {@link #lay} did with a cell. */
    public enum Outcome {
        /** A block was changed. */
        LAID,
        /** Nothing yet: the chunk is away, or the paved grade is not available. The cell stays. */
        WAIT,
        /** The cell no longer passes the rules, or is already a path. It leaves the list. */
        DROP
    }

    /** Forgets the session state of a dissolved colony. */
    public static void forget(UUID colonyId) {
        HAND_LAID.remove(colonyId);
    }

    // --- the colony cycle -------------------------------------------------------

    /**
     * One colony cycle of path work: plan at most one unrouted building, then, if no Builder laid a cell
     * during the last cycle, lay up to {@code pathCellsPerCycle} cells.
     */
    public static void tick(ServerLevel level, Colony colony) {
        MinecraftServer server = level.getServer();
        if (server == null || !active(level, colony)) {
            return;
        }
        ColonyStage stage = ColonyProgress.stage(server, colony);
        ColonyPaths store = ColonyPaths.get(server);
        ColonyPaths.Network network = store.network(colony.colonyId());
        boolean changed = plan(level, colony, network);

        long now = level.getGameTime();
        Long last = HAND_LAID.get(colony.colonyId());
        boolean builderBusy = last != null && now >= last
                && now - last <= Math.max(20, NeroColoniesConfig.colonyTickInterval());
        int budget = Math.max(0, NeroColoniesConfig.PATH_CELLS_PER_CYCLE.get());
        if (!builderBusy && budget > 0) {
            changed |= layFallback(level, colony, network, stage, budget);
        }
        if (changed) {
            store.touch();
        }
    }

    /**
     * Whether this colony does path work now: paths on, not the gallery sandbox, Settled or later, work
     * not stopped, and nothing under construction.
     */
    public static boolean active(ServerLevel level, Colony colony) {
        MinecraftServer server = level.getServer();
        if (server == null || !NeroColoniesConfig.PATHS_ENABLED.get()
                || !level.dimension().equals(colony.dimension())
                || ColonyLife.isSandbox(server, colony.colonyId())
                || Construction.workBlocker(colony) != null) {
            return false;
        }
        if (!ColonyProgress.stage(server, colony).atLeast(ColonyStage.SETTLED)) {
            return false;
        }
        ColonyConstruction.Plan plan = ColonyConstruction.get(server).peek(colony.colonyId());
        return plan == null || plan.active() == null;
    }

    // --- planning ---------------------------------------------------------------

    /**
     * Routes at most one finished building that has no route yet, nearest the beacon first, and queues the
     * cells of its route that are not a path already.
     *
     * @return whether the network changed
     */
    static boolean plan(ServerLevel level, Colony colony, ColonyPaths.Network network) {
        MinecraftServer server = level.getServer();
        ColonyConstruction.Plan plan = ColonyConstruction.get(server).peek(colony.colonyId());
        if (plan == null) {
            return false;
        }
        List<ColonyConstruction.Structure> structures = plan.structures();
        boolean changed = network.noteStructureCount(structures.size());
        Set<Long> standing = new HashSet<>();
        for (ColonyConstruction.Structure structure : structures) {
            standing.add(structure.origin().asLong());
        }
        changed |= network.retainOrigins(standing);

        BlockPos beacon = colony.beaconPos();
        ColonyConstruction.Structure next = null;
        long bestDistance = Long.MAX_VALUE;
        for (ColonyConstruction.Structure structure : structures) {
            if (network.isRouted(structure.origin().asLong())) {
                continue;
            }
            long dx = structure.origin().getX() - beacon.getX();
            long dz = structure.origin().getZ() - beacon.getZ();
            long distance = dx * dx + dz * dz;
            if (distance < bestDistance) {
                bestDistance = distance;
                next = structure;
            }
        }
        if (next == null || network.pendingRoom() <= 0) {
            return changed;
        }
        long origin = next.origin().asLong();
        Blueprint look = ColonyStyles.look(server, next.blueprint(), next.styleOrNull());
        if (look == null) {
            network.markUnreachable(origin); // its blueprint left with a datapack; retried later
            return true;
        }
        BlockPos start = startOf(next, look);

        Set<Long> pendingColumns = new HashSet<>();
        for (Long cell : network.pending()) {
            pendingColumns.add(Paths.pack(BlockPos.getX(cell), BlockPos.getZ(cell)));
        }
        LevelGround ground = new LevelGround(level, colony, Construction.groundAreas(server, colony.colonyId()),
                pendingColumns, start.getX(), start.getZ());
        int radius = colony.claimRadius();
        List<Paths.Column> route = Paths.route(ground, start.getX(), start.getZ(), beacon.getX(), beacon.getZ(),
                beacon.getX() - radius, beacon.getZ() - radius, beacon.getX() + radius, beacon.getZ() + radius,
                Paths.DEFAULT_NODE_CAP);
        if (za.co.neroland.nerocolonies.colony.streets.Streets.planCrossing(level, colony, network, ground, route, start)) {
            network.markRouted(origin); // over a bridge or up a stairway (2.0.0)
            return true;
        }
        if (route.isEmpty()) {
            if (ground.missingChunk) {
                return changed; // part of the claim is away: plan again on a later cycle
            }
            network.markUnreachable(origin);
            return true;
        }
        List<Long> cells = new ArrayList<>();
        for (Paths.Column column : route) {
            if (ground.isPath(column.x(), column.z())) {
                continue;
            }
            int height = ground.heightAt(column.x(), column.z());
            if (height != Paths.UNUSABLE) {
                cells.add(BlockPos.asLong(column.x(), height - 1, column.z()));
            }
        }
        if (cells.size() > network.pendingRoom()) {
            return changed; // wait until enough of the network is laid to queue the whole route
        }
        for (Long cell : cells) {
            network.addPending(cell);
        }
        network.markRouted(origin);
        za.co.neroland.nerocolonies.colony.streets.Streets.planSteps(level, colony, ground, route);
        return true;
    }

    /**
     * Where a building's route starts: the cell just outside the middle of its front face, or, for a
     * building on a reserved plot, of the plot's front edge (the plot is kept clear of paths).
     */
    public static BlockPos startOf(ColonyConstruction.Structure structure, Blueprint look) {
        ColonyConstruction.PlotRect plot = structure.plotOrNull();
        if (plot != null) {
            BlockPos corner = new BlockPos(plot.origin().getX(), structure.origin().getY(), plot.origin().getZ());
            return Construction.frontCentre(corner, plot.sizeX(), plot.sizeZ(), structure.rotation());
        }
        return Construction.frontCentre(structure.origin(), look.width(structure.rotation()),
                look.depth(structure.rotation()), structure.rotation());
    }

    /** The world as {@link Paths.Ground}: every rule a path cell must pass, cached per column. */
    public static final class LevelGround implements Paths.Ground {

        private final ServerLevel level;
        private final Colony colony;
        private final List<ColonyConstruction.PlotRect> areas;
        private final Set<Long> pendingColumns;
        private final long startColumn;
        private final Map<Long, Integer> heights = new HashMap<>();
        private final Set<Long> laidColumns = new HashSet<>();
        private final Map<Long, Integer> streets;
        private final Set<Long> streetWays;
        private final Set<Long> walls;
        private final Map<Long, Integer> underWalls;
        private boolean walking;
        private boolean wading;
        private boolean missingChunk;

        public LevelGround(ServerLevel level, Colony colony, List<ColonyConstruction.PlotRect> areas,
                Set<Long> pendingColumns, int startX, int startZ) {
            this.level = level;
            this.colony = colony;
            this.areas = areas;
            this.pendingColumns = pendingColumns;
            this.startColumn = Paths.pack(startX, startZ);
            // Kerbs, stairs, bridges and track (2.0.0) are walked on at a height of their own.
            za.co.neroland.nerocolonies.colony.streets.ColonyStreets.Account street =
                    za.co.neroland.nerocolonies.colony.streets.ColonyStreets.get(level.getServer())
                            .peek(colony.colonyId());
            this.streets = street == null ? Map.of() : street.walk();
            this.streetWays = street == null ? Set.of() : street.ways();
            za.co.neroland.nerocolonies.colony.walls.ColonyWalls.Account wall =
                    za.co.neroland.nerocolonies.colony.walls.Walls.of(level.getServer(), colony.colonyId());
            this.walls = wall == null ? Set.of() : wall.blocked();
            this.underWalls = wall == null ? Map.of() : wall.under();
        }

        /**
         * Every column a Neran can walk over counts, also where the colony may not lay a path; with {@code wading},
         * water does too. To be asked before the first height is read.
         */
        public LevelGround forWalking(boolean wading) {
            this.walking = true;
            this.wading = wading;
            return this;
        }

        /** Whether some of the ground asked for lay in a chunk that is not loaded. */
        public boolean missingChunk() {
            return this.missingChunk;
        }

        @Override
        public int heightAt(int x, int z) {
            long key = Paths.pack(x, z);
            Integer known = this.heights.get(key);
            if (known != null) {
                return known;
            }
            int height = measure(x, z, key);
            this.heights.put(key, height);
            return height;
        }

        private int measure(int x, int z, long key) {
            BlockPos probe = new BlockPos(x, this.colony.beaconPos().getY(), z);
            if (!this.colony.contains(probe)) {
                return Paths.UNUSABLE;
            }
            if (!this.level.isLoaded(probe)) {
                this.missingChunk = true;
                return Paths.UNUSABLE;
            }
            if (key != this.startColumn && insideAreas(this.areas, x, z)) {
                return Paths.UNUSABLE;
            }
            if (this.walls.contains(key)) {
                return Paths.UNUSABLE;
            }
            Integer street = this.streets.get(key);
            if (street != null) {
                if (this.streetWays.contains(key)) {
                    this.laidColumns.add(key);
                }
                return street;
            }
            Integer under = this.underWalls.get(key); // below a wall walk, through a tower or a gate (2.0.0)
            int ground = under != null ? under : Construction.groundAt(this.level, x, z);
            BlockPos cell = new BlockPos(x, ground - 1, z);
            if (!layable(this.level, cell) && !(this.walking && walkable(this.level, cell, this.wading))) {
                return Paths.UNUSABLE;
            }
            if (this.level.getBlockState(cell).is(PATHS)) {
                this.laidColumns.add(key);
            }
            return ground;
        }

        @Override
        public boolean isPath(int x, int z) {
            long key = Paths.pack(x, z);
            if (this.pendingColumns.contains(key)) {
                return true;
            }
            heightAt(x, z);
            return this.laidColumns.contains(key);
        }
    }

    // --- the rules ------------------------------------------------------------------

    /** Whether the column {@code (x, z)} lies on any of the given building grounds. */
    public static boolean insideAreas(List<ColonyConstruction.PlotRect> areas, int x, int z) {
        for (ColonyConstruction.PlotRect area : areas) {
            if (area.containsColumn(x, z, 0)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether a path may be laid at {@code cell} (a ground block): path ground or already a path, not
     * protected, no block entity, no fluid in or above it, and only air or non-log vegetation in the two
     * cells above. The caller checks the claim, the loaded chunk and the building grounds.
     */
    static boolean layable(ServerLevel level, BlockPos cell) {
        BlockState state = level.getBlockState(cell);
        if (!(state.is(PATH_GROUND) || state.is(PATHS)) || Construction.offLimits(state)
                || state.hasBlockEntity() || level.getBlockEntity(cell) != null) {
            return false;
        }
        if (!level.getFluidState(cell).isEmpty() || !level.getFluidState(cell.above()).isEmpty()) {
            return false;
        }
        for (int dy = 1; dy <= 2; dy++) {
            BlockPos pos = cell.above(dy);
            BlockState above = level.getBlockState(pos);
            if (above.isAir() || za.co.neroland.nerocolonies.colony.walls.Gates.is(above)) {
                continue;
            }
            if (!above.is(Construction.VEGETATION) || above.is(BlockTags.LOGS) || Construction.offLimits(above)
                    || above.hasBlockEntity() || level.getBlockEntity(pos) != null) {
                return false;
            }
        }
        return true;
    }

    /** Whether a Neran can stand on {@code cell} without harm, or wade through it when it is water. */
    private static boolean walkable(ServerLevel level, BlockPos cell, boolean wading) {
        BlockState state = level.getBlockState(cell);
        boolean water = level.getFluidState(cell).is(net.minecraft.tags.FluidTags.WATER);
        if (water ? !wading : !state.isFaceSturdy(level, cell, Direction.UP) || state.is(Blocks.MAGMA_BLOCK)) {
            return false;
        }
        for (int dy = 1; dy <= 2; dy++) {
            BlockPos pos = cell.above(dy);
            BlockState above = level.getBlockState(pos);
            if (!above.getCollisionShape(level, pos).isEmpty() || !level.getFluidState(pos).isEmpty()
                    || above.is(BlockTags.FIRE) || above.is(Blocks.SWEET_BERRY_BUSH) || above.is(Blocks.POWDER_SNOW)) {
                return false;
            }
        }
        return true;
    }

    /** The block a paved road is made of in this colony's style (the Mason makes it too). */
    public static Block pavedBlock(MinecraftServer server, UUID colonyId) {
        Identifier id = PAVING;
        Identifier style = ColonyStyles.styleOf(server, colonyId);
        if (style != null) {
            ColonyStyle found = ColonyDefinitions.stylesForServer(server).get(style);
            Identifier swapped = found == null ? null : found.blocks().get(PAVING);
            if (swapped != null && BuiltInRegistries.BLOCK.containsKey(swapped)) {
                id = swapped;
            }
        }
        return BuiltInRegistries.BLOCK.containsKey(id) ? BuiltInRegistries.BLOCK.getValue(id) : Blocks.COBBLESTONE;
    }

    /** The storage item one paved block takes, or null when the block has no item. */
    @Nullable
    private static ItemTarget pavingItem(Block paved) {
        Item item = paved.asItem();
        if (item == Items.AIR) {
            return null;
        }
        return new ItemTarget(Optional.of(BuiltInRegistries.ITEM.getKey(item)), Optional.empty(), 1);
    }

    /** Whether colony storage holds at least one paving block. */
    private static boolean pavingStocked(MinecraftServer server, UUID colonyId, Block paved) {
        ItemTarget target = pavingItem(paved);
        return target != null && ColonyStorage.count(server, colonyId, target) >= 1;
    }

    // --- laying ---------------------------------------------------------------------

    /**
     * The one write path: lays the path at a queued cell (a packed ground-block position), re-checking
     * every rule first.
     */
    static Outcome lay(ServerLevel level, Colony colony, long packed, ColonyStage stage,
            List<ColonyConstruction.PlotRect> areas, boolean trodden) {
        Outcome outcome = layCell(level, colony, packed, stage, areas, trodden);
        if (outcome != Outcome.WAIT) {
            // Remember the laid cell for the Lamplighter (a cell already a path counts too).
            int x = BlockPos.getX(packed);
            int z = BlockPos.getZ(packed);
            BlockPos probe = new BlockPos(x, BlockPos.getY(packed), z);
            if (level.isLoaded(probe) && colony.contains(probe)) {
                BlockPos cell = new BlockPos(x, Construction.groundAt(level, x, z) - 1, z);
                if (level.getBlockState(cell).is(PATHS)) {
                    ColonyPaths.get(level.getServer()).network(colony.colonyId()).addLaid(cell.asLong());
                }
            }
        }
        return outcome;
    }

    private static Outcome layCell(ServerLevel level, Colony colony, long packed, ColonyStage stage,
            List<ColonyConstruction.PlotRect> areas, boolean trodden) {
        MinecraftServer server = level.getServer();
        int x = BlockPos.getX(packed);
        int z = BlockPos.getZ(packed);
        BlockPos probe = new BlockPos(x, BlockPos.getY(packed), z);
        if (!level.isLoaded(probe)) {
            return Outcome.WAIT;
        }
        if (!colony.contains(probe) || insideAreas(areas, x, z)) {
            return Outcome.DROP; // a building or a plot has been sited here since
        }
        BlockPos cell = new BlockPos(x, Construction.groundAt(level, x, z) - 1, z);
        if (!layable(level, cell)) {
            return Outcome.DROP;
        }
        BlockState state = level.getBlockState(cell);
        boolean thriving = stage.atLeast(ColonyStage.THRIVING);
        ColonyPaths.Network network = ColonyPaths.get(server).network(colony.colonyId());
        if (state.is(Blocks.DIRT_PATH)) {
            if (!thriving) {
                network.addTrodden(cell.asLong()); // paved once the colony is Thriving
                return Outcome.DROP;
            }
            return pave(level, colony, cell, state) ? Outcome.LAID : (trodden ? Outcome.WAIT : keepTrodden(network,
                    cell));
        }
        if (state.is(PATHS)) {
            return Outcome.DROP; // already a path (paved, or a block a pack counts as one)
        }
        if (thriving && pave(level, colony, cell, state)) {
            return Outcome.LAID;
        }
        if (state.is(TRODDEN_GROUND)) {
            clearAbove(level, colony, cell);
            level.setBlock(cell, Blocks.DIRT_PATH.defaultBlockState(), Block.UPDATE_ALL);
            network.addTrodden(cell.asLong());
            return Outcome.LAID;
        }
        return Outcome.WAIT; // sand, stone, planet ground: waits for the paved grade
    }

    /** A dirt path in the pending list with no paving in store: it moves to the trodden list. */
    private static Outcome keepTrodden(ColonyPaths.Network network, BlockPos cell) {
        network.addTrodden(cell.asLong());
        return Outcome.DROP;
    }

    /**
     * Paves one cell: takes one paving block from storage, clears the vegetation above, breaks the old
     * ground block into storage and places the paving.
     *
     * @return whether it was paved (false when storage has none)
     */
    private static boolean pave(ServerLevel level, Colony colony, BlockPos cell, BlockState state) {
        MinecraftServer server = level.getServer();
        Block paved = pavedBlock(server, colony.colonyId());
        if (state.is(paved)) {
            return false;
        }
        ItemTarget item = pavingItem(paved);
        if (item == null || !ColonyStorage.consume(server, colony.colonyId(), List.of(item))) {
            return false;
        }
        clearAbove(level, colony, cell);
        Construction.breakToStorage(level, colony, cell, state);
        level.setBlock(cell, paved.defaultBlockState(), Block.UPDATE_ALL);
        return true;
    }

    /** Breaks the vegetation in the two cells above a ground cell into colony storage. */
    private static void clearAbove(ServerLevel level, Colony colony, BlockPos cell) {
        for (int dy = 2; dy >= 1; dy--) {
            BlockPos pos = cell.above(dy);
            BlockState above = level.getBlockState(pos);
            if (!above.isAir() && above.is(Construction.VEGETATION)) {
                Construction.breakToStorage(level, colony, pos, above);
            }
        }
    }

    /** The colony cycle's laying: up to {@code budget} cells, new cells first, then paving trodden ones. */
    private static boolean layFallback(ServerLevel level, Colony colony, ColonyPaths.Network network,
            ColonyStage stage, int budget) {
        MinecraftServer server = level.getServer();
        List<ColonyConstruction.PlotRect> areas = Construction.groundAreas(server, colony.colonyId());
        boolean changed = false;
        int laid = 0;
        List<Long> pending = network.pending();
        int examined = 0;
        int limit = Math.min(SCAN_LIMIT, pending.size());
        while (!pending.isEmpty() && laid < budget && examined < limit) {
            examined++;
            Long cell = pending.remove(0);
            changed = true;
            Outcome outcome = lay(level, colony, cell, stage, areas, false);
            if (outcome == Outcome.WAIT) {
                // Not yet (the chunk is away, or it waits for paving): to the back of the queue, so the
                // cells behind it get their turn.
                pending.add(cell);
            } else if (outcome == Outcome.LAID) {
                laid++;
            }
        }
        if (laid < budget && stage.atLeast(ColonyStage.THRIVING)) {
            List<Long> trodden = network.trodden();
            examined = 0;
            while (!trodden.isEmpty() && laid < budget && examined < SCAN_LIMIT) {
                examined++;
                long cell = trodden.get(0);
                Outcome outcome = lay(level, colony, cell, stage, areas, true);
                if (outcome == Outcome.WAIT) {
                    break; // no paving in store (or the chunk is away): try again next cycle
                }
                trodden.remove(0);
                changed = true;
                if (outcome == Outcome.LAID) {
                    laid++;
                }
            }
        }
        return changed;
    }

    // --- Builders -------------------------------------------------------------------

    /**
     * The ground cell a Builder should work next, or null when there is no path work it can do now. A cheap
     * look only; {@link #layByHand} re-checks every rule.
     */
    @Nullable
    public static BlockPos nextCell(ServerLevel level, Colony colony) {
        MinecraftServer server = level.getServer();
        if (server == null || !active(level, colony)) {
            return null;
        }
        ColonyPaths.Network network = ColonyPaths.get(server).peek(colony.colonyId());
        if (network == null) {
            return null;
        }
        boolean thriving = ColonyProgress.stage(server, colony).atLeast(ColonyStage.THRIVING);
        Block paved = pavedBlock(server, colony.colonyId());
        boolean stocked = thriving && pavingStocked(server, colony.colonyId(), paved);
        List<Long> pending = network.pending();
        for (int i = 0; i < pending.size() && i < NEXT_CELL_SCAN; i++) {
            BlockPos cell = BlockPos.of(pending.get(i));
            if (!level.isLoaded(cell)) {
                continue;
            }
            BlockState state = level.getBlockState(cell);
            if (stocked || state.is(TRODDEN_GROUND) || state.is(PATHS) || !state.is(PATH_GROUND)) {
                // Trodden ground (or a cell that turns out to be done or blocked, which laying drops).
                return cell;
            }
        }
        if (stocked && !network.trodden().isEmpty()) {
            BlockPos cell = BlockPos.of(network.trodden().get(0));
            return level.isLoaded(cell) ? cell : null;
        }
        return null;
    }

    /**
     * A Builder lays the path at {@code cell} by hand. The cell must be queued (pending or trodden); it is
     * laid through {@link #lay} and leaves its list when laid or no longer valid.
     *
     * @return whether a block was laid
     */
    public static boolean layByHand(ServerLevel level, Colony colony, BlockPos cell) {
        MinecraftServer server = level.getServer();
        if (server == null || !active(level, colony)) {
            return false;
        }
        ColonyPaths store = ColonyPaths.get(server);
        ColonyPaths.Network network = store.peek(colony.colonyId());
        if (network == null) {
            return false;
        }
        Long packed = cell.asLong();
        boolean inPending = network.pending().contains(packed);
        boolean inTrodden = !inPending && network.trodden().contains(packed);
        if (!inPending && !inTrodden) {
            return false;
        }
        ColonyStage stage = ColonyProgress.stage(server, colony);
        Outcome outcome = lay(level, colony, packed, stage, Construction.groundAreas(server, colony.colonyId()),
                inTrodden);
        if (outcome == Outcome.WAIT) {
            return false;
        }
        if (inPending) {
            network.pending().remove(packed);
        } else {
            network.trodden().remove(packed);
        }
        store.touch();
        if (outcome == Outcome.LAID) {
            HAND_LAID.put(colony.colonyId(), level.getGameTime());
            return true;
        }
        return false;
    }
}
