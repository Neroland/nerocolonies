package za.co.neroland.nerocolonies.colony;

import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Rotation;

import za.co.neroland.nerocolonies.content.Blueprint;

/**
 * The geometry of a building's <b>plot</b>: the ground a colony sets aside when it sites the first level
 * of a building whose later levels are bigger, so those levels can grow into it.
 *
 * <p>Everything here works in unrotated blueprint space unless it says otherwise: rows run north to
 * south (+Z), and the front is the south (+Z) face. A level of size {@code w × d} sits inside a plot
 * of size {@code W × D} <b>centred on X and flush with the front</b>, so a building grows backwards
 * and to both sides while its entrance stays where it was.
 *
 * <p>Pure: no level, no server. Unit-tested.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> nothing player-shaped. A plot is a rectangle of colony ground.
 */
public final class Plots {

    /** The most levels an upgrade chain is followed for, the first level included. */
    public static final int MAX_CHAIN = 9;

    private Plots() {
    }

    /** A plot's size in unrotated blueprint space. */
    public record Reserve(int width, int depth) {

        /** Whether a level of this size fits inside the reserve. */
        public boolean fits(int levelWidth, int levelDepth) {
            return levelWidth <= this.width && levelDepth <= this.depth;
        }
    }

    /**
     * Whether {@code next} is smaller than {@code previous} on either axis. Such an {@code upgrade_to}
     * is treated as no upgrade at all.
     */
    public static boolean shrinks(Blueprint previous, Blueprint next) {
        return next.width() < previous.width() || next.depth() < previous.depth();
    }

    /**
     * The ground the chain starting at {@code start} needs: the widest width and the deepest depth over
     * the chain that follows {@code upgrade_to}. The walk stops at a repeated blueprint (a cycle), after
     * {@link #MAX_CHAIN} levels, and at the first level that is not loaded, has no grid, shrinks on
     * either axis against the level before it, or is over the server's limits.
     *
     * @param blueprints the standard blueprints (styles keep a building's width and depth, so they never
     *                   change a reserve)
     */
    public static Reserve reserve(Map<Identifier, Blueprint> blueprints, Blueprint start, int maxFootprint,
            int maxHeight) {
        int width = start.width();
        int depth = start.depth();
        Set<Identifier> seen = new HashSet<>();
        seen.add(start.id());
        Blueprint previous = start;
        for (int levels = 1; levels < MAX_CHAIN; levels++) {
            Optional<Identifier> nextId = previous.upgradeTo();
            if (nextId.isEmpty() || !seen.add(nextId.get())) {
                break;
            }
            Blueprint next = blueprints.get(nextId.get());
            if (next == null || !next.hasGrid() || shrinks(previous, next)
                    || next.width() > maxFootprint || next.depth() > maxFootprint || next.height() > maxHeight) {
                break;
            }
            width = Math.max(width, next.width());
            depth = Math.max(depth, next.depth());
            previous = next;
        }
        return new Reserve(width, depth);
    }

    /** Whether the chain starting at {@code start} reserves more ground than {@code start} itself covers. */
    public static boolean grows(Reserve reserve, Blueprint start) {
        return reserve.width() > start.width() || reserve.depth() > start.depth();
    }

    /**
     * Where a level of size {@code w × d} (unrotated) sits inside a plot of size {@code W × D}
     * (unrotated), once both are turned by {@code rotation}: the offset of the level's minimum corner
     * from the plot's minimum corner, in world axes, with Y 0.
     */
    public static BlockPos tierOffset(int plotWidth, int plotDepth, int width, int depth, Rotation rotation) {
        int x0 = (plotWidth - width) / 2;
        int z0 = plotDepth - depth;
        BlockPos a = Blueprint.rotate(new BlockPos(x0, 0, z0), plotWidth, plotDepth, rotation);
        BlockPos b = Blueprint.rotate(new BlockPos(x0 + width - 1, 0, z0 + depth - 1), plotWidth, plotDepth,
                rotation);
        return new BlockPos(Math.min(a.getX(), b.getX()), 0, Math.min(a.getZ(), b.getZ()));
    }

    /** The level's minimum corner, given the plot's: the plot corner plus {@link #tierOffset}. Y is kept. */
    public static BlockPos tierCorner(BlockPos plotCorner, int plotWidth, int plotDepth, int width, int depth,
            Rotation rotation) {
        BlockPos offset = tierOffset(plotWidth, plotDepth, width, depth, rotation);
        return new BlockPos(plotCorner.getX() + offset.getX(), plotCorner.getY(), plotCorner.getZ() + offset.getZ());
    }

    /** The plot's minimum corner, given a level's: the inverse of {@link #tierCorner}. Y is kept. */
    public static BlockPos plotCorner(BlockPos tierCorner, int plotWidth, int plotDepth, int width, int depth,
            Rotation rotation) {
        BlockPos offset = tierOffset(plotWidth, plotDepth, width, depth, rotation);
        return new BlockPos(tierCorner.getX() - offset.getX(), tierCorner.getY(), tierCorner.getZ() - offset.getZ());
    }

    /** Footprint width (X) of an unrotated {@code width × depth} once turned. */
    public static int turnedWidth(int width, int depth, Rotation rotation) {
        return quarterTurn(rotation) ? depth : width;
    }

    /** Footprint depth (Z) of an unrotated {@code width × depth} once turned. */
    public static int turnedDepth(int width, int depth, Rotation rotation) {
        return quarterTurn(rotation) ? width : depth;
    }

    /** The unrotated size of a plot that measures {@code sizeX × sizeZ} in the world when turned. */
    public static Reserve unturned(int sizeX, int sizeZ, Rotation rotation) {
        return quarterTurn(rotation) ? new Reserve(sizeZ, sizeX) : new Reserve(sizeX, sizeZ);
    }

    /**
     * Whether two rectangles on the ground (minimum corner and size, X and Z) stay at least {@code gap}
     * blocks apart on X or on Z.
     */
    public static boolean apart(int ax, int az, int aSizeX, int aSizeZ, int bx, int bz, int bSizeX, int bSizeZ,
            int gap) {
        boolean apartX = ax + aSizeX + gap <= bx || bx + bSizeX + gap <= ax;
        boolean apartZ = az + aSizeZ + gap <= bz || bz + bSizeZ + gap <= az;
        return apartX || apartZ;
    }

    private static boolean quarterTurn(Rotation rotation) {
        return rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90;
    }
}
