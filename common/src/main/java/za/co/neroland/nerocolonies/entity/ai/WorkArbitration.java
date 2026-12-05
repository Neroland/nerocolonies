package za.co.neroland.nerocolonies.entity.ai;

/**
 * Who may take the move flag on Minecraft 26.3.
 *
 * <p>{@code GoalSelector} starts a goal only when every flag it needs is free or held by a goal it
 * can replace. {@code WrappedGoal.canBeReplacedBy} replaces the holder only when the challenger's
 * priority number is <b>strictly lower</b>. Two goals registered at the same number never interrupt
 * each other. The walk-to-work goal and the work goal used to both be 2 and both take move, so once
 * the walk had started the work goal could not.
 */
public final class WorkArbitration {

    /** Higher than travel, so work can take move from the walk-to-station goal. */
    public static final int WORK = 1;

    /** Walk to the workplace, meals, gathering. */
    public static final int TRAVEL = 2;

    private WorkArbitration() {
    }

    /** Whether a goal at {@code challenger} may take a flag from a running goal at {@code incumbent}. */
    public static boolean preempts(int challenger, int incumbent) {
        return challenger < incumbent;
    }
}
