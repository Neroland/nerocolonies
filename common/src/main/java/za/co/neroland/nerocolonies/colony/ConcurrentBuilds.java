package za.co.neroland.nerocolonies.colony;

import java.util.List;

/**
 * How many buildings a colony works on at once (since 1.0.3), and who goes where.
 *
 * <p>A colony with no professional Builder works one site, as it always has. Each Builder lets it keep
 * one site going, up to {@code maxConcurrentBuilds}. Buildings still start in queue order (hand-placed
 * plans, then upgrades, then the colony's own pick), and the next one starts only once every build
 * already under way has been started, so a building never waits behind one that started after it.
 * Builders are spread over the sites in turn: Builder {@code k} works site {@code k mod n}.
 *
 * <p>Pure: no level, no server. Unit-tested.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> nothing player-shaped. Counts and indices only.
 */
public final class ConcurrentBuilds {

    /** The hard ceiling on builds under way per colony, whatever the config says. */
    public static final int MAX_SITES = 8;

    private ConcurrentBuilds() {
    }

    /**
     * How many sites a colony may keep going: one per professional Builder, never fewer than one and never
     * more than {@code cap} (itself held to 1..{@link #MAX_SITES}).
     */
    public static int allowedSites(int builders, int cap) {
        int ceiling = Math.clamp(cap, 1, MAX_SITES);
        return Math.clamp(builders, 1, ceiling);
    }

    /** Whether a build has been started: at least one of its cells has been worked. */
    public static boolean started(int cursor, int total) {
        return total > 0 && cursor > 0;
    }

    /**
     * Whether another building may start now: always when nothing is under way; otherwise only while there
     * is room for another site and every build under way has been started.
     *
     * @param startedFlags one entry per build under way, whether it has been started
     */
    public static boolean mayStartAnother(List<Boolean> startedFlags, int allowed) {
        if (startedFlags.isEmpty()) {
            return true;
        }
        if (startedFlags.size() >= Math.max(1, allowed)) {
            return false;
        }
        for (boolean started : startedFlags) {
            if (!started) {
                return false;
            }
        }
        return true;
    }

    /** The site (index among the builds under way) the {@code k}-th Builder works, or -1 with no site. */
    public static int siteFor(int k, int sites) {
        return sites <= 0 || k < 0 ? -1 : k % sites;
    }
}
