package za.co.neroland.nerocolonies.entity.ai.profession;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * How the working trades share a tick: who is due, how a missing tool slows them, and which trades
 * a server has switched off. Pure, so the staggering and the config text are unit-tested.
 *
 * <p>A Neran works once per interval, on the tick {@code gameTime % interval == id % interval}, so a
 * colony's Nerans do not all scan the world on the same tick. The interval is the work stroke
 * (one second) multiplied when the trade needs a tool and the Neran has none.
 */
public final class JobSchedule {

    /** Search radius passed to a trade when the config leaves the trade's own radius alone. */
    public static final int RADIUS_UNSET = 0;

    /** The largest search cube a trade may scan in one sweep. */
    public static final int SCAN_CAP = 12;

    private JobSchedule() {
    }

    /**
     * Whether this Neran should take a work stroke now. {@code interval} of 1 is every tick.
     * Negative times are treated as zero.
     */
    public static boolean due(int key, long gameTime, int interval) {
        int span = Math.max(1, interval);
        if (span == 1) {
            return true;
        }
        long time = gameTime < 0L ? 0L : gameTime;
        return Math.floorMod(time, span) == Math.floorMod(key, span);
    }

    /**
     * The stroke interval. With a tool (or a trade that needs none) it is {@code baseInterval}.
     * Without a tool it is {@code baseInterval * untooledPace}, at least the base.
     */
    public static int pace(boolean hasTool, int baseInterval, int untooledPace) {
        int base = Math.max(1, baseInterval);
        if (hasTool) {
            return base;
        }
        int pace = Math.max(1, untooledPace);
        long scaled = (long) base * (long) pace;
        return scaled > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) scaled;
    }

    /**
     * The radius a Farmer or Forester searches. {@code configured} of {@link #RADIUS_UNSET} keeps
     * the larger of the profession radius and {@code builtIn} (a Forester's 20, a Farmer's 0).
     * Any other configured value replaces both, clamped to 1..32.
     */
    public static int searchRadius(int professionRadius, int configured, int builtIn) {
        if (configured > RADIUS_UNSET) {
            return Math.max(1, Math.min(32, configured));
        }
        return Math.max(1, Math.max(professionRadius, builtIn));
    }

    /** The radius actually scanned, never past {@link #SCAN_CAP}. */
    public static int scanRadius(int radius) {
        return Math.min(Math.max(radius, 0), SCAN_CAP);
    }

    /**
     * Profession paths named in {@code raw} ({@code miner, forester} or {@code nerocolonies:miner}).
     * Blank pieces are ignored. The match is the path only, in lower case.
     */
    public static Set<String> disabled(String raw) {
        if (raw == null || raw.isBlank()) {
            return Set.of();
        }
        Set<String> out = new LinkedHashSet<>();
        for (String part : raw.split(",")) {
            String path = part.trim().toLowerCase(Locale.ROOT);
            if (path.isEmpty() || path.length() > 64 || path.indexOf(' ') >= 0) {
                continue;
            }
            int colon = path.lastIndexOf(':');
            if (colon >= 0) {
                path = path.substring(colon + 1);
            }
            if (!path.isEmpty()) {
                out.add(path);
            }
        }
        return Set.copyOf(out);
    }

    /** Whether a behaviour path is allowed to work. A null path is allowed. */
    public static boolean allows(String behaviourPath, String disabledRaw) {
        if (behaviourPath == null || behaviourPath.isBlank()) {
            return true;
        }
        String path = behaviourPath.toLowerCase(Locale.ROOT);
        int colon = path.lastIndexOf(':');
        if (colon >= 0) {
            path = path.substring(colon + 1);
        }
        return !disabled(disabledRaw).contains(path);
    }
}
