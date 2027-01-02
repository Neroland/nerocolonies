package za.co.neroland.nerocolonies.colony.streets;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Paths;

/**
 * Where a tram line runs, where its car is, which stop is next and when a ride is worth it (since 2.0.0).
 *
 * <p>Pure: no level, no server. Unit-tested.
 */
public final class TramRules {

    /** Blocks a tick at full speed: eight blocks a second. */
    public static final double SPEED = 0.4D;

    /** Ticks a car stands at a stop. */
    public static final int DWELL = 60;

    /** Ticks a Neran takes for one block on a path, and a little for the corners. */
    static final double WALK_TICKS = 8.0D;

    /** Half the distance between the two axles of a car. */
    public static final double AXLE = 1.3D;

    public static final int SEATS = 8;

    private static final int COST_WAY = 2;
    private static final int COST_GROUND = 6;
    private static final int COST_TURN = 8;
    private static final int COST_RAMP = 3;

    private TramRules() {
    }

    /** The ground a line is looked for on. */
    public interface Ground {

        /** The height of the walking surface without any stair or ramp on it, or {@link Paths#UNUSABLE}. */
        int heightAt(int x, int z);

        /** Whether the column is a street, a path or a bridge. */
        boolean isWay(int x, int z);
    }

    /** One column of a line being looked for. */
    public record Cell(int x, int z, int height) {
    }

    /**
     * One block of track.
     *
     * @param y the height of the block itself; the car's wheels are on its top
     */
    public record Rail(int x, int y, int z, TrackShape shape) {

        /** The height of the rails at the side {@code turn} of the block. */
        public int edge(int turn) {
            return this.shape.ramp() && this.shape.from() == turn ? this.y : this.y + 1;
        }

        public double middle() {
            return this.shape.ramp() ? this.y + 0.5D : this.y + 1.0D;
        }
    }

    /** A place on the line with the way the car looks there. */
    public record Place(double x, double y, double z, float yaw, float pitch) {
    }

    /**
     * Looks for the way of a line from one stop to the next. Track cannot turn on a ramp, and a car never turns
     * round on the spot, so the way may not start back where the line came from.
     *
     * @param came the way the line arrived at the start, or {@link Turn#FLAT} at its first stop
     * @param used packed columns the line already runs through
     */
    public static List<Cell> route(Ground ground, int sx, int sz, int gx, int gz, int came, Set<Long> used, int minX,
            int minZ, int maxX, int maxZ, int nodeCap) {
        int startHeight = ground.heightAt(sx, sz);
        if (startHeight == Paths.UNUSABLE || ground.heightAt(gx, gz) == Paths.UNUSABLE) {
            return List.of();
        }
        Map<Long, Integer> best = new HashMap<>();
        PriorityQueue<Node> open = new PriorityQueue<>((a, b) -> {
            int byTotal = Integer.compare(a.cost + a.estimate, b.cost + b.estimate);
            return byTotal != 0 ? byTotal : Long.compare(a.sequence, b.sequence);
        });
        long sequence = 0L;
        open.add(new Node(sx, sz, startHeight, came, false, 0, far(sx, sz, gx, gz), null, sequence++));
        int expanded = 0;
        while (!open.isEmpty()) {
            Node now = open.poll();
            Integer known = best.get(now.key());
            if (known != null && known < now.cost) {
                continue;
            }
            if (now.x == gx && now.z == gz && !now.ramp) {
                return unwind(now);
            }
            if (++expanded > nodeCap) {
                return List.of();
            }
            for (int turn = 0; turn < 4; turn++) {
                if (now.turn != Turn.FLAT && turn == Turn.opposite(now.turn) || now.ramp && turn != now.turn) {
                    continue;
                }
                int x = now.x + Turn.dx(turn);
                int z = now.z + Turn.dz(turn);
                if (x < minX || x > maxX || z < minZ || z > maxZ || used.contains(Paths.pack(x, z))
                        || now.crosses(x, z)) {
                    continue;
                }
                int height = ground.heightAt(x, z);
                if (height == Paths.UNUSABLE || Math.abs(height - now.height) > 1) {
                    continue;
                }
                boolean up = height > now.height;
                if (up && (now.parent == null || now.ramp || turn != now.turn)) {
                    continue; // the block before a rise becomes the ramp: it must be straight, flat and no stop
                }
                int cost = now.cost + (ground.isWay(x, z) ? COST_WAY : COST_GROUND)
                        + (now.turn != Turn.FLAT && now.turn != turn ? COST_TURN : 0)
                        + (height != now.height ? COST_RAMP : 0);
                Node next = new Node(x, z, height, turn, height < now.height, cost, far(x, z, gx, gz) * COST_WAY, now,
                        sequence++);
                Integer before = best.get(next.key());
                if (before == null || before > cost) {
                    best.put(next.key(), cost);
                    open.add(next);
                }
            }
        }
        return List.of();
    }

    private static int far(int x, int z, int gx, int gz) {
        return Math.abs(x - gx) + Math.abs(z - gz);
    }

    private static List<Cell> unwind(Node end) {
        List<Cell> out = new ArrayList<>();
        for (Node node = end; node != null; node = node.parent) {
            out.add(new Cell(node.x, node.z, node.height));
        }
        Collections.reverse(out);
        return out;
    }

    /** The track for a way: a ramp before every rise, a corner at every turn, straight track elsewhere. */
    public static List<Rail> lay(List<Cell> way) {
        List<Rail> out = new ArrayList<>(way.size());
        for (int i = 0; i < way.size(); i++) {
            Cell cell = way.get(i);
            int in = i > 0 ? Turn.between(way.get(i - 1).x(), way.get(i - 1).z(), cell.x(), cell.z()) : Turn.FLAT;
            int on = i + 1 < way.size()
                    ? Turn.between(cell.x(), cell.z(), way.get(i + 1).x(), way.get(i + 1).z()) : Turn.FLAT;
            if (on != Turn.FLAT && way.get(i + 1).height() > cell.height()) {
                out.add(new Rail(cell.x(), cell.height(), cell.z(), TrackShape.up(on)));
            } else if (in != Turn.FLAT && way.get(i - 1).height() > cell.height()) {
                out.add(new Rail(cell.x(), cell.height(), cell.z(), TrackShape.up(Turn.opposite(in))));
            } else {
                int a = in == Turn.FLAT ? Turn.opposite(on == Turn.FLAT ? Turn.NORTH : on) : Turn.opposite(in);
                int b = on == Turn.FLAT ? Turn.opposite(a) : on;
                out.add(new Rail(cell.x(), cell.height() - 1, cell.z(), TrackShape.joining(a, b)));
            }
        }
        return List.copyOf(out);
    }

    /** The point on the rails at distance {@code s}; block {@code i} of the line has its middle at {@code i}. */
    public static double[] point(List<Rail> line, double s) {
        int last = line.size() - 1;
        int i = (int) Math.max(0, Math.min(last, Math.round(s)));
        Rail rail = line.get(i);
        double t = s - i; // beyond the ends of the line it simply goes straight on
        int out = i < last ? Turn.between(rail.x(), rail.z(), line.get(i + 1).x(), line.get(i + 1).z())
                : i > 0 ? Turn.between(line.get(i - 1).x(), line.get(i - 1).z(), rail.x(), rail.z()) : Turn.SOUTH;
        int in = i > 0 ? Turn.between(line.get(i - 1).x(), line.get(i - 1).z(), rail.x(), rail.z()) : out;
        double low = rail.edge(Turn.opposite(in));
        double high = rail.edge(out);
        double y = low + (high - low) * Math.max(0.0D, Math.min(1.0D, t + 0.5D));
        double cx = rail.x() + 0.5D;
        double cz = rail.z() + 0.5D;
        if (in == out || Math.abs(t) > 0.5D) {
            int turn = t < 0.0D ? in : out;
            return new double[] {cx + Turn.dx(turn) * t, y, cz + Turn.dz(turn) * t};
        }
        double k = t + 0.5D;
        double a = (1.0D - k) * (1.0D - k) * 0.5D;
        double b = k * k * 0.5D;
        return new double[] {cx - Turn.dx(in) * a + Turn.dx(out) * b, y, cz - Turn.dz(in) * a + Turn.dz(out) * b};
    }

    /** Where a car stands whose middle is at {@code s}: between its two axles, looking along the line. */
    public static Place place(List<Rail> line, double s) {
        double[] back = point(line, s - AXLE);
        double[] front = point(line, s + AXLE);
        double dx = front[0] - back[0];
        double dy = front[1] - back[1];
        double dz = front[2] - back[2];
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        return new Place((front[0] + back[0]) / 2.0D, (front[1] + back[1]) / 2.0D, (front[2] + back[2]) / 2.0D, yaw,
                pitch);
    }

    /**
     * Which way the car goes next: 1 on to the following stop, -1 back to the one before, 0 to rest where it is.
     *
     * @param wanted per stop, whether somebody waits there or rides there
     * @param roam   whether a player is aboard, whose stop nobody knows: the car then runs the whole line
     */
    public static int next(int at, int heading, boolean[] wanted, boolean roam) {
        int ahead = heading >= 0 ? 1 : -1;
        boolean onwards = at + ahead >= 0 && at + ahead < wanted.length;
        if (wants(wanted, at, ahead) || roam && onwards) {
            return ahead;
        }
        if (wants(wanted, at, -ahead) || roam && at - ahead >= 0 && at - ahead < wanted.length) {
            return -ahead;
        }
        return 0;
    }

    /** Where a new stop goes among the others so that the line grows least: an index from 0 to the list's size. */
    public static int insertAt(List<int[]> stops, int x, int z) {
        int best = stops.size();
        int least = Integer.MAX_VALUE;
        for (int i = stops.size(); i >= 0; i--) {
            int[] before = i > 0 ? stops.get(i - 1) : null;
            int[] after = i < stops.size() ? stops.get(i) : null;
            int more = (before == null ? 0 : far(before[0], before[1], x, z))
                    + (after == null ? 0 : far(x, z, after[0], after[1]))
                    - (before == null || after == null ? 0 : far(before[0], before[1], after[0], after[1]));
            if (more < least) {
                least = more;
                best = i;
            }
        }
        return best;
    }

    private static boolean wants(boolean[] wanted, int at, int way) {
        for (int i = at + way; i >= 0 && i < wanted.length; i += way) {
            if (wanted[i]) {
                return true;
            }
        }
        return false;
    }

    /**
     * How many ticks a ride saves over walking; negative when walking is quicker.
     *
     * @param walk    blocks to walk all the way
     * @param toStop  blocks to the stop where the ride starts
     * @param carFar  blocks of line between the car and that stop
     * @param ride    blocks of line between the two stops
     * @param between stops on the way where the car stands as well
     * @param toGoal  blocks to walk from the last stop
     */
    public static double saved(double walk, double toStop, double carFar, double ride, int between, double toGoal) {
        double walking = walk * WALK_TICKS;
        double coming = Math.max(toStop * WALK_TICKS, carFar / SPEED);
        return walking - (coming + DWELL + ride / SPEED + between * (double) DWELL + toGoal * WALK_TICKS);
    }

    private static final class Node {
        final int x;
        final int z;
        final int height;
        final int turn;
        final boolean ramp;
        final int cost;
        final int estimate;
        @Nullable
        final Node parent;
        final long sequence;

        Node(int x, int z, int height, int turn, boolean ramp, int cost, int estimate, @Nullable Node parent,
                long sequence) {
            this.x = x;
            this.z = z;
            this.height = height;
            this.turn = turn;
            this.ramp = ramp;
            this.cost = cost;
            this.estimate = estimate;
            this.parent = parent;
            this.sequence = sequence;
        }

        long key() {
            // Columns fit in 26 bits each, as in a block position; the rest tells the way in and the ramp.
            return ((long) (this.x & 0x3FFFFFF) << 30) | ((long) (this.z & 0x3FFFFFF) << 4)
                    | (long) (this.turn + 1) << 1 | (this.ramp ? 1L : 0L);
        }

        /** Whether the way already ran through this column. Looks back only as far as a loop can be short. */
        boolean crosses(int cx, int cz) {
            int steps = 0;
            for (Node node = this; node != null && steps < 64; node = node.parent, steps++) {
                if (node.x == cx && node.z == cz) {
                    return true;
                }
            }
            return false;
        }
    }
}
