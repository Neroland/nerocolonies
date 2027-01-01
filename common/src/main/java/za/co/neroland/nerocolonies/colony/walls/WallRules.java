package za.co.neroland.nerocolonies.colony.walls;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import za.co.neroland.nerocolonies.colony.Paths;
import za.co.neroland.nerocolonies.colony.streets.Turn;

/** The pure sums behind walls (since 2.0.0): where a ring goes, where gates fit and what a wall cuts off. */
public final class WallRules {

    /** Gate columns either side of its middle. */
    public static final int GATE_HALF = 1;
    /** How far a gate keeps from a corner, a tower and another gate, middle to middle. */
    static final int GATE_APART = 5;
    /** Room between a colony's buildings and a wall around them. */
    static final int RING_MARGIN = 6;
    static final int RING_LEAST = 12;
    /** An open wall shorter than this is walked round, so it gets no gate of its own. */
    static final int GATELESS = 12;
    public static final int LONGEST = 640;
    public static final int SHORTEST = 6;

    private WallRules() {
    }

    /** A rectangle of columns, both ends included. */
    public record Box(int minX, int minZ, int maxX, int maxZ) {

        boolean contains(int x, int z) {
            return x >= this.minX && x <= this.maxX && z >= this.minZ && z <= this.maxZ;
        }
    }

    /**
     * The corners of a wall around everything the colony has built, in clockwise order seen from above (so its
     * inside is on the right), or an empty list when the claim is too small.
     */
    public static List<Long> ring(int beaconX, int beaconZ, int claim, Collection<Box> built) {
        int minX = beaconX - RING_LEAST;
        int maxX = beaconX + RING_LEAST;
        int minZ = beaconZ - RING_LEAST;
        int maxZ = beaconZ + RING_LEAST;
        for (Box box : built) {
            minX = Math.min(minX, box.minX() - RING_MARGIN);
            maxX = Math.max(maxX, box.maxX() + RING_MARGIN);
            minZ = Math.min(minZ, box.minZ() - RING_MARGIN);
            maxZ = Math.max(maxZ, box.maxZ() + RING_MARGIN);
        }
        int most = claim - 3;
        if (most < RING_LEAST - 2) {
            return List.of();
        }
        minX = Math.max(minX, beaconX - most);
        maxX = Math.min(maxX, beaconX + most);
        minZ = Math.max(minZ, beaconZ - most);
        maxZ = Math.min(maxZ, beaconZ + most);
        return List.of(Paths.pack(minX, minZ), Paths.pack(maxX, minZ), Paths.pack(maxX, maxZ), Paths.pack(minX, maxZ));
    }

    /** The corners of a wall from one column to another: a straight line, or two with a corner between them. */
    public static List<Long> line(int fromX, int fromZ, int toX, int toZ) {
        int dx = Math.abs(toX - fromX);
        int dz = Math.abs(toZ - fromZ);
        long from = Paths.pack(fromX, fromZ);
        if (dx <= 2 || dz <= 2) {
            return dx >= dz ? List.of(from, Paths.pack(toX, fromZ)) : List.of(from, Paths.pack(fromX, toZ));
        }
        long corner = dx >= dz ? Paths.pack(toX, fromZ) : Paths.pack(fromX, toZ);
        return List.of(from, corner, Paths.pack(toX, toZ));
    }

    /** Which side of a line the beacon is on: +1 when it lies to the right of the way the line runs. */
    public static int hand(List<Long> corners, int beaconX, int beaconZ) {
        long votes = 0L;
        for (int i = 0; i + 1 < corners.size(); i++) {
            int x = Paths.unpackX(corners.get(i));
            int z = Paths.unpackZ(corners.get(i));
            int turn = Turn.between(x, z, Paths.unpackX(corners.get(i + 1)), Paths.unpackZ(corners.get(i + 1)));
            int right = turn + 1 & 3;
            votes += Long.signum((long) (beaconX - x) * Turn.dx(right) + (long) (beaconZ - z) * Turn.dz(right));
        }
        return votes >= 0 ? 1 : -1;
    }

    // --- gates --------------------------------------------------------------------------

    /** Whether a gate fits with its middle at {@code index} of the line. */
    static boolean gateFits(List<Wall.Cell> cells, boolean ring, Map<Long, Integer> ground, Collection<Integer> gates,
            int index) {
        int size = cells.size();
        if (index < 0 || index >= size) {
            return false;
        }
        for (int gate : gates) {
            int apart = Math.abs(gate - index);
            if (Math.min(apart, ring ? size - apart : apart) < GATE_APART) {
                return false;
            }
        }
        int low = Integer.MAX_VALUE;
        int high = Integer.MIN_VALUE;
        for (int step = -GATE_APART + 1; step < GATE_APART; step++) {
            int at = index + step;
            if (ring) {
                at = Math.floorMod(at, size);
            } else if (at < 0 || at >= size) {
                return false;
            }
            Wall.Cell cell = cells.get(at);
            if (cell.corner()) {
                return false;
            }
            if (Math.abs(step) <= GATE_HALF + 1) {
                Integer height = ground.get(cell.column(0, 0));
                if (height == null) {
                    return false;
                }
                if (Math.abs(step) <= GATE_HALF) {
                    low = Math.min(low, height);
                    high = Math.max(high, height);
                }
            }
        }
        return high - low <= 1;
    }

    /** The nearest place for a gate to {@code wish}, or -1 when none is within {@code reach}. */
    static int gateNear(List<Wall.Cell> cells, boolean ring, Map<Long, Integer> ground, Collection<Integer> gates,
            int wish, int reach) {
        for (int step = 0; step <= reach; step++) {
            for (int side = step == 0 ? 1 : -1; side <= 1; side += 2) {
                int at = ring ? Math.floorMod(wish + side * step, cells.size()) : wish + side * step;
                if (gateFits(cells, ring, ground, gates, at)) {
                    return at;
                }
            }
        }
        return -1;
    }

    /**
     * The middles of the gates a new wall gets, as places on its line: one wherever a path, a street or a tram line
     * crosses, and at least one on every side of a ring and on any long wall.
     */
    static List<Integer> gates(List<Wall.Cell> cells, boolean ring, Map<Long, Integer> ground, Set<Long> ways) {
        List<Integer> out = new ArrayList<>();
        int size = cells.size();
        for (int i = 0; i < size;) {
            if (!ways.contains(cells.get(i).column(0, 0))) {
                i++;
                continue;
            }
            int end = i;
            while (end + 1 < size && ways.contains(cells.get(end + 1).column(0, 0))) {
                end++;
            }
            int wide = end - i + 1;
            for (int middle = wide <= 5 ? i + (wide - 1) / 2 : i + 1; middle <= end; middle += GATE_APART) {
                add(out, gateNear(cells, ring, ground, out, middle, 4));
            }
            i = end + 1;
        }
        if (!ring && size < GATELESS) {
            return out;
        }
        List<Integer> corners = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            if (cells.get(i).corner()) {
                corners.add(i);
            }
        }
        if (ring) {
            for (int side = 0; side < corners.size(); side++) {
                int from = corners.get(side);
                int to = side + 1 < corners.size() ? corners.get(side + 1) : size;
                if (out.stream().noneMatch(gate -> gate >= from && gate < to)) {
                    add(out, gateNear(cells, true, ground, out, (from + to) / 2, (to - from) / 2));
                }
            }
        } else if (out.isEmpty()) {
            add(out, gateNear(cells, false, ground, out, size / 2, size / 2));
        }
        return out;
    }

    private static void add(List<Integer> gates, int gate) {
        if (gate >= 0) {
            gates.add(gate);
        }
    }

    // --- what is cut off ------------------------------------------------------------------

    /** Every column somebody reaches from {@code start} without leaving the box or going through a blocked column. */
    static Set<Long> reach(Box box, Set<Long> blocked, int startX, int startZ) {
        Set<Long> seen = new HashSet<>();
        Deque<Long> open = new ArrayDeque<>();
        long start = Paths.pack(startX, startZ);
        seen.add(start);
        open.add(start);
        while (!open.isEmpty()) {
            long at = open.poll();
            for (int turn = 0; turn < 4; turn++) {
                int x = Paths.unpackX(at) + Turn.dx(turn);
                int z = Paths.unpackZ(at) + Turn.dz(turn);
                long next = Paths.pack(x, z);
                if (box.contains(x, z) && !blocked.contains(next) && seen.add(next)) {
                    open.add(next);
                }
            }
        }
        return seen;
    }

    /** Those of the places that nobody reaches from the start. A place counts as reached when one may stand beside it. */
    static List<Box> cutOff(Box claim, Set<Long> blocked, int startX, int startZ, Collection<Box> places) {
        Set<Long> reached = reach(claim, blocked, startX, startZ);
        List<Box> out = new ArrayList<>();
        for (Box place : places) {
            boolean found = false;
            for (int x = place.minX() - 1; x <= place.maxX() + 1 && !found; x++) {
                for (int z = place.minZ() - 1; z <= place.maxZ() + 1 && !found; z++) {
                    found = reached.contains(Paths.pack(x, z));
                }
            }
            if (!found) {
                out.add(place);
            }
        }
        return out;
    }

    /** Whether somebody at a column can't get out of the claim past the blocked columns. */
    static boolean shutIn(Box claim, Set<Long> blocked, int x, int z) {
        if (!claim.contains(x, z)) {
            return false;
        }
        for (long column : reach(claim, blocked, x, z)) {
            int cx = Paths.unpackX(column);
            int cz = Paths.unpackZ(column);
            if (cx == claim.minX() || cx == claim.maxX() || cz == claim.minZ() || cz == claim.maxZ()) {
                return false;
            }
        }
        return true;
    }

    /** The lowest stair of every flight of steps: one without another stair a block lower beside it. */
    static List<Long> feet(Collection<Long> stairs) {
        Set<Long> all = new java.util.HashSet<>(stairs);
        List<Long> out = new ArrayList<>();
        for (long pos : stairs) {
            if (!all.contains(net.minecraft.core.BlockPos.offset(pos, 1, -1, 0))
                    && !all.contains(net.minecraft.core.BlockPos.offset(pos, -1, -1, 0))
                    && !all.contains(net.minecraft.core.BlockPos.offset(pos, 0, -1, 1))
                    && !all.contains(net.minecraft.core.BlockPos.offset(pos, 0, -1, -1))) {
                out.add(pos);
            }
        }
        return List.copyOf(out);
    }

    /** The stair that makes the way from one place to another the shortest, or null without any. */
    static Long shortestWay(Collection<Long> feet, long from, long to) {
        Long best = null;
        int least = Integer.MAX_VALUE;
        for (long foot : feet) {
            int way = apart(from, foot) + apart(foot, to);
            if (way < least) {
                least = way;
                best = foot;
            }
        }
        return best;
    }

    private static int apart(long a, long b) {
        return Math.abs(net.minecraft.core.BlockPos.getX(a) - net.minecraft.core.BlockPos.getX(b))
                + Math.abs(net.minecraft.core.BlockPos.getZ(a) - net.minecraft.core.BlockPos.getZ(b));
    }

    /** Up to {@code count} of the posts, those nearest to the danger and at least three blocks apart. */
    static List<Long> posts(Collection<Long> standing, int dangerX, int dangerZ, int count) {
        List<Long> sorted = new ArrayList<>(standing);
        sorted.sort(java.util.Comparator.comparingLong(pos -> {
            long dx = net.minecraft.core.BlockPos.getX(pos) - dangerX;
            long dz = net.minecraft.core.BlockPos.getZ(pos) - dangerZ;
            return dx * dx + dz * dz;
        }));
        Set<Long> out = new LinkedHashSet<>();
        for (long pos : sorted) {
            if (out.size() >= count) {
                break;
            }
            boolean apart = true;
            for (long other : out) {
                apart &= Math.abs(net.minecraft.core.BlockPos.getX(pos) - net.minecraft.core.BlockPos.getX(other))
                        + Math.abs(net.minecraft.core.BlockPos.getZ(pos) - net.minecraft.core.BlockPos.getZ(other)) >= 3;
            }
            if (apart) {
                out.add(pos);
            }
        }
        return List.copyOf(out);
    }
}
