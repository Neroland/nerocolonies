package za.co.neroland.nerocolonies.entity.ai.profession;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.colony.ColonyWorkSites;
import za.co.neroland.nerocolonies.colony.Construction;
import za.co.neroland.nerocolonies.colony.WorkSiteWork;
import za.co.neroland.nerocolonies.colony.WorkSites;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.ProfessionDefinition;
import za.co.neroland.nerocolonies.entity.ColonistEntity;

/**
 * The Miner: digs a real quarry near its workplace. With work sites on (the default), the quarry is the
 * building's: saved, shared by every Miner who works there, reserved against other construction and paths,
 * 5, 7 or 9 blocks square as the building goes from level 1 to 3, and fenced and lit by its Miners when
 * they have nothing to dig (see {@code colony/WorkSiteWork}). Without one, the pit is the Neran's own for
 * the session. By default the dig is a shaft at the centre of that square with a short branch toward each
 * side every few layers ({@link MinePlan}), down to {@code miningDepth}, and a torch from storage on a
 * dark branch floor. {@code miningPattern=pit} keeps the older open pit: 16 deep, a layer at a time, its
 * rim a spiral stair. Only blocks in {@code nerocolonies:quarryable} (stone, ores, dirt, gravel, sand and
 * the like) are broken; never a protected block, never a block entity, never a colony building, and
 * never a cell with fluid in or beside it (the column stops there). Every drop goes to colony storage,
 * carried there on foot to a Storage Crate or Colony Depot when one stands (see {@link GoodsWork}).
 * A pit is never sited on or beside the colony's buildings or the active construction site.
 */
final class QuarryWork {

    /** What a Miner may dig. Datapack-overridable. */
    static final TagKey<Block> QUARRYABLE = TagKey.create(Registries.BLOCK,
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "quarryable"));

    private static final int SIDE = WorkGeometry.QUARRY_SIDE;
    private static final int DEPTH = WorkGeometry.QUARRY_DEPTH;
    private static final List<int[]> ORDER = WorkGeometry.quarryOrder(SIDE, DEPTH);

    /** Dig orders of work-site pits by side (7 and 9; 5 is {@link #ORDER}), built once. */
    private static final Map<Integer, List<int[]>> ORDERS = new ConcurrentHashMap<>();

    /** Shaft orders by side and depth, built once per pair. */
    private static final Map<Long, List<int[]>> SHAFTS = new ConcurrentHashMap<>();

    /** Pit centres tried, nearest the workplace first. */
    // Nearest first, the pit's edge two blocks from the workplace: the Miner digs beside its station.
    private static final List<int[]> SITES = WorkGeometry.ringOffsets(SIDE / 2 + 2, 16);

    private static final int SITES_PER_CALL = 3;
    private static final int CELLS_PER_CALL = 16;
    private static final long RETRY_TICKS = 1200L;
    private static final int MAX_STALL = 30;

    /** A Miner digs anything within this distance (squared) of where it stands. */
    private static final double DIG_REACH_SQR = 12.25D;

    private QuarryWork() {
    }

    static boolean work(ServerLevel level, ColonistEntity neran, Colony colony, ProfessionDefinition profession,
            BlockPos anchor) {
        Boolean trip = GoodsWork.carryOn(level, neran, colony, false);
        if (trip != null) {
            return trip; // walking a load to storage
        }
        Boolean mine = MineWork.work(level, neran, colony);
        if (mine != null) {
            return mine;
        }
        if (WorkSiteWork.enabled(level, colony)) {
            WorkSiteWork.Owner owner = WorkSiteWork.ownerOf(level, colony, anchor);
            if (owner != null) {
                return workSite(level, neran, colony, profession, anchor, owner);
            }
        }
        return workAlone(level, neran, colony, profession, anchor);
    }

    /**
     * The Miner at a building with a work site: the building's one quarry, saved and shared by every Miner
     * who works there. Two Miners advance the same cursor; a cell is only passed once it is dug (or cannot
     * be), so on the server thread they never both take the same block.
     */
    private static boolean workSite(ServerLevel level, ColonistEntity neran, Colony colony,
            ProfessionDefinition profession, BlockPos anchor, WorkSiteWork.Owner owner) {
        WorkMemory memory = neran.workMemory();
        long now = level.getGameTime();
        ColonyWorkSites.Site site = WorkSiteWork.siteFor(level, colony, WorkSites.QUARRY, owner);
        if (site == null) {
            site = WorkSiteWork.search(level, colony, WorkSites.QUARRY, owner, memory.siteSearch,
                    candidate -> goodSite(level, colony, WorkSiteWork.activeCorner(candidate)));
            if (site == null) {
                // No saved quarry, and no empty plot yet. Dig the volume derived from this building
                // so a colony that already exists does not stand at the post.
                return digDerived(level, neran, colony, profession, anchor, owner);
            }
        }
        WorkSiteWork.refresh(level, colony, site, owner);
        if (!site.exhausted()) {
            ColonyWorkSites store = ColonyWorkSites.get(level.getServer());
            BlockPos quarry = WorkSiteWork.activeCorner(site);
            int side = site.activeSide();
            List<int[]> order = orderFor(side);
            if (resumeShaft(level, colony, quarry, order, site.cursor())
                    || rewindShaft(level, colony, quarry, order, site.cursor())) {
                site.setCursor(0);
                store.touch();
            }
            int start = site.cursor();
            for (int n = 0; n < CELLS_PER_CALL && site.cursor() < order.size(); n++) {
                int[] cell = order.get(site.cursor());
                BlockPos pos = quarry.offset(cell[0], -cell[1], cell[2]);
                BlockState state = level.getBlockState(pos);
                if (!diggable(level, colony, pos, state)) {
                    site.setCursor(site.cursor() + 1);
                    continue;
                }
                if (neran.blockPosition().distSqr(pos) > DIG_REACH_SQR) {
                    if (++memory.stall > MAX_STALL) {
                        memory.stall = 0;
                        site.setCursor(site.cursor() + 1); // cannot get at it; leave it standing
                        store.touch();
                        return false;
                    }
                    if (site.cursor() != start) {
                        store.touch();
                    }
                    WorkSupport.reach(neran, feet(quarry, side, cell), 0.0D);
                    return false;
                }
                memory.stall = 0;
                if (!WorkBreak.finished(level, neran, pos, state)) {
                    return false; // cracks are showing; the block comes out on a later stroke
                }
                GoodsWork.collect(level, colony, neran, pos, state);
                ToolSupply.wear(level, colony, neran);
                maybeLight(level, colony, neran, pos, cell[0], cell[2], side);
                WorkLedger.note(neran, WorkLedger.Task.MINING, WorkLedger.Result.DUG, true);
                site.setCursor(site.cursor() + 1);
                store.touch();
                memory.markProductive(now);
                return true;
            }
            if (site.cursor() != start) {
                store.touch();
            }
            if (site.cursor() >= order.size() && site.level() >= site.maxLevel()) {
                site.setExhausted(true); // dug out: the Miner stands its post, the colony tick carries on
                store.touch();
            }
        }
        // Nothing to dig this call: a stroke of fencing, if the site wants any.
        if (SiteDressing.dress(level, neran, colony, site, owner)) {
            return true;
        }
        return GoodsWork.idle(level, neran, colony, anchor, profession.workRadius());
    }

    /** The dig order of a pit or shaft of {@code side}. */
    private static List<int[]> orderFor(int side) {
        if (NeroColoniesConfig.shaftMining()) {
            int depth = NeroColoniesConfig.miningDepth();
            long key = ((long) side << 32) ^ (depth & 0xffffffffL);
            return SHAFTS.computeIfAbsent(key, ignored -> MinePlan.shaftOrder(side, depth));
        }
        return side == SIDE ? ORDER : ORDERS.computeIfAbsent(side, key -> WorkGeometry.quarryOrder(key, DEPTH));
    }

    /**
     * A cursor left over from an open pit must not be read as a shaft index. When the shaft mouth is
     * still solid, the mine has not been started and the cursor goes back to the top.
     */
    private static boolean resumeShaft(ServerLevel level, Colony colony, BlockPos quarry, List<int[]> order,
            int cursor) {
        if (!NeroColoniesConfig.shaftMining() || cursor <= 0 || order.isEmpty()) {
            return false;
        }
        int[] mouth = order.get(0);
        BlockPos pos = quarry.offset(mouth[0], -mouth[1], mouth[2]);
        return diggable(level, colony, pos, level.getBlockState(pos));
    }

    /**
     * A cursor past the end of a shaft (an open pit's index) starts again when any shaft cell is still
     * stone. A shaft that is already dug out stays finished.
     */
    private static boolean rewindShaft(ServerLevel level, Colony colony, BlockPos quarry, List<int[]> order,
            int cursor) {
        if (!NeroColoniesConfig.shaftMining() || cursor < order.size()) {
            return false;
        }
        for (int[] cell : order) {
            BlockPos pos = quarry.offset(cell[0], -cell[1], cell[2]);
            if (diggable(level, colony, pos, level.getBlockState(pos))) {
                return true;
            }
        }
        return false;
    }

    /** Where the Miner stands to dig {@code cell}: above the block in a pit, beside it in a shaft. */
    private static BlockPos feet(BlockPos quarry, int side, int[] cell) {
        if (!NeroColoniesConfig.shaftMining()) {
            return quarry.offset(cell[0], -cell[1], cell[2]).above();
        }
        int[] stand = MinePlan.stand(cell[0], cell[1], cell[2], side);
        return quarry.offset(stand[0], -stand[1], stand[2]);
    }

    /** A torch on a dark branch floor, taken from colony storage, and only inside the mine. */
    private static void maybeLight(ServerLevel level, Colony colony, ColonistEntity neran, BlockPos dug,
            int dx, int dz, int side) {
        if (!NeroColoniesConfig.shaftMining() || !NeroColoniesConfig.MINE_LIGHTING.get()
                || !MinePlan.lightHere(dx, dz, side)) {
            return;
        }
        if (!level.getBlockState(dug).isAir()) {
            return;
        }
        BlockState torch = Blocks.TORCH.defaultBlockState();
        if (!torch.canSurvive(level, dug) || !WorkSupport.mayPlace(level, colony, dug)) {
            return;
        }
        if (!MinePlan.wantsTorch(level.getBrightness(LightLayer.BLOCK, dug))) {
            return;
        }
        if (WorkSupport.stored(level.getServer(), colony, "torch") <= 0) {
            return;
        }
        if (!ColonyStorage.consume(level.getServer(), colony.colonyId(),
                List.of(WorkSupport.target("torch", 1)))) {
            return;
        }
        level.setBlock(dug, torch, Block.UPDATE_ALL);
        WorkLedger.note(neran, WorkLedger.Task.LIGHTING, WorkLedger.Result.LIT, false);
    }

    /**
     * Digs the shaft derived from the building's saved corner, footprint and level. Used when the colony
     * has the building but no quarry recorded yet, which is every colony saved before work sites and any
     * colony whose claim is already too full for a searched plot.
     */
    private static boolean digDerived(ServerLevel level, ColonistEntity neran, Colony colony,
            ProfessionDefinition profession, BlockPos anchor, WorkSiteWork.Owner owner) {
        var structure = owner.structure();
        var area = owner.area();
        BlockPos ground = area.origin();
        int floor = structure.origin().getY();
        BlockPos corner = WorkArea.mineCorner(ground.getX(), floor, ground.getZ(),
                area.sizeX(), area.sizeZ(), owner.level());
        int side = WorkArea.mineSide(owner.level());
        WorkMemory memory = neran.workMemory();
        if (memory.finishedQuarries.contains(corner)) {
            return GoodsWork.idle(level, neran, colony, anchor, profession.workRadius());
        }
        if (memory.quarry == null || !memory.quarry.equals(corner)) {
            memory.quarry = corner;
            memory.quarryCursor = 0;
            memory.stall = 0;
        }
        return digCorner(level, neran, colony, profession, anchor, memory, corner, side);
    }

    /**
     * The Miner without a work site (the feature off, the gallery sandbox, or a workplace that is not in a
     * building): its own pit for the session, remembered only in its {@link WorkMemory}, as before 1.0.0.
     */
    private static boolean workAlone(ServerLevel level, ColonistEntity neran, Colony colony,
            ProfessionDefinition profession, BlockPos anchor) {
        WorkMemory memory = neran.workMemory();
        long now = level.getGameTime();
        BlockPos quarry = memory.quarry;
        if (quarry == null) {
            if (now >= memory.quarryRetryAt) {
                memory.quarry = searchSite(level, colony, anchor, memory, now);
                memory.quarryCursor = 0;
            }
            if (memory.quarry == null && ColonyLife.isSandbox(level.getServer(), colony.colonyId())) {
                return mineFace(level, neran, colony, profession, anchor); // the gallery's ore face
            }
            return GoodsWork.idle(level, neran, colony, anchor, profession.workRadius());
        }
        return digCorner(level, neran, colony, profession, anchor, memory, quarry, SIDE);
    }

    /** Digs {@code quarry} (its north-west corner) at {@code side}, one cracking stroke at a time. */
    private static boolean digCorner(ServerLevel level, ColonistEntity neran, Colony colony,
            ProfessionDefinition profession, BlockPos anchor, WorkMemory memory, BlockPos quarry, int side) {
        long now = level.getGameTime();
        List<int[]> order = orderFor(side);
        if (resumeShaft(level, colony, quarry, order, memory.quarryCursor)
                || rewindShaft(level, colony, quarry, order, memory.quarryCursor)) {
            memory.quarryCursor = 0;
        }
        for (int n = 0; n < CELLS_PER_CALL && memory.quarryCursor < order.size(); n++) {
            int[] cell = order.get(memory.quarryCursor);
            BlockPos pos = quarry.offset(cell[0], -cell[1], cell[2]);
            BlockState state = level.getBlockState(pos);
            if (!diggable(level, colony, pos, state)) {
                memory.quarryCursor++;
                continue;
            }
            if (neran.blockPosition().distSqr(pos) > DIG_REACH_SQR) {
                if (++memory.stall > MAX_STALL) {
                    memory.stall = 0;
                    memory.quarryCursor++; // cannot get at it; leave it standing
                    return false;
                }
                WorkSupport.reach(neran, feet(quarry, side, cell), 0.0D);
                return false;
            }
            memory.stall = 0;
            if (!WorkBreak.finished(level, neran, pos, state)) {
                return false;
            }
            GoodsWork.collect(level, colony, neran, pos, state);
            ToolSupply.wear(level, colony, neran);
            maybeLight(level, colony, neran, pos, cell[0], cell[2], side);
            WorkLedger.note(neran, WorkLedger.Task.MINING, WorkLedger.Result.DUG, true);
            memory.quarryCursor++;
            memory.markProductive(now);
            return true;
        }
        if (memory.quarryCursor >= order.size()) {
            memory.finishedQuarries.add(quarry);
            memory.quarry = null;
            memory.quarryCursor = 0;
        }
        return GoodsWork.idle(level, neran, colony, anchor, profession.workRadius());
    }

    /** Gallery only: dig the nearest quarryable block standing at or just above the workplace. */
    private static boolean mineFace(ServerLevel level, ColonistEntity neran, Colony colony,
            ProfessionDefinition profession, BlockPos anchor) {
        BlockPos face = FieldWork.nearest(level, colony, anchor, profession.workRadius(), 0, 2,
                (pos, state) -> diggable(level, colony, pos, state));
        if (face == null) {
            return GoodsWork.idle(level, neran, colony, anchor, profession.workRadius());
        }
        if (!WorkSupport.reach(neran, face, DIG_REACH_SQR)) {
            return false;
        }
        BlockState faceState = level.getBlockState(face);
        if (!WorkBreak.finished(level, neran, face, faceState)) {
            return false;
        }
        Construction.breakToStorage(level, colony, face, faceState);
        ToolSupply.wear(level, colony, neran);
        WorkLedger.note(neran, WorkLedger.Task.MINING, WorkLedger.Result.DUG, true);
        neran.workMemory().markProductive(level.getGameTime());
        return true;
    }

    private static boolean diggable(ServerLevel level, Colony colony, BlockPos pos, BlockState state) {
        return !state.isAir() && state.is(QUARRYABLE) && WorkSupport.mayBreak(level, colony, pos, state)
                && !WorkSupport.nearFluid(level, pos) && !WorkSupport.builtUp(level, colony, pos, 0)
                && !za.co.neroland.nerocolonies.colony.mine.MineSites.touches(level.getServer(), colony.colonyId(),
                        pos);
    }

    @Nullable
    private static BlockPos searchSite(ServerLevel level, Colony colony, BlockPos anchor, WorkMemory memory,
            long now) {
        for (int n = 0; n < SITES_PER_CALL; n++) {
            if (memory.quarrySearchCursor >= SITES.size()) {
                memory.quarrySearchCursor = 0;
                memory.quarryRetryAt = now + RETRY_TICKS;
                return null;
            }
            int[] offset = SITES.get(memory.quarrySearchCursor++);
            BlockPos corner = anchor.offset(offset[0] - SIDE / 2, -1, offset[1] - SIDE / 2);
            if (!memory.finishedQuarries.contains(corner) && goodSite(level, colony, corner)) {
                memory.quarrySearchCursor = 0;
                return corner.immutable();
            }
        }
        return null;
    }

    private static boolean goodSite(ServerLevel level, Colony colony, BlockPos corner) {
        int workable = 0;
        int depth = NeroColoniesConfig.shaftMining() ? NeroColoniesConfig.miningDepth() : DEPTH;
        for (int dx = -1; dx <= SIDE; dx++) {
            for (int dz = -1; dz <= SIDE; dz++) {
                BlockPos top = corner.offset(dx, 0, dz);
                if (!WorkSupport.inClaim(level, colony, top)
                        || !WorkSupport.inClaim(level, colony, top.below(depth))) {
                    return false;
                }
                boolean inside = dx >= 0 && dz >= 0 && dx < SIDE && dz < SIDE;
                if (!inside) {
                    continue;
                }
                if (WorkSupport.builtUp(level, colony, top, 2) || !level.getFluidState(top).isEmpty()) {
                    return false;
                }
                BlockState state = level.getBlockState(top);
                if (Construction.offLimits(state) || state.hasBlockEntity()) {
                    return false;
                }
                if (state.is(QUARRYABLE)) {
                    workable++;
                }
            }
        }
        return WorkGeometry.acceptField(workable, SIDE * SIDE);
    }
}
