package za.co.neroland.nerocolonies.entity.ai.profession;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiPredicate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyCrops;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.colony.ColonyWorkSites;
import za.co.neroland.nerocolonies.colony.Construction;
import za.co.neroland.nerocolonies.colony.WorkSiteWork;
import za.co.neroland.nerocolonies.colony.WorkSites;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.CropRules;
import za.co.neroland.nerocolonies.content.ProfessionDefinition;
import za.co.neroland.nerocolonies.entity.ColonistEntity;

/**
 * The Farmer: keeps a real field. It harvests ripe crops (around its workplace, which is where the
 * farm buildings keep their farmland, and in its own field) and replants them, sows bare farmland
 * from the seeds it carries (its harvest and cut grass, before they reach a box) and then the colony's stored
 * seeds, and lays out and keeps up a field near the workplace: a water source in the
 * middle when there is none, and grass or dirt tilled to farmland. With work sites on (the default) the
 * field is the building's: saved, shared by every Farmer who works there, reserved against other
 * construction and paths, 9, 11 or 13 blocks square as the building goes from level 1 to 3, and fenced
 * and lit by its Farmers when there is nothing else to do (see {@code colony/WorkSiteWork}). Without one
 * it is a 9 x 9 field of the Neran's own for the session. Only the harvest puts goods in storage, so only
 * the harvest counts as productive work. The harvest and cut grass are carried on foot to a Storage Crate
 * or Colony Depot when one stands (see {@link GoodsWork}).
 *
 * <p>Since 1.0.0 a field also grows <b>resource crops</b> when the colony has a building that brings them (a
 * colony crops file, see {@code content/CropRules}): the field's outer ring takes a resource crop for which a seed
 * is in storage and that may grow at the field's level, one seed per cell, and is replanted from the harvest; the
 * rest of the field, and the whole of it when no such seed is in storage, grows food as before.
 */
final class FieldWork {

    private static final List<int[]> CELLS = WorkGeometry.fieldCells(WorkGeometry.FIELD_HALF);

    /** Cells of the wider work-site fields by half-side (5 and 6; 4 is {@link #CELLS}), built once. */
    private static final Map<Integer, List<int[]>> CELLS_BY_HALF = new ConcurrentHashMap<>();

    /** Field centres tried, nearest the workplace first, from just clear of it out to 14 blocks. */
    private static final List<int[]> SITES = WorkGeometry.ringOffsets(WorkGeometry.FIELD_HALF + 2, 14);

    private static final int SITES_PER_CALL = 3;

    /** Ticks to wait after a full search found no field. */
    private static final long RETRY_TICKS = 1200L;

    private FieldWork() {
    }

    static boolean work(ServerLevel level, ColonistEntity neran, Colony colony, ProfessionDefinition profession,
            BlockPos anchor) {
        WorkMemory memory = neran.workMemory();
        int radius = JobSchedule.scanRadius(JobSchedule.searchRadius(profession.workRadius(),
                NeroColoniesConfig.JOB_WORK_RADIUS.get(), 0));
        long now = level.getGameTime();
        Boolean trip = GoodsWork.carryOn(level, neran, colony, false);
        if (trip != null) {
            return trip; // walking a load to storage
        }

        // The field: the building's work site when it has one, else this Neran's own for the session.
        WorkSiteWork.Owner owner = WorkSiteWork.enabled(level, colony)
                ? WorkSiteWork.ownerOf(level, colony, anchor) : null;
        ColonyWorkSites.Site site = null;
        BlockPos field;
        int half = WorkGeometry.FIELD_HALF;
        List<int[]> cells = CELLS;
        if (owner != null) {
            site = WorkSiteWork.siteFor(level, colony, WorkSites.FIELD, owner);
            if (site == null) {
                site = WorkSiteWork.search(level, colony, WorkSites.FIELD, owner, memory.siteSearch,
                        candidate -> goodField(level, colony, WorkSiteWork.fieldCentre(candidate)));
            }
            if (site != null) {
                WorkSiteWork.refresh(level, colony, site, owner);
                half = site.activeSide() / 2;
                cells = cellsFor(half);
                field = WorkSiteWork.fieldCentre(site);
            } else {
                // No saved field. Till the patch derived from this building so an existing farm still has ground.
                var structure = owner.structure();
                var area = owner.area();
                BlockPos ground = area.origin();
                int floor = structure.origin().getY();
                BlockPos derived = WorkArea.fieldCentre(ground.getX(), floor, ground.getZ(),
                        area.sizeX(), area.sizeZ(), owner.level());
                if (memory.field == null || !memory.field.equals(derived)) {
                    memory.field = derived;
                    memory.fieldCellCursor = 0;
                }
                half = WorkArea.fieldSide(owner.level()) / 2;
                cells = cellsFor(half);
                field = memory.field;
                owner = null;
            }
        } else {
            field = memory.field;
        }
        // Resource crops (1.0.0): what the colony's buildings bring, and the level of this field.
        int fieldLevel = site != null ? WorkSites.clampLevel(site.level()) : 1;
        List<ColonyCrops.Active> active = field == null ? List.of() : ColonyCrops.activeFor(level, colony);
        final BlockPos fieldAt = field;
        final int fieldHalf = half;

        // 1. Harvest: the field first, then the farm buildings' farmland around the workplace.
        BlockPos ripe = field == null ? null : scanField(level, colony, field, cells, FieldWork::ripe);
        if (ripe == null) {
            ripe = nearest(level, colony, anchor, radius, 1, 1, (pos, state) -> ripe(pos, state));
        }
        if (ripe != null) {
            if (!WorkSupport.reach(neran, ripe)) {
                return false;
            }
            return harvest(level, neran, colony, ripe, resourceCell(fieldAt, fieldHalf, ripe), fieldLevel, active);
        }

        // 2. Sow bare farmland from the seeds the Farmer carries, then the stored ones: resource seed on the field's
        // resource cells while there is any, food everywhere else.
        List<String> seeds = availableSeeds(level.getServer(), colony, neran);
        List<ColonyCrops.Active> resource = active.isEmpty() ? List.of()
                : ColonyCrops.sowable(level.getServer(), colony, active, fieldLevel);
        if (!seeds.isEmpty() || !resource.isEmpty()) {
            BlockPos self = neran.blockPosition();
            BiPredicate<BlockPos, BlockState> bare = (pos, state) -> state.isAir() && !pos.equals(self)
                    && level.getBlockState(pos.below()).is(Blocks.FARMLAND);
            BiPredicate<BlockPos, BlockState> sowable = (pos, state) -> bare.test(pos, state)
                    && (!seeds.isEmpty() || resourceCell(fieldAt, fieldHalf, pos));
            BlockPos plot = field == null ? null : scanField(level, colony, field, cells, sowable);
            if (plot == null && !seeds.isEmpty()) {
                plot = nearest(level, colony, anchor, radius, 1, 1, bare);
            }
            if (plot != null) {
                if (!WorkSupport.reach(neran, plot)) {
                    return false;
                }
                return sow(level, neran, colony, plot, seeds, resourceCell(fieldAt, fieldHalf, plot), resource);
            }
        }

        // 2b. No seed carried or in store: cut wild grass for it, as a player would. Its seeds go in the pocket (or
        // to storage) and are sown on the next call.
        if (seeds.isEmpty()) {
            BlockPos grass = nearest(level, colony, anchor, radius, 1, 1,
                    (pos, state) -> wildGrass(state) && WorkSupport.mayBreak(level, colony, pos, state)
                            && !WorkSupport.builtUp(level, colony, pos, 0));
            if (grass != null) {
                if (!WorkSupport.reach(neran, grass)) {
                    return false;
                }
                WorkSupport.strike(neran, grass);
                GoodsWork.collect(level, colony, neran, grass, level.getBlockState(grass));
                ToolSupply.wear(level, colony, neran);
                WorkLedger.note(neran, WorkLedger.Task.HARVESTING, WorkLedger.Result.HARVESTED, true);
                return true;
            }
        }

        // 3. Keep up the field.
        if (owner != null) {
            if (site == null || field == null) {
                return GoodsWork.idle(level, neran, colony, anchor, radius);
            }
            Boolean kept = keepUp(level, neran, colony, field, half, cells, memory);
            if (kept != null) {
                return kept;
            }
            // Nothing to water or till this call: a stroke of fencing, if the site wants any.
            if (SiteDressing.dress(level, neran, colony, site, owner)) {
                return true;
            }
            Boolean last = GoodsWork.carryOn(level, neran, colony, true);
            if (last != null) {
                return last;
            }
            return WorkSupport.atPost(neran, field, half + 3) || WorkSupport.atPost(neran, anchor, radius);
        }
        if (field == null || WorkSupport.builtUp(level, colony, field, 0)) {
            memory.field = null;
            if (now >= memory.fieldRetryAt) {
                memory.field = searchField(level, colony, anchor, memory, now);
            }
            return GoodsWork.idle(level, neran, colony, anchor, radius);
        }
        Boolean kept = keepUp(level, neran, colony, field, WorkGeometry.FIELD_HALF, CELLS, memory);
        if (kept != null) {
            return kept;
        }
        Boolean last = GoodsWork.carryOn(level, neran, colony, true);
        if (last != null) {
            return last;
        }
        return WorkSupport.atPost(neran, field, WorkGeometry.FIELD_HALF + 3)
                || WorkSupport.atPost(neran, anchor, radius);
    }

    /**
     * Waters the field's centre when it has no water, else tills its next cell. Returns the call's result
     * when there was something to do (false while walking there), or null when the field needs nothing.
     */
    @Nullable
    private static Boolean keepUp(ServerLevel level, ColonistEntity neran, Colony colony, BlockPos field, int half,
            List<int[]> cells, WorkMemory memory) {
        if (!hydrated(level, field, half)) {
            BlockPos water = field;
            if (mayWater(level, colony, water)) {
                if (!WorkSupport.reach(neran, water)) {
                    return false;
                }
                WorkSupport.strike(neran, water);
                Construction.breakToStorage(level, colony, water, level.getBlockState(water));
                level.setBlock(water, Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
                ToolSupply.wear(level, colony, neran);
                WorkLedger.note(neran, WorkLedger.Task.TILLING, WorkLedger.Result.TILLED, false);
                return true;
            }
        }
        BlockPos till = nextTillable(level, colony, field, cells, memory);
        if (till != null) {
            if (!WorkSupport.reach(neran, till.above())) {
                return false;
            }
            if (!WorkBreak.finished(level, neran, till, level.getBlockState(till))) {
                return false;
            }
            BlockState above = level.getBlockState(till.above());
            if (!above.isAir()) {
                Construction.breakToStorage(level, colony, till.above(), above);
            }
            level.setBlock(till, Blocks.FARMLAND.defaultBlockState(), Block.UPDATE_ALL);
            ToolSupply.wear(level, colony, neran);
            WorkLedger.note(neran, WorkLedger.Task.TILLING, WorkLedger.Result.TILLED, false);
            return true;
        }
        return null;
    }

    /** The cells of a field of half-side {@code half}. */
    private static List<int[]> cellsFor(int half) {
        return half == WorkGeometry.FIELD_HALF ? CELLS
                : CELLS_BY_HALF.computeIfAbsent(half, WorkGeometry::fieldCells);
    }

    // --- harvest and sow --------------------------------------------------------

    private static boolean ripe(BlockPos pos, BlockState state) {
        // CropBlock.isMaxAge is HarvestRules.mature for a vanilla crop, and a mod crop's own rule when it
        // overrides the age check. Colony crops arrive as CropBlock through content/CropRules.
        return state.getBlock() instanceof CropBlock crop && crop.isMaxAge(state);
    }

    /**
     * Whether a crop-level cell is a resource cell of the field centred (at ground level) on {@code field}, of
     * half-side {@code half}: its outer ring (1.0.0). Never for the farm buildings' own farmland.
     */
    private static boolean resourceCell(@Nullable BlockPos field, int half, BlockPos pos) {
        return field != null && pos.getY() == field.getY() + 1
                && CropRules.resourceCell(pos.getX() - field.getX(), pos.getZ() - field.getZ(), half);
    }

    private static boolean harvest(ServerLevel level, ColonistEntity neran, Colony colony, BlockPos pos,
            boolean resourceCell, int fieldLevel, List<ColonyCrops.Active> active) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof CropBlock crop) || !crop.isMaxAge(state)
                || !WorkSupport.mayBreak(level, colony, pos, state)) {
            return false;
        }
        if (!WorkBreak.finished(level, neran, pos, state)) {
            return false;
        }
        GoodsWork.collect(level, colony, neran, pos, state);
        ToolSupply.wear(level, colony, neran);
        WorkLedger.note(neran, WorkLedger.Task.HARVESTING, WorkLedger.Result.HARVESTED, true);
        neran.workMemory().markProductive(level.getGameTime());
        if (!level.getBlockState(pos).isAir() || !WorkSupport.mayPlace(level, colony, pos)) {
            return true;
        }
        // What goes back in (1.0.0): a resource crop on its own ring, a resource crop in place of food on the
        // ring while a seed for one is stored, else the harvested food crop as before.
        ColonyCrops.Active own = ColonyCrops.byBlock(active, crop);
        List<ColonyCrops.Active> stored = own == null && resourceCell
                ? ColonyCrops.sowable(level.getServer(), colony, active, fieldLevel) : List.of();
        CropRules.Replant replant = CropRules.replant(own != null, resourceCell,
                own != null && CropRules.eligible(own.rule(), fieldLevel), !stored.isEmpty());
        switch (replant) {
            case SAME -> {
                if (own != null) {
                    // From the Neran's pocket if it carries the harvest, else from storage.
                    if (takeCarried(neran, own.seed()) || ColonyStorage.consume(level.getServer(), colony.colonyId(),
                            List.of(own.target(1)))) {
                        level.setBlock(pos, crop.getStateForAge(0), Block.UPDATE_ALL);
                    }
                    return true;
                }
                // Replant from the seed the harvest just gave: from the Neran's pocket if it carries the harvest,
                // else from storage.
                String seed = TradeRecipes.seedFor(BuiltInRegistries.BLOCK.getKey(crop).getPath());
                Item seedItem = seed == null ? null : WorkSupport.item(seed);
                if (seed != null && seedItem != null && (takeCarried(neran, seedItem)
                        || ColonyStorage.consume(level.getServer(), colony.colonyId(),
                                List.of(WorkSupport.target(seed, 1))))) {
                    level.setBlock(pos, crop.getStateForAge(0), Block.UPDATE_ALL);
                }
            }
            case RESOURCE -> {
                ColonyCrops.Active pick = stored.get(CropRules.pick(pos.getX(), pos.getZ(), stored.size()));
                if (ColonyStorage.consume(level.getServer(), colony.colonyId(), List.of(pick.target(1)))) {
                    level.setBlock(pos, pick.block().defaultBlockState(), Block.UPDATE_ALL);
                }
            }
            case NONE -> {
                // A resource crop off its ring, or one this field may no longer grow: the cell is sown later.
            }
        }
        return true;
    }

    /** Takes one {@code item} out of the Neran's carry inventory; returns whether it had one. */
    private static boolean takeCarried(ColonistEntity neran, Item item) {
        for (int i = 0; i < neran.inventory().getContainerSize(); i++) {
            ItemStack stack = neran.inventory().getItem(i);
            if (!stack.isEmpty() && stack.is(item)) {
                stack.shrink(1);
                if (stack.isEmpty()) {
                    neran.inventory().setItem(i, ItemStack.EMPTY);
                }
                neran.inventory().setChanged();
                return true;
            }
        }
        return false;
    }

    /**
     * Seed items the Farmer carries or the colony stores, whose crop exists, in {@link TradeRecipes#SEEDS} order
     * (see {@link SeedSupply}).
     */
    private static List<String> availableSeeds(MinecraftServer server, Colony colony, ColonistEntity neran) {
        List<String> kinds = new ArrayList<>();
        for (TradeRecipes.Part seed : TradeRecipes.SEEDS) {
            if (cropBlock(seed.item()) != null) {
                kinds.add(seed.item());
            }
        }
        return SeedSupply.available(kinds, kind -> carriedCount(neran, WorkSupport.item(kind)),
                kind -> WorkSupport.stored(server, colony, kind));
    }

    /** How many of {@code item} the Neran carries (0 for a null item). */
    private static int carriedCount(ColonistEntity neran, @Nullable Item item) {
        if (item == null) {
            return 0;
        }
        int count = 0;
        for (int i = 0; i < neran.inventory().getContainerSize(); i++) {
            ItemStack stack = neran.inventory().getItem(i);
            if (!stack.isEmpty() && stack.is(item)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    @Nullable
    private static Block cropBlock(String seed) {
        String crop = TradeRecipes.cropFor(seed);
        if (crop == null) {
            return null;
        }
        Identifier id = Identifier.withDefaultNamespace(crop);
        return BuiltInRegistries.BLOCK.containsKey(id) ? BuiltInRegistries.BLOCK.getValue(id) : null;
    }

    /**
     * Sows one bare cell: on a resource cell a resource crop when {@code resource} (the stored resource seeds this
     * field may take) has one, else food from {@code seeds}.
     */
    private static boolean sow(ServerLevel level, ColonistEntity neran, Colony colony, BlockPos pos,
            List<String> seeds, boolean resourceCell, List<ColonyCrops.Active> resource) {
        if (!level.getBlockState(pos).isAir() || !level.getBlockState(pos.below()).is(Blocks.FARMLAND)
                || !WorkSupport.mayPlace(level, colony, pos)) {
            return false;
        }
        if (CropRules.sowResource(resourceCell, !resource.isEmpty())) {
            ColonyCrops.Active crop = resource.get(CropRules.pick(pos.getX(), pos.getZ(), resource.size()));
            if (ColonyStorage.consume(level.getServer(), colony.colonyId(), List.of(crop.target(1)))) {
                WorkSupport.strike(neran, pos);
                level.setBlock(pos, crop.block().defaultBlockState(), Block.UPDATE_ALL);
                WorkLedger.note(neran, WorkLedger.Task.SOWING, WorkLedger.Result.SOWN, false);
                return true;
            }
        }
        if (seeds.isEmpty()) {
            return false;
        }
        String seed = seeds.get(WorkGeometry.seedIndex(pos.getX(), pos.getZ(), seeds.size()));
        Block crop = cropBlock(seed);
        Item seedItem = WorkSupport.item(seed);
        if (crop == null || seedItem == null) {
            return false;
        }
        // The pocket first (what it harvested or cut and has not walked to a box), then storage; never from nothing.
        if (!takeCarried(neran, seedItem) && !ColonyStorage.consume(level.getServer(), colony.colonyId(),
                List.of(WorkSupport.target(seed, 1)))) {
            return false;
        }
        WorkSupport.strike(neran, pos);
        level.setBlock(pos, crop.defaultBlockState(), Block.UPDATE_ALL);
        WorkLedger.note(neran, WorkLedger.Task.SOWING, WorkLedger.Result.SOWN, false);
        if (WorkSupport.carrying(neran)) {
            WorkSupport.showCarried(neran);
        } else {
            neran.updateHeldTool(); // the last carried seed went in: the hoe is back in hand
        }
        return true;
    }

    // --- the field ----------------------------------------------------------------

    /** Wild grass and ferns: where seed comes from before the colony has any. */
    private static boolean wildGrass(BlockState state) {
        return state.is(Blocks.SHORT_GRASS) || state.is(Blocks.TALL_GRASS) || state.is(Blocks.FERN)
                || state.is(Blocks.LARGE_FERN);
    }

    /** Grass, dirt or a path: ground a hoe turns to farmland. */
    private static boolean tillable(BlockState state) {
        return state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.DIRT) || state.is(Blocks.DIRT_PATH);
    }

    /** Air, or a plant that gives way (grass, flowers): what may stand on a field cell. */
    private static boolean clearAbove(BlockState state) {
        return state.isAir() || (state.canBeReplaced() && state.getFluidState().isEmpty()
                && !state.is(Construction.PROTECTED) && !state.hasBlockEntity());
    }

    /** The first field cell (crop level) matching {@code test}, or null. */
    @Nullable
    private static BlockPos scanField(ServerLevel level, Colony colony, BlockPos centre, List<int[]> cells,
            BiPredicate<BlockPos, BlockState> test) {
        for (int[] cell : cells) {
            BlockPos pos = centre.offset(cell[0], 1, cell[1]);
            if (WorkSupport.inClaim(level, colony, pos) && test.test(pos, level.getBlockState(pos))) {
                return pos;
            }
        }
        return null;
    }

    /** Whether water lies within hydration range of the field's cells (at ground level). */
    private static boolean hydrated(ServerLevel level, BlockPos centre, int half) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -half; dx <= half; dx++) {
            for (int dz = -half; dz <= half; dz++) {
                cursor.set(centre.getX() + dx, centre.getY(), centre.getZ() + dz);
                if (level.isLoaded(cursor) && level.getFluidState(cursor).is(FluidTags.WATER)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Whether a water source may go in the field's centre without spilling. */
    private static boolean mayWater(ServerLevel level, Colony colony, BlockPos pos) {
        BlockState ground = level.getBlockState(pos);
        if (!(tillable(ground) || ground.is(Blocks.FARMLAND)) || !WorkSupport.mayBreak(level, colony, pos, ground)
                || !WorkSupport.mayPlace(level, colony, pos) || WorkSupport.builtUp(level, colony, pos, 0)
                || !level.getBlockState(pos.above()).isAir()) {
            return false;
        }
        BlockState below = level.getBlockState(pos.below());
        if (below.canBeReplaced() || !below.getFluidState().isEmpty()) {
            return false;
        }
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos next = pos.relative(side);
            BlockState state = level.getBlockState(next);
            if (!WorkSupport.inClaim(level, colony, next) || state.canBeReplaced() || !state.getFluidState().isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /** The next ground cell of the field to till, sweeping on from where the last one was. */
    @Nullable
    private static BlockPos nextTillable(ServerLevel level, Colony colony, BlockPos centre, List<int[]> cells,
            WorkMemory memory) {
        int size = cells.size();
        for (int i = 0; i < size; i++) {
            int index = (memory.fieldCellCursor + i) % size;
            int[] cell = cells.get(index);
            BlockPos ground = centre.offset(cell[0], 0, cell[1]);
            if (!WorkSupport.inClaim(level, colony, ground) || !WorkSupport.inClaim(level, colony, ground.above())) {
                continue;
            }
            BlockState state = level.getBlockState(ground);
            if (!tillable(state) || !clearAbove(level.getBlockState(ground.above()))
                    || !WorkSupport.mayBreak(level, colony, ground, state)
                    || WorkSupport.occupied(level, ground) || WorkSupport.builtUp(level, colony, ground, 0)) {
                continue;
            }
            memory.fieldCellCursor = index;
            return ground;
        }
        return null;
    }

    /** Tries a few field sites; returns the centre (at ground level) of the first good one, or null. */
    @Nullable
    private static BlockPos searchField(ServerLevel level, Colony colony, BlockPos anchor, WorkMemory memory,
            long now) {
        for (int n = 0; n < SITES_PER_CALL; n++) {
            if (memory.fieldSearchCursor >= SITES.size()) {
                memory.fieldSearchCursor = 0;
                memory.fieldRetryAt = now + RETRY_TICKS;
                return null;
            }
            int[] offset = SITES.get(memory.fieldSearchCursor++);
            BlockPos centre = anchor.offset(offset[0], -1, offset[1]);
            if (goodField(level, colony, centre)) {
                memory.fieldSearchCursor = 0;
                memory.fieldCellCursor = 0;
                return centre.immutable();
            }
        }
        return null;
    }

    private static boolean goodField(ServerLevel level, Colony colony, BlockPos centre) {
        int half = WorkGeometry.FIELD_HALF;
        int workable = 0;
        for (int dx = -half; dx <= half; dx++) {
            for (int dz = -half; dz <= half; dz++) {
                BlockPos ground = centre.offset(dx, 0, dz);
                if (!WorkSupport.inClaim(level, colony, ground) || !WorkSupport.inClaim(level, colony, ground.above())) {
                    return false;
                }
                // Every other cell is enough to catch any building: none is narrower than two blocks.
                if ((dx % 2 == 0 && dz % 2 == 0) && WorkSupport.builtUp(level, colony, ground, 1)) {
                    return false;
                }
                if (dx == 0 && dz == 0) {
                    continue;
                }
                BlockState state = level.getBlockState(ground);
                if ((tillable(state) || state.is(Blocks.FARMLAND)) && clearAbove(level.getBlockState(ground.above()))
                        && !state.is(Construction.PROTECTED)) {
                    workable++;
                }
            }
        }
        return WorkGeometry.acceptField(workable, CELLS.size());
    }

    // --- shared scan ----------------------------------------------------------------

    /** The nearest position around {@code centre} matching {@code test}, scanning a bounded cube. */
    @Nullable
    static BlockPos nearest(ServerLevel level, Colony colony, BlockPos centre, int radius, int below, int above,
            BiPredicate<BlockPos, BlockState> test) {
        radius = JobSchedule.scanRadius(radius);
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                for (int dy = -below; dy <= above; dy++) {
                    cursor.set(centre.getX() + dx, centre.getY() + dy, centre.getZ() + dz);
                    if (!WorkSupport.inClaim(level, colony, cursor)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(cursor);
                    if (test.test(cursor, state)) {
                        double distance = cursor.distSqr(centre);
                        if (distance < bestDistance) {
                            bestDistance = distance;
                            best = cursor.immutable();
                        }
                    }
                }
            }
        }
        return best;
    }
}
