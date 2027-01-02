package za.co.neroland.nerocolonies.colony.walls;

import java.util.Collection;

/** The pure rules of the alarm bell (since 2.0.0): when it rings by itself and when the danger is over. */
public final class AlarmRules {

    /** An alarm lasts at least this long, so Nerans don't turn round on the doorstep. */
    static final int LEAST = 400;
    /** How long nothing may have been seen before the all clear. */
    static final int QUIET = 200;
    /** The same when a player rang and nothing was seen at all. */
    static final int QUIET_BY_HAND = 1200;
    /** After an alarm that ran into its longest time the bell leaves the colony alone for a while. */
    static final int REST = 2400;
    /** Mobs this close to something the colony built count; those far out in the claim do not. */
    static final int NEAR = 12;
    /** Titans and raiders are noticed this far outside the claim. */
    static final int BEYOND = 24;

    private AlarmRules() {
    }

    /** Whether enough was seen for the bell to ring by itself. */
    static boolean rings(int mobs, int threshold, boolean raiders, boolean enemyPlayer) {
        return raiders || enemyPlayer || mobs >= Math.max(1, threshold);
    }

    /**
     * Whether the all clear is due.
     *
     * @param lastDanger when something dangerous was last seen, or a time before {@code since} when nothing was
     */
    static boolean over(long now, long since, long lastDanger, boolean byHand, int longest) {
        long age = now - since;
        if (age < 0 || age >= longest) {
            return true;
        }
        boolean seen = lastDanger >= since;
        int quiet = byHand && !seen ? QUIET_BY_HAND : QUIET;
        return age >= LEAST && now - Math.max(since, lastDanger) >= quiet;
    }

    /** Whether the bell still rests after an alarm that took too long. */
    static boolean resting(long now, long until) {
        return now < until && until - now <= REST;
    }

    /** Whether a column is within {@code reach} of any of the boxes. */
    static boolean near(Collection<WallRules.Box> boxes, int x, int z, int reach) {
        for (WallRules.Box box : boxes) {
            if (x >= box.minX() - reach && x <= box.maxX() + reach && z >= box.minZ() - reach
                    && z <= box.maxZ() + reach) {
                return true;
            }
        }
        return false;
    }
}
