package za.co.neroland.nerocolonies.entity.ai.nav;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;

import za.co.neroland.nerocolonies.colony.LongWay;

/**
 * Neran ground navigation: opens and passes wooden doors, plans through the doors other mods list in
 * {@code nerocolonies:neran_doors} ({@link NeranNodeEvaluator}), floats in water rather than drowning on a
 * path, and searches a little harder than a vanilla mob so a path across a busy colony is found
 * instead of truncated. A Neran that gets no nearer by itself is led the long way round over the colony's paths and
 * stairways ({@link LongWay}, since 2.0.0), one place after the other, whichever goal it walks for. Everything else is
 * vanilla.
 */
public class NeranNavigation extends GroundPathNavigation {

    /** Node budget multiplier: 1.5× vanilla, enough for a cluttered claim without being a TPS risk. */
    private static final float VISITED_NODES_MULTIPLIER = 1.5F;

    /** Ticks before a Neran asks for a long way again. */
    private static final int ASK_AGAIN = 100;

    /** Ticks after which a long way is forgotten: something has been built on it by then, or it is not needed. */
    private static final int KEEPS = 2_400;

    /** A path of its own that ends this near (squared) leads nowhere. */
    private static final double NOWHERE_SQR = 9.0D;

    /** Places this near (squared) are the same place to walk to, or have been reached. */
    private static final double SAME_SQR = 16.0D;
    private static final double THERE_SQR = 4.0D;

    /** Further (squared) from the next place than this, the Neran has been taken off its way. */
    private static final double LOST_SQR = 576.0D;

    /** What one place still ahead counts in {@link #left}: more than any distance within a claim. */
    private static final double PLACE = 1_000_000.0D;

    private List<BlockPos> way = List.of();
    private int next;
    private BlockPos wayTo = BlockPos.ZERO;
    private boolean wayIsNew;
    private long asked = Long.MIN_VALUE;

    @SuppressWarnings("this-escape") // configuring our own evaluator in the constructor is the vanilla pattern
    public NeranNavigation(Mob mob, Level level) {
        super(mob, level);
        this.setCanOpenDoors(true);
        this.setCanFloat(true);
        this.setMaxVisitedNodesMultiplier(VISITED_NODES_MULTIPLIER);
        this.getNodeEvaluator().setCanPassDoors(true);
    }

    /** Vanilla's ground path finder over {@link NeranNodeEvaluator} (called from the super constructor). */
    @Override
    protected PathFinder createPathFinder(int maxVisitedNodes) {
        this.nodeEvaluator = new NeranNodeEvaluator();
        this.nodeEvaluator.setCanPassDoors(true);
        return new PathFinder(this.nodeEvaluator, maxVisitedNodes);
    }

    @Override
    public boolean moveTo(double x, double y, double z, double speed) {
        BlockPos to = BlockPos.containing(x, y, z);
        if (onTheWay(to)) {
            return follow(speed);
        }
        boolean found = super.moveTo(x, y, z, speed);
        return ask(to) ? follow(speed) : found;
    }

    /**
     * How far it still is, for a {@link StuckDetector}: the squared distance, and on a long way more for every place
     * still ahead, because the way may lead off from the target at first. A way just found starts the count anew.
     */
    public static double left(Mob mob, StuckDetector detector, double distanceSqr) {
        if (!(mob.getNavigation() instanceof NeranNavigation walk) || walk.way.isEmpty()) {
            return distanceSqr;
        }
        if (walk.wayIsNew) {
            walk.wayIsNew = false;
            detector.arrived();
        }
        return (walk.way.size() - walk.next) * PLACE + mob.blockPosition().distSqr(walk.way.get(walk.next));
    }

    private boolean onTheWay(BlockPos to) {
        if (this.way.isEmpty()) {
            return false;
        }
        BlockPos here = this.mob.blockPosition();
        if (this.level.getGameTime() - this.asked > KEEPS || to.distSqr(this.wayTo) > SAME_SQR
                || here.distSqr(this.way.get(this.next)) > LOST_SQR) {
            this.way = List.of();
            return false;
        }
        while (here.distSqr(this.way.get(this.next)) <= THERE_SQR) {
            if (++this.next >= this.way.size()) {
                this.way = List.of();
                return false;
            }
        }
        return true;
    }

    private boolean follow(double speed) {
        BlockPos place = this.way.get(this.next);
        BlockPos heading = getTargetPos();
        if (isInProgress() && place.equals(heading)) {
            return true;
        }
        return super.moveTo(place.getX() + 0.5D, place.getY(), place.getZ() + 0.5D, speed);
    }

    /** Asks for a long way when the Neran's own path ends about where it stands. */
    private boolean ask(BlockPos to) {
        if (!(this.level instanceof ServerLevel server) || !this.mob.onGround()) {
            return false;
        }
        BlockPos here = this.mob.blockPosition();
        Path path = getPath();
        if (path != null && (path.canReach() || path.getEndNode() != null
                && path.getEndNode().asBlockPos().distSqr(here) > NOWHERE_SQR) || here.distSqr(to) <= THERE_SQR) {
            return false;
        }
        long now = server.getGameTime();
        if (this.asked != Long.MIN_VALUE && now >= this.asked && now - this.asked < ASK_AGAIN) {
            return false;
        }
        List<BlockPos> found = LongWay.find(server, here, to);
        if (found == null) {
            return false;
        }
        this.asked = now;
        this.way = found;
        this.next = 0;
        this.wayTo = to;
        this.wayIsNew = true;
        return onTheWay(to);
    }
}
