package za.co.neroland.nerocolonies.colony;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Rotation;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.content.Blueprint;

/**
 * The take-down half of an upgrade (since 1.0.3): which blocks of the old level have to come down because the
 * new level puts nothing in their cell.
 *
 * <p>An upgrade lays the new level over the old one in place. Where the new level places a block, the old one is
 * swapped as the cell is laid. Everywhere else the old level's block would simply stay: in a cell the new level
 * leaves empty (air), in a cell it does not touch at all (a hole in its grid, such as the corners beside a
 * gable), or above the new level's height. Left there, an old roof stands inside or beside the new one, and the
 * building looks as if one level were built on top of the other. Every such cell is taken down, into colony
 * storage, before the upgrade is recorded as finished. The world side still removes only the block the old level
 * itself placed there, never a protected block or a block entity.
 *
 * <p>Pure: no level, no registry. The new level's cells are asked through a predicate. Unit-tested.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> nothing player-shaped. Cells only.
 */
public final class UpgradeRules {

    private UpgradeRules() {
    }

    /**
     * The unrotated cell of the new level at world position {@code pos}, or {@code null} when {@code pos} lies
     * outside the new level's grid.
     */
    @Nullable
    public static BlockPos newCellAt(BlockPos pos, BlockPos newOrigin, int newWidth, int newDepth, int newHeight,
            Rotation rotation) {
        int rx = pos.getX() - newOrigin.getX();
        int ry = pos.getY() - newOrigin.getY();
        int rz = pos.getZ() - newOrigin.getZ();
        boolean turned = rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90;
        int sizeX = turned ? newDepth : newWidth;
        int sizeZ = turned ? newWidth : newDepth;
        if (rx < 0 || ry < 0 || rz < 0 || rx >= sizeX || rz >= sizeZ || ry >= newHeight) {
            return null;
        }
        return Blueprint.unrotate(new BlockPos(rx, ry, rz), newWidth, newDepth, rotation);
    }

    /**
     * The world positions of the old level's blocks that the new level does not replace, top layer first.
     *
     * @param oldCells   the old level's build order (unrotated cells that receive a block)
     * @param oldOrigin  the old level's minimum corner
     * @param oldWidth   the old level's unrotated width
     * @param oldDepth   the old level's unrotated depth
     * @param newOrigin  the new level's minimum corner
     * @param rotation   the building's facing, the same for both levels
     * @param newPlaces  whether the new level places a block in an unrotated cell of its own
     */
    public static List<BlockPos> takeDown(List<BlockPos> oldCells, BlockPos oldOrigin, int oldWidth, int oldDepth,
            BlockPos newOrigin, int newWidth, int newDepth, int newHeight, Rotation rotation,
            Predicate<BlockPos> newPlaces) {
        List<BlockPos> out = new ArrayList<>();
        for (int i = oldCells.size() - 1; i >= 0; i--) {
            BlockPos world = oldOrigin.offset(Blueprint.rotate(oldCells.get(i), oldWidth, oldDepth, rotation));
            BlockPos cell = newCellAt(world, newOrigin, newWidth, newDepth, newHeight, rotation);
            if (cell == null || !newPlaces.test(cell)) {
                out.add(world.immutable());
            }
        }
        // Top layer first, so a roof comes down before the walls under it.
        out.sort((a, b) -> Integer.compare(b.getY(), a.getY()));
        return out;
    }
}
