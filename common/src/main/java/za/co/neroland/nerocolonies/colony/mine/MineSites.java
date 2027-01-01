package za.co.neroland.nerocolonies.colony.mine;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

import za.co.neroland.nerocolonies.block.MineSupportBlock;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyBuildings;
import za.co.neroland.nerocolonies.colony.ColonyConstruction;
import za.co.neroland.nerocolonies.colony.Construction;
import za.co.neroland.nerocolonies.colony.WorkSiteWork;
import za.co.neroland.nerocolonies.registry.NeroColoniesBlocks;

/** Where a Deep Mine may start: a flat, dry, empty square near the Mine Head (since 2.0.0). */
public final class MineSites {

    /** Farthest the shaft may stand from the Mine Head. */
    static final int RADIUS = 32;
    /** The headframe's square, and one free row all round it. */
    private static final int PAD = 2 * MineLayout.STATION + 3;

    private MineSites() {
    }

    /** The ground a colony's mine keeps for itself, or null without a mine. */
    public static ColonyConstruction.@Nullable PlotRect reserve(@Nullable MinecraftServer server,
            @Nullable UUID colonyId) {
        Mine mine = server == null ? null : ColonyMines.get(server).peek(colonyId);
        return mine == null ? null : new ColonyConstruction.PlotRect(mine.shaft().offset(-PAD / 2, 0, -PAD / 2),
                PAD, PAD);
    }

    /** The best finished Mine Head of the colony, or null. Its level decides how deep the mine may go. */
    public static ColonyBuildings.@Nullable Placed head(ServerLevel level, Colony colony) {
        return ColonyBuildings.withRole(level, colony, ColonyBuildings.ROLE_DEEP_MINE).stream()
                .max(Comparator.comparingInt(placed -> placed.blueprint().level())).orElse(null);
    }

    public static int headLevel(ServerLevel level, Colony colony) {
        ColonyBuildings.Placed head = head(level, colony);
        return head == null ? 0 : Math.max(1, head.blueprint().level());
    }

    /** The ground block a shaft can start at, nearest to {@code near}; null when there is none. Loads nothing. */
    @Nullable
    static BlockPos search(ServerLevel level, Colony colony, BlockPos near) {
        for (int ring = 0; ring <= RADIUS; ring++) {
            BlockPos best = null;
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dz = -ring; dz <= ring; dz += Math.abs(dx) == ring ? 1 : Math.max(1, 2 * ring)) {
                    int x = near.getX() + dx;
                    int z = near.getZ() + dz;
                    if (!level.hasChunk(x >> 4, z >> 4)) {
                        continue;
                    }
                    BlockPos shaft = new BlockPos(x, Construction.groundAt(level, x, z) - 1, z);
                    if ((best == null || shaft.distSqr(near) < best.distSqr(near)) && good(level, colony, shaft)) {
                        best = shaft;
                    }
                }
            }
            if (best != null) {
                return best;
            }
        }
        return null;
    }

    private static boolean good(ServerLevel level, Colony colony, BlockPos shaft) {
        int half = PAD / 2;
        // The cheap test first: the whole square at one height.
        for (int[] probe : new int[][] {{-half, -half}, {half, half}, {-half, half}, {half, -half}, {0, half}}) {
            int x = shaft.getX() + probe[0];
            int z = shaft.getZ() + probe[1];
            if (!level.hasChunk(x >> 4, z >> 4) || Construction.groundAt(level, x, z) - 1 != shaft.getY()) {
                return false;
            }
        }
        if (!WorkSiteWork.clearGround(level, colony, shaft.getX() - half, shaft.getY(), shaft.getZ() - half, PAD)) {
            return false;
        }
        for (int dx = -half; dx <= half; dx++) {
            for (int dz = -half; dz <= half; dz++) {
                BlockPos top = shaft.offset(dx, 0, dz);
                BlockState ground = level.getBlockState(top);
                if (Construction.groundAt(level, top.getX(), top.getZ()) - 1 != shaft.getY()
                        || !ServerMineWorld.diggable(level, top, ground)) {
                    return false;
                }
                for (int up = 1; up <= 6; up++) {
                    BlockState above = level.getBlockState(top.above(up));
                    if (!above.getFluidState().isEmpty() || !above.canBeReplaced()
                            && !above.is(ServerMineWorld.GROWTH) && !above.getCollisionShape(level, top.above(up))
                                    .isEmpty() || Construction.offLimits(above) || above.hasBlockEntity()) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** Whether a block position is part of the mine or beside it, so nobody digs there. */
    public static boolean touches(@Nullable MinecraftServer server, UUID colonyId, BlockPos pos) {
        Mine mine = server == null ? null : ColonyMines.get(server).peek(colonyId);
        if (mine == null) {
            return false;
        }
        MineLayout.Cell cell = mine.cell(pos);
        int edge = PAD / 2;
        if (Math.abs(cell.x()) <= edge && Math.abs(cell.z()) <= edge) {
            return true;
        }
        for (Mine.Level level : mine.levels()) {
            if (cell.y() >= -level.depth() - 1 && cell.y() <= 5 - level.depth()
                    && Math.max(Math.abs(cell.x()), Math.abs(cell.z())) <= MineLayout.reach(MineLayout.segments(3))
                    && Math.min(Math.abs(cell.x()), Math.abs(cell.z())) <= 8) {
                return true;
            }
        }
        return false;
    }

    /** Whether somebody is below ground in the mine: in the shaft or on a level. */
    static boolean anyoneBelow(ServerLevel level, Mine mine) {
        int reach = MineLayout.reach(MineLayout.segments(3)) + 2;
        List<net.minecraft.world.entity.LivingEntity> near = level.getEntitiesOfClass(
                net.minecraft.world.entity.LivingEntity.class,
                new net.minecraft.world.phys.AABB(mine.shaft()).inflate(reach, 0, reach)
                        .expandTowards(0.0D, -mine.deepest() - 4.0D, 0.0D),
                who -> who.isAlive() && !who.isSpectator()
                        && !(who instanceof net.minecraft.world.entity.monster.Monster) && inside(mine, who));
        return !near.isEmpty();
    }

    /**
     * Makes a Neran or an animal step out of a spot where a post stands or is about to: to the middle of the tunnel,
     * or away from the headframe. A step like any other, which a wall stops. Nobody can find a way from inside a post.
     */
    public static void stepAside(Mine mine, net.minecraft.world.entity.LivingEntity who) {
        MineLayout.Cell cell = mine.cell(who.blockPosition());
        MineLayout.Cell to;
        if (cell.y() > 0) {
            to = new MineLayout.Cell(cell.x() + Integer.signum(cell.x()), cell.y(), cell.z() + Integer.signum(cell.z()));
        } else {
            to = Math.abs(cell.x()) < Math.abs(cell.z()) ? new MineLayout.Cell(0, cell.y(), cell.z())
                    : new MineLayout.Cell(cell.x(), cell.y(), 0);
        }
        BlockPos pos = mine.pos(to);
        who.move(net.minecraft.world.entity.MoverType.SELF, new net.minecraft.world.phys.Vec3(
                pos.getX() + 0.5D - who.getX(), 0.0D, pos.getZ() + 0.5D - who.getZ()));
    }

    /** As {@link #stepAside}, for a Neran that stands in a post now. */
    public static void stepOutOfPost(Mine mine, net.minecraft.world.entity.LivingEntity who) {
        BlockState state = who.level().getBlockState(who.blockPosition());
        if (state.is(NeroColoniesBlocks.MINE_SUPPORT.get())
                && state.getValue(MineSupportBlock.PART)
                        != MineSupportBlock.Part.TRACK) {
            stepAside(mine, who);
        }
    }

    /** Whether somebody stands in the shaft below the ground, or on one of the mine's levels. */
    public static boolean inside(Mine mine, net.minecraft.world.entity.Entity who) {
        MineLayout.Cell cell = mine.cell(who.blockPosition());
        if (cell.y() > 0) {
            return false;
        }
        if (Math.abs(cell.x()) <= MineLayout.HALF && Math.abs(cell.z()) <= MineLayout.HALF) {
            return cell.y() >= -mine.deepest() - 2;
        }
        for (Mine.Level level : mine.levels()) {
            if (cell.y() >= 1 - level.depth() && cell.y() <= 3 - level.depth()
                    && Math.max(Math.abs(cell.x()), Math.abs(cell.z())) <= MineLayout.reach(MineLayout.segments(3))
                    && Math.min(Math.abs(cell.x()), Math.abs(cell.z())) <= 7) {
                return true;
            }
        }
        return false;
    }
}
