package za.co.neroland.nerocolonies.entity.ai.profession;

import java.util.ArrayList;
import java.util.List;

/**
 * A shaft mine inside a quarry footprint. Pure: the world side ({@link QuarryWork}) walks the order
 * one cell at a time and never digs a cell that is not on it.
 *
 * <p>The shaft is the centre cell of the square, one block wide, dug downward. Every
 * {@link #BRANCH_EVERY} layers, from the first branch layer on, a straight branch is cut toward each
 * side, stopping at the footprint edge. Nothing outside the square is ever listed. The open-pit
 * order ({@link WorkGeometry#quarryOrder}) stays available when a server asks for it.
 */
public final class MinePlan {

    /** Deepest a shaft may be told to go, and the shallowest. */
    public static final int MIN_DEPTH = 4;
    public static final int MAX_DEPTH = 48;

    /** The depth a server gets when it has not chosen one. */
    public static final int DEFAULT_DEPTH = 24;

    /** A branch is cut on every layer that is a positive multiple of this. */
    public static final int BRANCH_EVERY = 4;

    /** A branch floor this many steps from the shaft is a torch spot, and so is the branch end. */
    public static final int LIGHT_EVERY = 3;

    /** Block light below this is dark enough for a torch. */
    public static final int DARK = 8;

    private MinePlan() {
    }

    /** A depth clamped into {@link #MIN_DEPTH}..{@link #MAX_DEPTH}. */
    public static int clampDepth(int depth) {
        return Math.max(MIN_DEPTH, Math.min(MAX_DEPTH, depth));
    }

    /** The centre index of a square footprint. */
    public static int centre(int side) {
        return Math.max(0, side - 1) / 2;
    }

    /** Whether {@code (dx, dz)} lies inside a square of {@code side}. */
    public static boolean inside(int dx, int dz, int side) {
        return side > 0 && dx >= 0 && dz >= 0 && dx < side && dz < side;
    }

    /** Whether {@code (dx, dz)} is the shaft. */
    public static boolean isShaft(int dx, int dz, int side) {
        return dx == centre(side) && dz == centre(side);
    }

    /**
     * Every cell of the mine in dig order, as {@code {dx, layer, dz}}. Layer 0 is the mouth. The
     * shaft cell of a layer comes before that layer's branches, so the Miner is already standing in
     * the shaft when a branch starts.
     */
    public static List<int[]> shaftOrder(int side, int depth) {
        int safeSide = Math.max(1, side);
        int safeDepth = clampDepth(depth);
        int cx = centre(safeSide);
        int cz = centre(safeSide);
        int reach = Math.max(1, safeSide / 2);
        List<int[]> out = new ArrayList<>();
        for (int layer = 0; layer < safeDepth; layer++) {
            out.add(new int[] {cx, layer, cz});
            if (layer == 0 || layer % BRANCH_EVERY != 0) {
                continue;
            }
            addBranch(out, cx, cz, layer, 1, 0, reach, safeSide);
            addBranch(out, cx, cz, layer, -1, 0, reach, safeSide);
            addBranch(out, cx, cz, layer, 0, 1, reach, safeSide);
            addBranch(out, cx, cz, layer, 0, -1, reach, safeSide);
        }
        return List.copyOf(out);
    }

    /**
     * Where to stand to dig {@code (dx, layer, dz)}, as {@code {dx, layer, dz}}. A layer of -1 is one
     * block above the mouth. The stand cell is the shaft cell above a shaft dig, or one step back
     * toward the shaft for a branch dig, and it is always next to the cell being dug.
     */
    public static int[] stand(int dx, int layer, int dz, int side) {
        int cx = centre(side);
        int cz = centre(side);
        if (dx == cx && dz == cz) {
            return new int[] {cx, layer - 1, cz};
        }
        int sx = dx + Integer.signum(cx - dx);
        int sz = dz + Integer.signum(cz - dz);
        return new int[] {sx, layer, sz};
    }

    /**
     * Whether a dug branch cell should take a floor torch: not the shaft, inside the footprint, and
     * either {@link #LIGHT_EVERY} steps out or the last step of the branch.
     */
    public static boolean lightHere(int dx, int dz, int side) {
        if (!inside(dx, dz, side) || isShaft(dx, dz, side)) {
            return false;
        }
        int dist = Math.abs(dx - centre(side)) + Math.abs(dz - centre(side));
        if (dist <= 0) {
            return false;
        }
        int reach = Math.max(1, side / 2);
        return dist % LIGHT_EVERY == 0 || dist == reach;
    }

    /** Whether a block-light level is dark enough to want a torch. */
    public static boolean wantsTorch(int blockLight) {
        return blockLight >= 0 && blockLight < DARK;
    }

    private static void addBranch(List<int[]> out, int cx, int cz, int layer, int stepX, int stepZ,
            int reach, int side) {
        for (int n = 1; n <= reach; n++) {
            int dx = cx + stepX * n;
            int dz = cz + stepZ * n;
            if (!inside(dx, dz, side)) {
                return;
            }
            out.add(new int[] {dx, layer, dz});
        }
    }
}
