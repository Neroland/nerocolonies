package za.co.neroland.nerocolonies.colony.walls;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.BlockPos;

import za.co.neroland.nerocolonies.colony.Paths;
import za.co.neroland.nerocolonies.colony.streets.Turn;

/**
 * Every block of a wall, worked out from how it was drawn (since 2.0.0). The same wall always gives the same blocks.
 *
 * <p>The line itself is solid from the ground up. On its inside runs a wall walk three blocks above the ground, held
 * by posts, so that people still walk along below it. Towers stand on corners, at ends and every so often between;
 * they have a floor at the height of the walk, a ladder to a flat roof with room for a turret or a camera, and stairs
 * down to the ground. Gates are three wide and three high with a pillar on each side.
 */
final class WallLayout {

    /** How high the wall walk lies over the ground. */
    static final int HEIGHT = 3;
    static final int GATE_HEIGHT = 3;
    private static final int TOWER_HALF = 2;
    private static final int TOWER_EVERY = 24;
    private static final int MOST_STEPS = 12;
    /** Steeper than this over the ground the wall is left open. */
    private static final int TALLEST = 14;

    /** A gate: the blocks that move, and the way into the colony. */
    record Gate(int middleX, int middleY, int middleZ, int inner, List<Long> blocks) { }

    /** Every block, in the order they are laid. */
    final Map<Long, WallPiece> pieces = new LinkedHashMap<>();
    /** Columns nobody walks through. */
    final Set<Long> blocked = new HashSet<>();
    /** Columns under a wall walk, a tower or in a gate: free to walk, at the height of the ground. */
    final Map<Long, Integer> under = new HashMap<>();
    /** Where somebody stands on the wall, as packed positions of their feet. */
    final List<Long> standing = new ArrayList<>();
    final List<Gate> gates = new ArrayList<>();
    final List<BlockPos> towers = new ArrayList<>();
    /** Stretches of the line with nothing on them, because the land did not allow it. */
    int gaps;

    private final Wall wall;
    private final List<Wall.Cell> cells;
    private final Map<Long, Integer> ground;
    private final Map<Long, Integer> order = new HashMap<>();
    private final Set<Integer> gateAt = new HashSet<>();

    private WallLayout(Wall wall) {
        this.wall = wall;
        this.cells = wall.cells();
        this.ground = wall.ground();
    }

    static WallLayout of(Wall wall) {
        WallLayout layout = new WallLayout(wall);
        layout.work();
        return layout;
    }

    private int index(int i) {
        if (this.wall.ring()) {
            return Math.floorMod(i, this.cells.size());
        }
        return i >= 0 && i < this.cells.size() ? i : -1;
    }

    private void put(WallPart part, long column, int y, int turn, int index) {
        long pos = BlockPos.asLong(Paths.unpackX(column), y, Paths.unpackZ(column));
        this.pieces.put(pos, new WallPiece(part, pos, turn & 3, this.wall.grade()));
        this.order.put(pos, index);
    }

    private boolean nearGate(int index, int apart) {
        for (int step = -apart; step <= apart; step++) {
            int at = index(index + step);
            if (at >= 0 && this.gateAt.contains(at)) {
                return true;
            }
        }
        return false;
    }

    private void work() {
        int size = this.cells.size();
        if (size == 0) {
            return;
        }
        for (int i = 0; i < size; i++) {
            if (this.wall.gates().contains(this.cells.get(i).column(0, 0))) {
                this.gateAt.add(i);
            }
        }
        List<Integer> towerAt = towerPlaces();
        int[] height = heights(towerAt);
        boolean gap = false;
        for (int i = 0; i < size; i++) {
            if (height[i] == Integer.MIN_VALUE) {
                this.gaps += gap ? 0 : 1;
                gap = true;
                continue;
            }
            gap = false;
            stretch(i, height[i]);
        }
        for (int tower : towerAt) {
            tower(tower, height[tower]);
        }
        for (int gate : this.gateAt) {
            gate(gate, height);
        }
        for (int tower : towerAt) {
            if (!steps(tower, 1, height, towerAt)) {
                steps(tower, -1, height, towerAt);
            }
        }
        finish();
    }

    // --- where towers stand ----------------------------------------------------------------

    private boolean towerFits(int index, List<Integer> towers) {
        if (index < 0 || nearGate(index, WallRules.GATE_APART - 1)) {
            return false;
        }
        int size = this.cells.size();
        for (int other : towers) {
            int apart = Math.abs(other - index);
            if (Math.min(apart, this.wall.ring() ? size - apart : apart) < 2 * TOWER_HALF + 3) {
                return false;
            }
        }
        Wall.Cell cell = this.cells.get(index);
        for (int a = -TOWER_HALF; a <= TOWER_HALF; a++) {
            for (int d = -TOWER_HALF; d <= TOWER_HALF; d++) {
                if (!this.ground.containsKey(cell.column(a, d))) {
                    return false;
                }
            }
        }
        return true;
    }

    private List<Integer> towerPlaces() {
        List<Integer> out = new ArrayList<>();
        List<Integer> corners = new ArrayList<>();
        int size = this.cells.size();
        for (int i = 0; i < size; i++) {
            if (this.cells.get(i).corner()) {
                corners.add(i);
                if (towerFits(i, out)) {
                    out.add(i);
                }
            }
        }
        int sides = this.wall.ring() ? corners.size() : corners.size() - 1;
        for (int side = 0; side < sides; side++) {
            int from = corners.get(side);
            int length = (side + 1 < corners.size() ? corners.get(side + 1) : size) - from;
            int parts = Math.round(length / (float) TOWER_EVERY);
            for (int part = 1; part < parts; part++) {
                int wish = from + length * part / parts;
                for (int step = 0; step <= 6; step++) {
                    int at = towerFits(index(wish + step), out) ? index(wish + step)
                            : towerFits(index(wish - step), out) ? index(wish - step) : -1;
                    if (at >= 0) {
                        out.add(at);
                        break;
                    }
                }
            }
        }
        return out;
    }

    // --- how high it is ----------------------------------------------------------------------

    /** The height of the wall walk over every column: level at towers, and never more than one step at a time. */
    private int[] heights(List<Integer> towers) {
        int size = this.cells.size();
        int[] out = new int[size];
        for (int i = 0; i < size; i++) {
            Wall.Cell cell = this.cells.get(i);
            Integer at = this.ground.get(cell.column(0, 0));
            Integer in = this.ground.get(cell.column(0, 1));
            out[i] = at == null ? Integer.MIN_VALUE : Math.max(at, in == null ? at : in) + HEIGHT;
        }
        for (int tower : towers) {
            Wall.Cell cell = this.cells.get(tower);
            for (int a = -TOWER_HALF; a <= TOWER_HALF; a++) {
                for (int d = -TOWER_HALF; d <= TOWER_HALF; d++) {
                    out[tower] = Math.max(out[tower], this.ground.get(cell.column(a, d)) + HEIGHT);
                }
            }
        }
        boolean changed = true;
        for (int round = 0; changed && round < 256; round++) {
            changed = false;
            for (int tower : towers) {
                int most = Integer.MIN_VALUE;
                for (int pass = 0; pass < 2; pass++) {
                    for (int step = -TOWER_HALF - 1; step <= TOWER_HALF + 1; step++) {
                        int at = index(tower + step);
                        if (at < 0 || out[at] == Integer.MIN_VALUE) {
                            continue;
                        }
                        if (pass == 0) {
                            most = Math.max(most, out[at]);
                        } else if (out[at] < most) {
                            out[at] = most;
                            changed = true;
                        }
                    }
                }
            }
            for (int i = 0; i < size; i++) {
                for (int side = -1; side <= 1; side += 2) {
                    int at = index(i + side);
                    if (at >= 0 && out[i] != Integer.MIN_VALUE && out[at] != Integer.MIN_VALUE && out[i] < out[at] - 1) {
                        out[i] = out[at] - 1;
                        changed = true;
                    }
                }
            }
        }
        for (int i = 0; i < size; i++) {
            if (out[i] != Integer.MIN_VALUE && out[i] - this.ground.get(this.cells.get(i).column(0, 0)) > TALLEST
                    && !towers.contains(i)) {
                out[i] = Integer.MIN_VALUE;
            }
        }
        return out;
    }

    // --- the parts ------------------------------------------------------------------------------

    private void stretch(int i, int top) {
        Wall.Cell cell = this.cells.get(i);
        long line = cell.column(0, 0);
        for (int y = this.ground.get(line); y <= top; y++) {
            put(WallPart.BODY, line, y, cell.inner(), i);
        }
        put(i % 2 == 0 ? WallPart.MERLON : WallPart.CRENEL, line, top + 1, cell.inner(), i);
        long in = cell.column(0, 1);
        Integer floor = this.ground.get(in);
        if (floor == null || floor >= top) {
            return;
        }
        put(WallPart.WALK, in, top, cell.inner(), i);
        this.standing.add(BlockPos.asLong(Paths.unpackX(in), top + 1, Paths.unpackZ(in)));
        if (nearGate(i, 2)) {
            return;
        }
        if (i % 4 == 0) {
            for (int y = floor; y < top; y++) {
                put(WallPart.POST, in, y, cell.inner(), i);
            }
        } else if (i % 8 == 2 && top - floor >= HEIGHT) {
            put(WallPart.LAMP, in, top - 1, cell.inner(), i);
        }
    }

    private void tower(int index, int floor) {
        Wall.Cell cell = this.cells.get(index);
        Set<Long> doors = new HashSet<>();
        for (int side = -TOWER_HALF; side <= TOWER_HALF; side += 2 * TOWER_HALF) {
            int at = index(index + side);
            if (at >= 0) {
                doors.add(this.cells.get(at).column(0, 1));
            }
        }
        int[] shaft = null; // the cell the ladder hangs on, and the one it hangs in
        for (int[] wish : new int[][] {{-1, -2}, {1, -2}, {-1, 2}, {1, 2}}) {
            if (shaft == null && !doors.contains(cell.column(wish[0], wish[1]))) {
                shaft = wish;
            }
        }
        for (int a = -TOWER_HALF; a <= TOWER_HALF; a++) {
            for (int d = -TOWER_HALF; d <= TOWER_HALF; d++) {
                long column = cell.column(a, d);
                int from = this.ground.get(column);
                boolean corner = Math.abs(a) == TOWER_HALF && Math.abs(d) == TOWER_HALF;
                boolean edge = Math.abs(a) == TOWER_HALF || Math.abs(d) == TOWER_HALF;
                boolean ladder = shaft != null && a == shaft[0] && d == shaft[1] / 2;
                for (int y = floor + 1; y <= floor + 5; y++) {
                    this.pieces.remove(BlockPos.asLong(Paths.unpackX(column), y, Paths.unpackZ(column)));
                }
                if (corner) {
                    for (int y = from; y < floor; y++) {
                        put(WallPart.LEG, column, y, cell.inner(), index);
                    }
                }
                put(WallPart.WALK, column, floor, cell.inner(), index);
                if (corner || shaft != null && a == shaft[0] && d == shaft[1]) {
                    for (int y = floor + 1; y <= floor + 3; y++) {
                        put(WallPart.LEG, column, y, cell.inner(), index);
                    }
                } else if (edge && !doors.contains(column)) {
                    put(a == 0 || d == 0 ? WallPart.MERLON : WallPart.CRENEL, column, floor + 1, cell.inner(), index);
                } else if (ladder) {
                    for (int y = floor + 1; y <= floor + 4; y++) {
                        put(WallPart.LADDER, column, y, shaft[1] < 0 ? cell.inner() : Turn.opposite(cell.inner()), index);
                    }
                } else if (!edge && (a != 0 || d != 0)) {
                    this.standing.add(BlockPos.asLong(Paths.unpackX(column), floor + 1, Paths.unpackZ(column)));
                }
                if (!ladder) {
                    put(WallPart.ROOF, column, floor + 4, cell.inner(), index);
                }
                if (corner) {
                    put(WallPart.MERLON, column, floor + 5, cell.inner(), index);
                }
            }
        }
        put(WallPart.LAMP, cell.column(0, 0), floor + 3, cell.inner(), index);
        this.towers.add(new BlockPos(cell.x(), floor + 1, cell.z()));
    }

    private void gate(int index, int[] height) {
        Wall.Cell middle = this.cells.get(index);
        List<Long> blocks = new ArrayList<>();
        for (int step = -WallRules.GATE_HALF - 1; step <= WallRules.GATE_HALF + 1; step++) {
            int at = index(index + step);
            if (at < 0 || height[at] == Integer.MIN_VALUE) {
                return;
            }
            Wall.Cell cell = this.cells.get(at);
            long column = cell.column(0, 0);
            int from = this.ground.get(column);
            if (Math.abs(step) > WallRules.GATE_HALF) {
                for (int y = from; y <= height[at]; y++) {
                    put(WallPart.LEG, column, y, cell.inner(), at);
                }
                put(WallPart.MERLON, column, height[at] + 1, cell.inner(), at);
                continue;
            }
            for (int y = from; y < from + GATE_HEIGHT; y++) {
                put(WallPart.GATE, column, y, cell.inner(), at);
                blocks.add(BlockPos.asLong(cell.x(), y, cell.z()));
            }
        }
        this.gates.add(new Gate(middle.x(), this.ground.get(middle.column(0, 0)), middle.z(), middle.inner(),
                List.copyOf(blocks)));
    }

    /** A flight of stairs beside the wall walk, down from a tower to the ground. Nothing when the land is in the way. */
    private boolean steps(int tower, int way, int[] height, List<Integer> towers) {
        int top = height[tower];
        List<long[]> stairs = new ArrayList<>();
        for (int step = 0; step < MOST_STEPS; step++) {
            int at = index(tower + way * (TOWER_HALF + 1 + step));
            if (at < 0 || nearGate(at, 2) || nearTower(at, tower, towers)) {
                return false;
            }
            Wall.Cell cell = this.cells.get(at);
            long column = cell.column(0, 2);
            Integer from = this.ground.get(column);
            int y = top - step;
            if (from == null || step == 0 && height[at] != top || from > y + 1) {
                return false;
            }
            if (from == y + 1) {
                break; // the ground itself is the next step
            }
            stairs.add(new long[] {column, y, from, way > 0 ? Turn.opposite(cell.turn()) : cell.turn(), at});
            if (from == y) {
                break;
            }
            if (step == MOST_STEPS - 1) {
                return false;
            }
        }
        for (long[] stair : stairs) {
            for (int y = (int) stair[2]; y < stair[1]; y++) {
                put(WallPart.FILL, stair[0], y, 0, (int) stair[4]);
            }
            put(WallPart.STEP, stair[0], (int) stair[1], (int) stair[3], (int) stair[4]);
        }
        return true;
    }

    private boolean nearTower(int at, int own, List<Integer> towers) {
        for (int tower : towers) {
            int apart = Math.abs(tower - at);
            if (tower != own && Math.min(apart, this.wall.ring() ? this.cells.size() - apart : apart) <= TOWER_HALF) {
                return true;
            }
        }
        return false;
    }

    // --- putting it in order ------------------------------------------------------------------------

    private void finish() {
        List<WallPiece> sorted = new ArrayList<>(this.pieces.values());
        sorted.sort(Comparator.<WallPiece>comparingInt(piece -> this.order.get(piece.pos()) / 4)
                .thenComparingInt(piece -> piece.part().hangs() ? 1 : 0)
                .thenComparingInt(piece -> BlockPos.getY(piece.pos()))
                .thenComparingLong(WallPiece::pos));
        this.pieces.clear();
        for (WallPiece piece : sorted) {
            this.pieces.put(piece.pos(), piece);
            long column = Paths.pack(BlockPos.getX(piece.pos()), BlockPos.getZ(piece.pos()));
            Integer from = this.ground.get(column);
            if (from == null) {
                continue;
            }
            if (piece.part().blocks() && BlockPos.getY(piece.pos()) <= from + 1) {
                this.blocked.add(column);
            }
            this.under.put(column, from);
        }
        this.under.keySet().removeAll(this.blocked);
        this.standing.removeIf(pos -> this.pieces.containsKey(pos));
    }
}
