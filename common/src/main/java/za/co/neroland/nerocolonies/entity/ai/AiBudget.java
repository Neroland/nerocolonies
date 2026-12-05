package za.co.neroland.nerocolonies.entity.ai;

import za.co.neroland.nerocolonies.entity.ColonyLookup;

/**
 * The quiet-mode clock and the goal-selector tick it has to land on. Pure, so a loaded Neran can
 * be stepped without a world.
 *
 * <p>Vanilla {@code Mob.serverAiStep} runs a full {@code goalSelector.tick} (the pass that calls
 * {@code canUse}) when {@code tickCount + entityId} is even, and on the first tick. The other
 * ticks only keep goals that are already running. The presence check and this clock advance in
 * {@code customServerAiStep}, which that method calls <em>after</em> the selector.
 */
public final class AiBudget {

    /** How often a Neran looks for a nearby member, in game ticks. */
    public static final int PRESENCE_INTERVAL = 40;

    /** Game ticks between quiet pulses when no member is nearby. */
    public static final int QUIET_PERIOD = 8;

    /** How many game ticks a quiet pulse stays open. Long enough to meet a full selector tick. */
    public static final int QUIET_PULSE = 2;

    private AiBudget() {
    }

    /**
     * The clock. {@code memberNearby} starts true so the first selector tick, which runs before the
     * first presence check, is not already quiet.
     */
    public record State(boolean memberNearby, int presenceCountdown, int quietCountdown, int quietPulse) {

        public static State fresh() {
            return new State(true, 0, 0, 0);
        }

        /** Whether a new goal may start. A walk or a job already running does not ask this. */
        public boolean active() {
            return this.memberNearby || this.quietPulse > 0;
        }

        /** One {@code customServerAiStep}. {@code memberSeen} is the presence check's answer. */
        public State tick(boolean memberSeen) {
            int presence = this.presenceCountdown - 1;
            boolean member = this.memberNearby;
            if (presence <= 0) {
                presence = PRESENCE_INTERVAL;
                member = memberSeen;
            }
            int pulse = this.quietPulse;
            int quiet = this.quietCountdown;
            if (pulse > 0) {
                pulse--;
            } else {
                quiet--;
                if (quiet <= 0) {
                    quiet = QUIET_PERIOD;
                    pulse = QUIET_PULSE;
                }
            }
            return new State(member, presence, quiet, pulse);
        }
    }

    /**
     * Whether this game tick runs {@code goalSelector.tick} rather than only the goals already
     * running. {@code tickCount} is the value {@code Mob.serverAiStep} sees, already incremented
     * for this tick.
     */
    public static boolean fullSelectorTick(int tickCount, int entityId) {
        return tickCount <= 1 || Math.floorMod(tickCount + entityId, 2) == 0;
    }

    /**
     * Why the quiet budget is closed, once the work checks themselves have passed. A missing colony
     * is named on its own; a radius of 0 never sees a member; otherwise the nearest member's
     * distance is included. {@code nearestBlocks} below 0 means nobody on the member list is in
     * this dimension.
     */
    public static String quietReason(boolean noAi, int radius, boolean colonyKnown, int nearestBlocks) {
        if (noAi) {
            return "no ai";
        }
        if (!colonyKnown) {
            return "no colony";
        }
        if (radius <= 0) {
            return "ai radius 0";
        }
        if (nearestBlocks < 0) {
            return "no member in " + radius;
        }
        return "no member in " + radius + ", nearest " + nearestBlocks;
    }

    /**
     * Whether the work goal is running after {@code ticks} game ticks for a Neran that already has
     * a job and is at its post. {@code cachedAt} is the colony-cache stamp ({@link ColonyLookup#UNSEEN}
     * on a fresh load). The colony is resolved when that cache is due, which is what {@code canUse}
     * does, and the budget advances afterwards.
     *
     * @param colonyInWorld the id maps to a colony record
     * @param memberInRange an owner or access-list member is inside the active radius
     */
    public static boolean workRunning(int ticks, int entityId, long cachedAt, boolean colonyInWorld,
            boolean memberInRange) {
        State state = State.fresh();
        long cached = cachedAt;
        boolean haveColony = false;
        boolean running = false;
        int steps = Math.max(0, ticks);
        for (int tickCount = 1; tickCount <= steps; tickCount++) {
            if (ColonyLookup.due(cached, tickCount, ColonyLookup.CACHE_TICKS)) {
                haveColony = colonyInWorld;
                cached = tickCount;
            }
            if (running) {
                running = haveColony;
            } else if (fullSelectorTick(tickCount, entityId) && state.active() && haveColony) {
                running = true;
            }
            state = state.tick(haveColony && memberInRange);
        }
        return running;
    }
}
