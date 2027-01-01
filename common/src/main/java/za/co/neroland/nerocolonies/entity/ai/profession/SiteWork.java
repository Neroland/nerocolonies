package za.co.neroland.nerocolonies.entity.ai.profession;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyConstruction;
import za.co.neroland.nerocolonies.colony.ColonyStyles;
import za.co.neroland.nerocolonies.colony.Construction;
import za.co.neroland.nerocolonies.colony.MakeRoom;
import za.co.neroland.nerocolonies.colony.PathWork;
import za.co.neroland.nerocolonies.colony.streets.StreetWork;
import za.co.neroland.nerocolonies.colony.walls.WallWork;
import za.co.neroland.nerocolonies.content.Blueprint;
import za.co.neroland.nerocolonies.content.ProfessionDefinition;
import za.co.neroland.nerocolonies.entity.ColonistEntity;

/**
 * The Builder: the colony sends every Builder to the active site's access spot (see
 * {@code Construction}), where each one within eight blocks speeds the build. At the site it works
 * the cell being laid next: it moves along the site's edge towards that cell, never further than
 * {@value #STAY} blocks from the access spot so it keeps counting, faces it and works it. The blocks
 * themselves are laid by the Nerans working the site, one per stroke from the build's banked credit
 * ({@link Construction#placeByHand}); with nobody on site the colony's construction cycle lays them.
 *
 * <p>With nothing under construction a Builder first repairs damaged blocks of the colony's buildings
 * ({@link RepairWork}, since 1.0.0), then lays the colony's paths, one cell per stroke
 * ({@link PathWork#layByHand}); the colony cycle lays them only when no Builder did.
 */
final class SiteWork {

    /** How far from the access spot a Builder may step to follow the work. */
    private static final int STAY = 5;

    /** How close a Neran must be to the cell to lay it. */
    private static final double HAND_REACH_SQR = 64.0D;

    /** How close a Neran must stand to a path cell to lay it. */
    private static final double PATH_REACH_SQR = 9.0D;

    /** How close a Neran must stand to lay a block of a street, and how long it tries to get there (ticks). */
    private static final double STREET_REACH_SQR = 16.0D;
    private static final long STREET_PATIENCE = 400L;
    /** How far beside and above or below itself a Builder lays a wall block. */
    private static final double WALL_REACH_SQR = 24.0D;
    private static final int WALL_HEIGHT = 10;

    private SiteWork() {
    }

    static boolean work(ServerLevel level, ColonistEntity neran, Colony colony, ProfessionDefinition profession,
            BlockPos anchor) {
        BlockPos cell = nextCell(level, colony, neran.workMemory(), anchor);
        if (cell == null) {
            // Nothing under construction: repair the colony's buildings, then lay its paths.
            if (RepairWork.work(level, neran, colony)) {
                return true;
            }
            BlockPos path = PathWork.nextCell(level, colony);
            if (path == null) {
                BlockPos street = StreetWork.next(level, colony);
                if (street != null) {
                    return layStreet(level, neran, colony, street);
                }
                BlockPos wall = WallWork.next(level, colony);
                if (wall != null) {
                    return layWall(level, neran, colony, wall);
                }
                return WorkSupport.atPost(neran, anchor, profession.workRadius());
            }
            return layPath(level, neran, colony, path);
        }
        BlockPos stand = standNear(level, colony, anchor, cell);
        if (!WorkSupport.reach(neran, stand, 2.0D)) {
            return false;
        }
        WorkSupport.strike(neran, cell);
        if (neran.blockPosition().distSqr(cell) <= HAND_REACH_SQR
                && Construction.placeByHand(level, colony, anchor)) {
            ToolSupply.wear(level, colony, neran);
            WorkLedger.note(neran, WorkLedger.Task.BUILDING, WorkLedger.Result.PLACED, true);
        }
        return true;
    }

    /**
     * Walks to a path cell (the ground block) and, once beside it, lays it. Laying counts as productive
     * work, so the colony tick does not also pay this Builder its rolled outputs, and the colony cycle
     * leaves the path to the Builders while they lay it.
     */
    private static boolean layPath(ServerLevel level, ColonistEntity neran, Colony colony, BlockPos cell) {
        if (!WorkSupport.reach(neran, cell.above(), PATH_REACH_SQR)) {
            return false;
        }
        stay(level, neran);
        WorkSupport.strike(neran, cell);
        if (PathWork.layByHand(level, colony, cell)) {
            ToolSupply.wear(level, colony, neran);
            WorkLedger.note(neran, WorkLedger.Task.BUILDING, WorkLedger.Result.PLACED, true);
            neran.workMemory().markProductive(level.getGameTime());
        }
        return true;
    }

    /**
     * Walks to the next block of the colony's streets, bridges or tram line and lays it (since 2.0.0). One a
     * Neran can't reach is left to the colony cycle.
     */
    private static boolean layStreet(ServerLevel level, ColonistEntity neran, Colony colony, BlockPos cell) {
        WorkMemory memory = neran.workMemory();
        long now = level.getGameTime();
        if (!cell.equals(memory.street)) {
            memory.street = cell;
            memory.streetSince = now;
        }
        if (!WorkSupport.reach(neran, cell.above(), STREET_REACH_SQR)) {
            if (now - memory.streetSince > STREET_PATIENCE) {
                memory.street = null;
                StreetWork.leave(colony, cell);
            }
            return false;
        }
        if (neran.getBoundingBox().intersects(new AABB(cell)) && now - memory.streetSince <= STREET_PATIENCE) {
            MakeRoom.stepAside(level, neran, cell, null); // never from inside the cell
            memory.setTarget(cell.above(), now);
            return true;
        }
        stay(level, neran);
        WorkSupport.strike(neran, cell);
        if (StreetWork.layByHand(level, colony, cell)) {
            ToolSupply.wear(level, colony, neran);
            WorkLedger.note(neran, WorkLedger.Task.BUILDING, WorkLedger.Result.PLACED, true);
            memory.markProductive(now);
        }
        return true;
    }

    /**
     * Walks below the next block of the colony's wall and lays it or takes it down (since 2.0.0). One a Neran can't
     * reach is left to the colony cycle.
     */
    private static boolean layWall(ServerLevel level, ColonistEntity neran, Colony colony, BlockPos cell) {
        WorkMemory memory = neran.workMemory();
        long now = level.getGameTime();
        if (!cell.equals(memory.wall)) {
            memory.wall = cell;
            memory.wallSince = now;
        }
        double dx = neran.getX() - (cell.getX() + 0.5D);
        double dz = neran.getZ() - (cell.getZ() + 0.5D);
        if (dx * dx + dz * dz > WALL_REACH_SQR || Math.abs(cell.getY() - neran.getBlockY()) > WALL_HEIGHT) {
            if (now - memory.wallSince > STREET_PATIENCE) {
                memory.wall = null;
                WallWork.leave(colony, cell);
                return false;
            }
            BlockPos foot = WallWork.foot(level, colony, cell, neran.blockPosition());
            WorkSupport.reach(neran, foot, 2.0D);
            return true;
        }
        if (neran.getBoundingBox().intersects(new AABB(cell)) && now - memory.wallSince <= STREET_PATIENCE) {
            MakeRoom.stepAside(level, neran, cell, null);
            memory.setTarget(cell, now);
            return true;
        }
        stay(level, neran);
        WorkSupport.strike(neran, cell);
        if (WallWork.layByHand(level, colony, cell)) {
            ToolSupply.wear(level, colony, neran);
            WorkLedger.note(neran, WorkLedger.Task.BUILDING, WorkLedger.Result.PLACED, true);
            memory.markProductive(now);
        }
        return true;
    }

    /** Work far from the workplace goes on where the Neran stands: without this it would be called back. */
    private static void stay(ServerLevel level, ColonistEntity neran) {
        neran.workMemory().setTarget(neran.blockPosition(), level.getGameTime());
    }

    /** The world position of the next cell the build at this Neran's post will lay, or null. */
    @Nullable
    private static BlockPos nextCell(ServerLevel level, Colony colony, WorkMemory memory, BlockPos anchor) {
        MinecraftServer server = level.getServer();
        ColonyConstruction.Plan.Build plan = Construction.buildFor(server, colony.colonyId(), anchor);
        if (plan == null || Construction.waiting(colony.colonyId(), plan)) {
            return null; // nothing to lay now: repairs and paths come first
        }
        Blueprint blueprint = ColonyStyles.look(server, plan.active(), plan.activeStyle());
        if (blueprint == null) {
            return null;
        }
        if (!plan.active().equals(memory.orderOf) || memory.order == null || memory.order.size() != plan.total()) {
            memory.order = List.copyOf(blueprint.buildOrder());
            memory.orderOf = plan.active();
        }
        List<BlockPos> order = memory.order;
        int cursor = plan.cursor();
        if (cursor < 0 || cursor >= order.size()) {
            return null;
        }
        return plan.origin().offset(blueprint.rotate(order.get(cursor), plan.rotation()));
    }

    /** A standable cell on the way from the access spot to the cell, at most {@value #STAY} out. */
    private static BlockPos standNear(ServerLevel level, Colony colony, BlockPos anchor, BlockPos cell) {
        double dx = cell.getX() - anchor.getX();
        double dz = cell.getZ() - anchor.getZ();
        double length = Math.sqrt(dx * dx + dz * dz);
        for (int step = Math.min(STAY, (int) Math.floor(length)); step > 0; step--) {
            BlockPos candidate = BlockPos.containing(anchor.getX() + 0.5D + dx / length * step, anchor.getY(),
                    anchor.getZ() + 0.5D + dz / length * step);
            if (WorkSupport.inClaim(level, colony, candidate) && WorkSupport.standable(level, candidate)
                    && !Construction.insideActiveSite(level.getServer(), colony.colonyId(), candidate)) {
                return candidate;
            }
        }
        return anchor;
    }
}
