package za.co.neroland.nerocolonies.entity.ai;

import java.util.EnumSet;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.goal.Goal;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.tour.Tours;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.NeranStatus;
import za.co.neroland.nerocolonies.entity.ai.profession.WorkLedger;

/**
 * Shows somebody around (since 2.0.0): walks ahead to the next stop, waits for a guest who falls behind and points at
 * what is there. Where to is {@link Tours}' business. Work stops for it, and the colony cycle covers for the guide.
 */
public class TourGoal extends WalkToGoal {

    private static final int POINT_EVERY = 50;

    private int ticks;
    private boolean standing;

    public TourGoal(ColonistEntity neran, double speed) {
        super(neran, speed, 4.0D);
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    @Nullable
    protected BlockPos target() {
        Tours.Job job = Tours.job(this.colonist);
        return job == null ? null : job.stand();
    }

    @Override
    protected boolean wanted() {
        return Tours.guiding(this.colonist);
    }

    @Override
    protected NeranStatus walkingStatus() {
        return NeranStatus.GUIDING;
    }

    @Override
    public boolean canUse() {
        return wanted();
    }

    @Override
    public boolean canContinueToUse() {
        return wanted();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        super.start();
        this.ticks = 0;
        WorkLedger.note(this.colonist, WorkLedger.Task.GUIDING, WorkLedger.Result.NONE, false);
    }

    @Override
    public void stop() {
        super.stop();
        if (this.colonist.status() == NeranStatus.GUIDING || this.colonist.status() == NeranStatus.NO_PATH) {
            this.colonist.setStatus(NeranStatus.NONE);
        }
        if (this.colonist.task() == WorkLedger.Task.GUIDING) {
            WorkLedger.note(this.colonist, WorkLedger.Task.IDLE, WorkLedger.Result.NONE, false);
        }
    }

    @Override
    public void tick() {
        Tours.Job job = Tours.job(this.colonist);
        if (job == null) {
            return;
        }
        this.ticks++;
        BlockPos feet = this.colonist.blockPosition();
        boolean arrived = feet.distSqr(job.stand()) <= 4.0D;
        if (!arrived && !job.waiting()) {
            this.standing = false;
            // The walking goal counts in half steps; see WalkToGoal.
            if (this.ticks % 2 == 0) {
                super.tick();
            }
            if (this.colonist.status() == NeranStatus.NO_PATH) {
                this.colonist.setStatus(NeranStatus.GUIDING);
            }
            return;
        }
        if (!this.standing) {
            this.standing = true;
            this.colonist.getNavigation().stop();
        }
        boolean points = job.here() && this.ticks % POINT_EVERY < 30;
        Entity guest = job.guest();
        if (points || guest == null) {
            this.colonist.getLookControl().setLookAt(job.look().getX() + 0.5D,
                    job.look().getY() + Math.min(3.0D, job.top() / 2.0D + 0.5D), job.look().getZ() + 0.5D);
        } else {
            this.colonist.getLookControl().setLookAt(guest, 30.0F, 30.0F);
        }
        if (job.here() && this.ticks % POINT_EVERY == 8 || job.waiting() && this.ticks % 40 == 8) {
            //? if >=26.3 {
            this.colonist.swing(InteractionHand.MAIN_HAND,
                    net.minecraft.world.item.component.SwingAnimation.DEFAULT);
            //?} else {
            /*this.colonist.swing(InteractionHand.MAIN_HAND);
            *///?}
        }
    }
}
