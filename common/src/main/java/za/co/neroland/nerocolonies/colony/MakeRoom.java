package za.co.neroland.nerocolonies.colony;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.entity.ai.nav.TargetResolver;

/**
 * Asks whoever stands where the colony wants to lay a block to step aside (since 2.0.0). A block is never
 * placed into anybody, so an animal or an idle Neran on the spot would otherwise hold up the work for as long
 * as it stays. They walk there by themselves, with a small push for the last bit; nobody is teleported, and a
 * player is left alone.
 */
public final class MakeRoom {

    /** How hard the push is (blocks a tick). */
    private static final double PUSH = 0.2D;

    private MakeRoom() {
    }

    /** Everybody in the cell {@code pos} steps to {@code towards}, or to the next free cell when null. */
    public static void at(ServerLevel level, BlockPos pos, @Nullable BlockPos towards) {
        for (Mob mob : level.getEntitiesOfClass(Mob.class, new AABB(pos), Mob::isAlive)) {
            stepAside(level, mob, pos, towards);
        }
    }

    /** One mob leaves the cell {@code pos}. */
    public static void stepAside(ServerLevel level, Mob mob, BlockPos pos, @Nullable BlockPos towards) {
        if (mob.isNoAi() || mob.isSleeping() || mob.isPassenger()) {
            return;
        }
        BlockPos at = mob.blockPosition();
        boolean inside = at.getX() == pos.getX() && at.getZ() == pos.getZ();
        // Only the edge of it is in the way: to the middle of the cell it stands on.
        BlockPos side = inside ? towards != null ? towards : beside(level, mob, pos) : at;
        if (side == null) {
            return;
        }
        if (inside || towards != null) {
            // All the way: an ordinary walk counts as done one block away, which is the cell itself.
            Path path = mob.getNavigation().createPath(towards != null ? towards : side, 0);
            if (path != null) {
                mob.getNavigation().moveTo(path, 1.0D);
            }
        }
        double dx = side.getX() + 0.5D - mob.getX();
        double dz = side.getZ() + 0.5D - mob.getZ();
        double length = Math.sqrt(dx * dx + dz * dz);
        if (length > 0.05D) {
            mob.push(dx / length * PUSH, 0.0D, dz / length * PUSH);
        }
    }

    /** The nearest cell next to {@code pos}, not in its column, where a mob can stand. */
    @Nullable
    private static BlockPos beside(ServerLevel level, Mob mob, BlockPos pos) {
        BlockPos best = null;
        double bestScore = Double.MAX_VALUE;
        for (BlockPos candidate : TargetResolver.candidates(pos)) {
            if (candidate.getX() == pos.getX() && candidate.getZ() == pos.getZ() || !level.isLoaded(candidate)
                    || !Population.standable(level, candidate)) {
                continue;
            }
            double score = candidate.distToCenterSqr(mob.getX(), mob.getY() + 0.5D, mob.getZ());
            if (score < bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        return best;
    }
}
