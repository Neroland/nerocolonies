package za.co.neroland.nerocolonies.colony.mine;

import java.util.ArrayList;
import java.util.List;

/**
 * The shape of a Deep Mine (since 2.0.0), worked out from numbers alone. Cells are counted from the middle of the
 * shaft: y 0 is the ground block the shaft starts in, so feet stand at y 1 on the surface.
 *
 * <p>The shaft is three by three. A level at depth {@code d} has its floor block at {@code y = -d} and is three
 * blocks high. Around the shaft lies a five by five station; from there four tunnels run out, three wide, in
 * segments of four blocks, each with a frame and a lamp. Every second segment has a narrow branch to both sides.
 * The same numbers always give the same cells in the same order, so the save holds only how far the work got.
 */
public final class MineLayout {

    /** Blocks between two possible depths, and the height of one piece of shaft. */
    public static final int STEP = 8;
    public static final int MIN_DEPTH = 16;
    /** Most levels one mine keeps. */
    public static final int MAX_LEVELS = 8;
    /** Half the width of the shaft and of a tunnel. */
    public static final int HALF = 1;
    /** Half the width of the station and of the ground the mine needs on the surface. */
    public static final int STATION = 2;
    public static final int SEGMENT = 4;
    public static final int DIRECTIONS = 4;
    /** From this depth on a tunnel needs twice as many frames. */
    public static final int DEEP = 48;
    /** From this depth on the shaft needs a second good tool. */
    public static final int VERY_DEEP = 96;
    private static final int BRANCH = 5;

    /** What the mine builds. */
    public enum Part {
        POST,
        /** The top of a post, with the piece of beam it carries. */
        HEAD,
        BEAM, LAMP, RAILING, TRACK, WHEEL
    }

    /** One cell, counted from the middle of the shaft. */
    public record Cell(int x, int y, int z) {

        public Cell plus(int dx, int dy, int dz) {
            return new Cell(this.x + dx, this.y + dy, this.z + dz);
        }

        public long key() {
            return (long) (this.x + 2048) << 32 | (long) (this.z + 2048) << 16 | (this.y + 4096);
        }
    }

    /** One part to build, once its cell is open. {@code alongX}: the part lies east to west. */
    public record Fitting(Cell cell, Part part, boolean alongX) {
    }

    /**
     * One piece of work: cells to open from top to bottom, then parts to build.
     *
     * @param direction the tunnel it belongs to, or -1 for the shaft and a station
     * @param index     its number along the tunnel (or down the shaft)
     */
    public record Section(int direction, int index, List<Cell> cells, List<Fitting> fittings) {

        /** Steps in this piece: every cell, every part, and one look round for ore. */
        public int steps() {
            return this.cells.size() + this.fittings.size() + 1;
        }
    }

    private static final int[] DIR_X = {0, 0, 1, -1};
    private static final int[] DIR_Z = {1, -1, 0, 0};

    private MineLayout() {
    }

    /** Deepest level a Mine Head of this level may open. */
    public static int maxDepth(int headLevel) {
        return headLevel >= 3 ? 160 : headLevel == 2 ? 96 : 48;
    }

    /** How many segments each tunnel gets. */
    public static int segments(int headLevel) {
        return headLevel >= 3 ? 9 : headLevel == 2 ? 6 : 4;
    }

    /** A wish for a depth, rounded to a step and kept within what the mine and the world allow. */
    public static int clampDepth(int depth, int headLevel, int groundY, int worldBottom) {
        int most = Math.min(maxDepth(headLevel), (groundY - worldBottom - STEP) / STEP * STEP);
        int rounded = Math.round(depth / (float) STEP) * STEP;
        return Math.max(MIN_DEPTH, Math.min(rounded, most));
    }

    /** Whether the ground is high enough above the bottom of the world for the shallowest level. */
    public static boolean deepEnough(int groundY, int worldBottom) {
        return groundY - worldBottom - STEP >= MIN_DEPTH;
    }

    /** Where feet stand at a level (the surface is depth 0). */
    public static int stopY(int depth) {
        return 1 - depth;
    }

    /** Good tools the shaft has used up once it is this deep. */
    public static int toolsNeeded(int depth) {
        return depth > VERY_DEEP ? 2 : depth > DEEP ? 1 : 0;
    }

    public static int dirX(int direction) {
        return DIR_X[direction];
    }

    public static int dirZ(int direction) {
        return DIR_Z[direction];
    }

    /** The railing and the headframe over the shaft. The front (positive z) stays open. */
    public static List<Fitting> surface() {
        List<Fitting> out = new ArrayList<>();
        for (int x = -STATION; x <= STATION; x += 2 * STATION) {
            for (int z = -STATION; z <= STATION; z += 2 * STATION) {
                for (int y = 1; y <= 4; y++) {
                    out.add(new Fitting(new Cell(x, y, z), Part.POST, false));
                }
                out.add(new Fitting(new Cell(x, 5, z), Part.HEAD, true));
            }
        }
        for (int i = -HALF; i <= HALF; i++) {
            out.add(new Fitting(new Cell(i, 1, -STATION), Part.RAILING, true));
            out.add(new Fitting(new Cell(-STATION, 1, i), Part.RAILING, false));
            out.add(new Fitting(new Cell(STATION, 1, i), Part.RAILING, false));
        }
        for (int i = -HALF; i <= HALF; i++) {
            out.add(new Fitting(new Cell(i, 5, -STATION), Part.BEAM, true));
            out.add(new Fitting(new Cell(i, 5, STATION), i == 0 ? Part.LAMP : Part.BEAM, true));
        }
        for (int z = -HALF; z <= HALF; z++) {
            out.add(new Fitting(new Cell(0, 5, z), Part.BEAM, false));
        }
        out.add(new Fitting(new Cell(0, 6, 0), Part.WHEEL, false));
        return List.copyOf(out);
    }

    /** One piece of shaft, eight blocks high, with two lamps set into its walls. */
    public static Section shaft(int index) {
        List<Cell> cells = new ArrayList<>();
        List<Fitting> fittings = new ArrayList<>();
        int top = -index * STEP;
        for (int y = top; y > top - STEP; y--) {
            for (int x = -HALF; x <= HALF; x++) {
                for (int z = -HALF; z <= HALF; z++) {
                    cells.add(new Cell(x, y, z));
                }
            }
            if (y == top - STEP / 2) {
                for (int x = -STATION; x <= STATION; x += 2 * STATION) {
                    cells.add(new Cell(x, y, 0));
                    fittings.add(new Fitting(new Cell(x, y, 0), Part.LAMP, false));
                }
            }
        }
        return new Section(-1, index, List.copyOf(cells), List.copyOf(fittings));
    }

    /**
     * Everything one level is made of: its station first, then the tunnels a segment at a time, so a mine that may
     * dig further only adds to the end.
     */
    public static List<Section> level(int depth, int segments) {
        List<Section> out = new ArrayList<>();
        out.add(station(depth));
        for (int s = 0; s < segments; s++) {
            for (int dir = 0; dir < DIRECTIONS; dir++) {
                out.add(segment(depth, dir, s));
            }
        }
        return out;
    }

    private static Section station(int depth) {
        List<Cell> cells = new ArrayList<>();
        List<Fitting> fittings = new ArrayList<>();
        for (int y = 3; y >= 1; y--) {
            for (int x = -STATION; x <= STATION; x++) {
                for (int z = -STATION; z <= STATION; z++) {
                    if (Math.abs(x) == STATION || Math.abs(z) == STATION) {
                        cells.add(new Cell(x, y - depth, z));
                    }
                }
            }
        }
        for (int x = -STATION; x <= STATION; x += 2 * STATION) {
            for (int z = -STATION; z <= STATION; z += 2 * STATION) {
                fittings.add(new Fitting(new Cell(x, 1 - depth, z), Part.POST, false));
                fittings.add(new Fitting(new Cell(x, 2 - depth, z), Part.POST, false));
                fittings.add(new Fitting(new Cell(x, 3 - depth, z), Part.LAMP, true));
            }
        }
        return new Section(-1, 0, List.copyOf(cells), List.copyOf(fittings));
    }

    /** A cell {@code along} a tunnel and {@code side} blocks beside its middle. */
    private static Cell at(int dir, int along, int side, int y) {
        return new Cell(DIR_X[dir] * along + DIR_Z[dir] * side, y, DIR_Z[dir] * along + DIR_X[dir] * side);
    }

    private static Section segment(int depth, int dir, int s) {
        List<Cell> cells = new ArrayList<>();
        List<Fitting> fittings = new ArrayList<>();
        int start = STATION + 1 + s * SEGMENT;
        for (int along = start; along < start + SEGMENT; along++) {
            for (int y = 3; y >= 1; y--) {
                for (int side = -HALF; side <= HALF; side++) {
                    cells.add(at(dir, along, side, y - depth));
                }
            }
        }
        if (s % 2 == 1) {
            for (int sign = -1; sign <= 1; sign += 2) {
                for (int side = HALF + 1; side <= HALF + BRANCH; side++) {
                    cells.add(at(dir, start + 2, sign * side, 2 - depth));
                    cells.add(at(dir, start + 2, sign * side, 1 - depth));
                }
            }
        }
        frame(fittings, depth, dir, start);
        if (depth > DEEP) {
            frame(fittings, depth, dir, start + SEGMENT - 1);
        }
        for (int along = start; along < start + SEGMENT; along++) {
            fittings.add(new Fitting(at(dir, along, 0, 1 - depth), Part.TRACK, DIR_X[dir] != 0));
        }
        return new Section(dir, s, List.copyOf(cells), List.copyOf(fittings));
    }

    private static void frame(List<Fitting> out, int depth, int dir, int along) {
        boolean beamAlongX = DIR_X[dir] == 0;
        for (int side = -HALF; side <= HALF; side += 2 * HALF) {
            out.add(new Fitting(at(dir, along, side, 1 - depth), Part.POST, beamAlongX));
            out.add(new Fitting(at(dir, along, side, 2 - depth), Part.POST, beamAlongX));
            out.add(new Fitting(at(dir, along, side, 3 - depth), Part.HEAD, beamAlongX));
        }
        out.add(new Fitting(at(dir, along, 0, 3 - depth), Part.LAMP, beamAlongX));
    }

    /** How far from the shaft a cell of this tunnel piece can lie, for a check against the claim. */
    public static int reach(int segmentIndex) {
        return STATION + (segmentIndex + 1) * SEGMENT;
    }

    /** The middle of a tunnel {@code along} blocks from the shaft, where a cart runs. */
    public static Cell track(int depth, int dir, int along) {
        return at(dir, along, 0, 1 - depth);
    }
}
