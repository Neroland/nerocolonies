package za.co.neroland.nerocolonies.colony.mine;

import java.util.Collection;
import java.util.List;

/** Where a mine's lift goes next (since 2.0.0). Stops and calls are depths below the surface. */
public final class LiftRules {

    /** Blocks a tick. */
    public static final double SPEED = 0.25D;
    /** How long the lift waits at a stop on the way when somebody rides. */
    public static final int WAIT_TICKS = 60;
    public static final int SEATS = 4;

    private LiftRules() {
    }

    /**
     * The next stop to go to: on in the same direction while somebody wants a stop there, else back the other way.
     *
     * @param heading 1 on the way down, -1 on the way up, 0 standing
     * @return a depth, or -1 when nobody wants anything
     */
    public static int next(Collection<Integer> wanted, double at, int heading) {
        int ahead = nearest(wanted, at, heading == 0 ? 1 : heading);
        int back = nearest(wanted, at, heading == 0 ? -1 : -heading);
        if (ahead < 0 || back < 0) {
            return Math.max(ahead, back);
        }
        if (heading == 0) {
            return Math.abs(ahead - at) <= Math.abs(back - at) ? ahead : back;
        }
        return ahead;
    }

    private static int nearest(Collection<Integer> wanted, double at, int way) {
        int best = -1;
        for (int stop : wanted) {
            double distance = (stop - at) * way;
            if (distance > -0.01D && (best < 0 || Math.abs(stop - at) < Math.abs(best - at))) {
                best = stop;
            }
        }
        return best;
    }

    /** Which way a person who gets on wants to go: down from the top, up from the bottom, else as they look. */
    public static int way(List<Integer> stops, int at, boolean looksDown) {
        if (stops.isEmpty() || at <= stops.get(0)) {
            return 1;
        }
        return at >= stops.get(stops.size() - 1) ? -1 : looksDown ? 1 : -1;
    }

    /** The last stop that way: where the ride ends. */
    public static int end(List<Integer> stops, int way) {
        return stops.isEmpty() ? 0 : way > 0 ? stops.get(stops.size() - 1) : stops.get(0);
    }

    /** The stop nearest to a place in the shaft, where somebody who gets off on the way is put down. */
    public static int closest(List<Integer> stops, double at) {
        int best = 0;
        for (int stop : stops) {
            if (Math.abs(stop - at) < Math.abs(best - at)) {
                best = stop;
            }
        }
        return best;
    }

    /** One tick of movement towards a stop. */
    public static double move(double at, int target) {
        double left = target - at;
        return Math.abs(left) <= SPEED ? target : at + Math.signum(left) * SPEED;
    }
}
