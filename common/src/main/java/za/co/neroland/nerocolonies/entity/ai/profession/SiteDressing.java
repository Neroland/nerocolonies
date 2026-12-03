package za.co.neroland.nerocolonies.entity.ai.profession;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyRepairs;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.colony.ColonyWorkSites;
import za.co.neroland.nerocolonies.colony.Construction;
import za.co.neroland.nerocolonies.colony.WorkSiteWork;
import za.co.neroland.nerocolonies.colony.WorkSites;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.ItemTarget;
import za.co.neroland.nerocolonies.entity.ColonistEntity;

/**
 * Fencing and lighting a work site, by its own workers, as real work: one post or one light per call,
 * walked to and placed by hand.
 *
 * <p>Low priority by rule: a Miner or Farmer only dresses its site on a call in which it found nothing to
 * dig, harvest, sow or till, so it never holds up production. Dressing is not productive work (nothing
 * goes into storage), so it never counts towards {@code WorkAccounting}.
 *
 * <p>The ring around the active area gets the colony style's look of {@code minecraft:spruce_fence}. On a
 * quarry or field one cell (the way in, see {@code colony/WorkSites}) is left open; on a pen it gets a
 * closed fence gate (see {@code WorkSiteWork.gateBlock}), so the ring is whole. Each corner post gets a {@code minecraft:lantern} when storage has one, else a {@code minecraft:torch}.
 * Every block placed takes one matching item from colony storage; with none in store that cell waits.
 * Placement keeps the land rules: in the claim, into air or clearable vegetation only (which goes to
 * storage first), on solid ground, never replacing anything else and never where a living entity stands.
 *
 * <p>A ring that loses a post or a corner light is dressed again: a pen at once (it must be whole), a working
 * quarry or field when its worker's check, at most once a colony cycle, finds a missing post or light that
 * could be set from store (self-repair, since 0.17.0). A dug-out quarry is never dressed again.
 *
 * <p>A pen that has grown keeps its old ring until the new one is whole; then the old ring (gate and
 * lights included) goes back to storage in one stroke.
 */
final class SiteDressing {

    /** Dressing steps looked at per call (already done or impossible steps are passed over). */
    private static final int STEPS_PER_CALL = 8;

    /** Calls a step may wait on a living entity standing in its cell before it is passed over. */
    private static final int MAX_DRESS_STALL = 10;

    private SiteDressing() {
    }

    private enum Step {
        /** Done already, or cannot be done here: move on. */
        NEXT,
        /** Not now (walking there, nothing in store, somebody in the way): stay on this step. */
        WAIT,
        /** A block was placed (or taken back): this call's work. */
        PLACED
    }

    /** One piece of fencing work. Returns whether a block was placed or taken back. */
    static boolean dress(ServerLevel level, ColonistEntity neran, Colony colony, ColonyWorkSites.Site site,
            WorkSiteWork.Owner owner) {
        if (!NeroColoniesConfig.WORK_SITE_DRESSING.get()) {
            return false;
        }
        MinecraftServer server = level.getServer();
        Block fence = WorkSiteWork.fenceBlock(server, colony.colonyId());
        Block gateBlock = WorkSiteWork.gateBlock(server, colony.colonyId());

        // The way in stays open: a colony fence standing in it (a ring laid before the building moved)
        // goes back to storage.
        int[] gate = WorkSiteWork.gateColumn(site, owner);
        BlockPos stray = WorkSiteWork.fenceAt(level, site, gate[0], gate[1], fence);
        if (stray != null) {
            BlockState state = level.getBlockState(stray);
            if (WorkSupport.mayBreak(level, colony, stray, state)) {
                if (!WorkSupport.reach(neran, stray)) {
                    return false;
                }
                WorkSupport.strike(neran, stray);
                BlockState light = level.getBlockState(stray.above());
                if (WorkSiteWork.isLight(light)) {
                    Construction.breakToStorage(level, colony, stray.above(), light);
                }
                Construction.breakToStorage(level, colony, stray, state);
                return true;
            }
        }

        List<WorkSiteWork.Dress> order = WorkSiteWork.dressOrder(site, owner);
        ColonyWorkSites store = ColonyWorkSites.get(server);
        if (WorkSites.gated(site.kind()) && site.dressed() >= order.size()
                && !WorkSiteWork.ringWhole(level, colony, site)) {
            // A pen must be whole: a post or the gate went missing (or was passed over), so go round again.
            site.setDressed(0);
            store.touch();
        } else if (!WorkSites.gated(site.kind()) && !site.exhausted() && site.dressed() >= order.size()
                && ColonyRepairs.ringCheckDue(level, colony, site.reserve().origin().asLong())
                && ringDamaged(level, colony, site, order, fence)) {
            // Self-repair (0.17.0): a post or a corner light of a working quarry or field went missing.
            site.setDressed(0);
            store.touch();
        }
        for (int n = 0; n < STEPS_PER_CALL && site.dressed() < order.size(); n++) {
            WorkSiteWork.Dress dress = order.get(site.dressed());
            Step step = dress.light() ? light(level, neran, colony, site, dress, fence)
                    : dress.gate() ? gate(level, neran, colony, site, dress, gateBlock)
                    : post(level, neran, colony, site, dress, fence);
            if (step == Step.WAIT) {
                return false;
            }
            neran.workMemory().dressStall = 0;
            site.setDressed(site.dressed() + 1);
            store.touch();
            if (step == Step.PLACED) {
                return true;
            }
        }
        // A grown pen: once the wider ring is whole, the old one goes back to storage.
        if (site.dressed() >= order.size() && site.retiring() > 0) {
            return WorkSiteWork.takeBackRetired(level, colony, site);
        }
        return false;
    }

    /**
     * Whether a dressed quarry or field ring has lost a post or a corner light that could be set again now
     * (the cell takes one and its item is in store). Read-only; at most once a colony cycle per site.
     */
    private static boolean ringDamaged(ServerLevel level, Colony colony, ColonyWorkSites.Site site,
            List<WorkSiteWork.Dress> order, Block fence) {
        MinecraftServer server = level.getServer();
        ItemTarget fenceItem = WorkSiteWork.itemFor(fence);
        boolean fences = fenceItem != null && ColonyStorage.count(server, colony.colonyId(), fenceItem) >= 1;
        boolean lights = WorkSupport.stored(server, colony, "lantern") > 0
                || WorkSupport.stored(server, colony, "torch") > 0;
        for (WorkSiteWork.Dress dress : order) {
            if (dress.gate() || !level.isLoaded(new BlockPos(dress.x(), site.reserve().origin().getY(), dress.z()))) {
                continue;
            }
            BlockPos post = WorkSiteWork.fenceAt(level, site, dress.x(), dress.z(), fence);
            if (dress.light()) {
                if (lights && post != null && level.getBlockState(post.above()).isAir()
                        && WorkSupport.mayPlace(level, colony, post.above())) {
                    return true;
                }
                continue;
            }
            if (fences && post == null) {
                BlockPos spot = WorkSiteWork.fenceSpot(level, colony, site, dress.x(), dress.z());
                if (spot != null && WorkSupport.mayPlace(level, colony, spot)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** A pen's gate in its way-in column, closed. */
    private static Step gate(ServerLevel level, ColonistEntity neran, Colony colony, ColonyWorkSites.Site site,
            WorkSiteWork.Dress dress, Block gate) {
        if (WorkSiteWork.gateAt(level, site, dress.x(), dress.z(), gate) != null) {
            return Step.NEXT;
        }
        if (!level.isLoaded(new BlockPos(dress.x(), site.reserve().origin().getY(), dress.z()))) {
            return Step.WAIT;
        }
        BlockPos spot = WorkSiteWork.fenceSpot(level, colony, site, dress.x(), dress.z());
        if (spot == null || !WorkSupport.mayPlace(level, colony, spot)) {
            return blocked(neran, spot != null && WorkSupport.occupied(level, spot));
        }
        ItemTarget item = WorkSiteWork.itemFor(gate);
        if (item == null) {
            return Step.NEXT;
        }
        if (ColonyStorage.count(level.getServer(), colony.colonyId(), item) < 1) {
            return Step.WAIT; // no gate in store: the pen waits for one
        }
        if (!WorkSupport.reach(neran, standOff(site, spot))) {
            return Step.WAIT;
        }
        if (WorkSupport.occupied(level, spot)) {
            return blocked(neran, true);
        }
        if (!ColonyStorage.consume(level.getServer(), colony.colonyId(), List.of(item))) {
            return Step.WAIT;
        }
        BlockState existing = level.getBlockState(spot);
        if (!existing.isAir()) {
            Construction.breakToStorage(level, colony, spot, existing); // clearable vegetation
        }
        WorkSupport.strike(neran, spot);
        BlockState closed = WorkSiteWork.closedGate(gate, site, dress.x(), dress.z());
        BlockState joined = Block.updateFromNeighbourShapes(closed, level, spot);
        level.setBlock(spot, joined, Block.UPDATE_ALL);
        return Step.PLACED;
    }

    /** A fence post in a ring column. */
    private static Step post(ServerLevel level, ColonistEntity neran, Colony colony, ColonyWorkSites.Site site,
            WorkSiteWork.Dress dress, Block fence) {
        if (WorkSiteWork.fenceAt(level, site, dress.x(), dress.z(), fence) != null) {
            return Step.NEXT;
        }
        if (!level.isLoaded(new BlockPos(dress.x(), site.reserve().origin().getY(), dress.z()))) {
            return Step.WAIT; // the chunk is away; nothing is loaded for a fence
        }
        BlockPos spot = WorkSiteWork.fenceSpot(level, colony, site, dress.x(), dress.z());
        if (spot == null || !WorkSupport.mayPlace(level, colony, spot)) {
            return blocked(neran, spot != null && WorkSupport.occupied(level, spot));
        }
        ItemTarget item = WorkSiteWork.itemFor(fence);
        if (item == null) {
            return Step.NEXT;
        }
        if (ColonyStorage.count(level.getServer(), colony.colonyId(), item) < 1) {
            return Step.WAIT; // no fence in store: this cell waits
        }
        if (!WorkSupport.reach(neran, standOff(site, spot))) {
            return Step.WAIT;
        }
        if (WorkSupport.occupied(level, spot)) {
            return blocked(neran, true);
        }
        if (!ColonyStorage.consume(level.getServer(), colony.colonyId(), List.of(item))) {
            return Step.WAIT;
        }
        BlockState existing = level.getBlockState(spot);
        if (!existing.isAir()) {
            Construction.breakToStorage(level, colony, spot, existing); // clearable vegetation
        }
        WorkSupport.strike(neran, spot);
        BlockState joined = Block.updateFromNeighbourShapes(fence.defaultBlockState(), level, spot);
        level.setBlock(spot, joined, Block.UPDATE_ALL);
        return Step.PLACED;
    }

    /** The light on a corner post: a lantern if storage has one, else a torch. */
    private static Step light(ServerLevel level, ColonistEntity neran, Colony colony, ColonyWorkSites.Site site,
            WorkSiteWork.Dress dress, Block fence) {
        BlockPos post = WorkSiteWork.fenceAt(level, site, dress.x(), dress.z(), fence);
        if (post == null) {
            return Step.NEXT; // no post here (it could not be set): no light either
        }
        BlockPos top = post.above();
        BlockState state = level.getBlockState(top);
        if (WorkSiteWork.isLight(state)) {
            return Step.NEXT;
        }
        if (!state.isAir() || !WorkSupport.mayPlace(level, colony, top)) {
            return blocked(neran, WorkSupport.occupied(level, top));
        }
        MinecraftServer server = level.getServer();
        BlockState lantern = Blocks.LANTERN.defaultBlockState();
        BlockState torch = Blocks.TORCH.defaultBlockState();
        boolean lanterns = WorkSupport.stored(server, colony, "lantern") > 0 && lantern.canSurvive(level, top);
        boolean torches = WorkSupport.stored(server, colony, "torch") > 0 && torch.canSurvive(level, top);
        if (!lanterns && !torches) {
            boolean anyStored = WorkSupport.stored(server, colony, "lantern") > 0
                    || WorkSupport.stored(server, colony, "torch") > 0;
            return anyStored ? Step.NEXT : Step.WAIT; // in store but will not stand here: pass over it
        }
        if (!WorkSupport.reach(neran, standOff(site, post))) {
            return Step.WAIT;
        }
        String path = lanterns ? "lantern" : "torch";
        if (!ColonyStorage.consume(server, colony.colonyId(), List.of(WorkSupport.target(path, 1)))) {
            return Step.WAIT;
        }
        WorkSupport.strike(neran, top);
        level.setBlock(top, lanterns ? lantern : torch, Block.UPDATE_ALL);
        return Step.PLACED;
    }

    /**
     * Where to stand to work on a ring cell: the cell beside it, away from the site's middle, so the worker
     * neither stands in the cell it fills nor steps into the pit.
     */
    private static BlockPos standOff(ColonyWorkSites.Site site, BlockPos cell) {
        BlockPos origin = site.reserve().origin();
        int dx = cell.getX() - (origin.getX() + site.reserve().sizeX() / 2);
        int dz = cell.getZ() - (origin.getZ() + site.reserve().sizeZ() / 2);
        if (Math.abs(dx) >= Math.abs(dz)) {
            return cell.offset(Integer.signum(dx), 0, 0);
        }
        return cell.offset(0, 0, Integer.signum(dz));
    }

    /** Somebody stands in the cell: wait a while for them to move, then pass over it. Anything else: pass over. */
    private static Step blocked(ColonistEntity neran, boolean occupied) {
        if (occupied && ++neran.workMemory().dressStall <= MAX_DRESS_STALL) {
            return Step.WAIT;
        }
        return Step.NEXT;
    }
}
