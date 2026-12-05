package za.co.neroland.nerocolonies.entity.ai.profession;

import net.minecraft.core.BlockPos;

import za.co.neroland.nerocolonies.colony.WorkSites;

/**
 * A work volume derived from a building that is already saved: its corner, its footprint and its
 * level. An existing colony has no quarry or field recorded, and a built-up claim often has no
 * empty plot for a search to accept. The volume is the ground just outside the footprint, so the
 * building itself is not the dig.
 *
 * <p>Pure. The world side checks the claim and the land rules for every cell.
 */
public final class WorkArea {

    private WorkArea() {
    }

    /**
     * North-west corner of a quarry square, one block past the building's east side and one block
     * below its floor. {@code width} and {@code depth} are the footprint in world axes.
     */
    public static BlockPos mineCorner(int originX, int originY, int originZ, int width, int depth, int level) {
        int side = WorkSites.side(WorkSites.QUARRY, level);
        int x = originX + Math.max(1, width) + 1;
        int z = originZ + Math.max(1, depth) / 2 - side / 2;
        return new BlockPos(x, originY - 1, z);
    }

    /** Side of that quarry at the building's level. */
    public static int mineSide(int level) {
        return WorkSites.side(WorkSites.QUARRY, level);
    }

    /**
     * Centre of a field, on the building's floor level, one block past its south side. The centre is
     * where the water would go; the tilled cells sit around it.
     */
    public static BlockPos fieldCentre(int originX, int originY, int originZ, int width, int depth, int level) {
        int side = WorkSites.side(WorkSites.FIELD, level);
        int x = originX + Math.max(1, width) / 2;
        int z = originZ + Math.max(1, depth) + 1 + side / 2;
        return new BlockPos(x, originY, z);
    }

    /** Side of that field at the building's level. */
    public static int fieldSide(int level) {
        return WorkSites.side(WorkSites.FIELD, level);
    }

    /** Whether a column {@code (x, z)} lies inside the building's footprint. */
    public static boolean overlapsFootprint(int x, int z, int originX, int originZ, int width, int depth) {
        return x >= originX && x < originX + Math.max(1, width)
                && z >= originZ && z < originZ + Math.max(1, depth);
    }
}
