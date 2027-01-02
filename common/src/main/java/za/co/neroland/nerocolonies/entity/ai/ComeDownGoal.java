package za.co.neroland.nerocolonies.entity.ai;

import net.minecraft.core.BlockPos;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.walls.Alarm;
import za.co.neroland.nerocolonies.entity.ColonistEntity;

/** A Guard coming down from the wall by the nearest steps once nothing calls it up there (since 2.0.0). */
public class ComeDownGoal extends WalkToGoal {

    /** The foot of the steps it is on its way to. */
    @Nullable
    private BlockPos foot;

    public ComeDownGoal(ColonistEntity colonist, double speed) {
        super(colonist, speed, 1.0D);
    }

    @Override
    public boolean canUse() {
        this.foot = null;
        return super.canUse();
    }

    @Override
    @Nullable
    protected BlockPos target() {
        if (this.foot == null) {
            this.foot = Alarm.wayDown(this.colonist);
        }
        return this.foot;
    }

    @Override
    protected boolean wanted() {
        return this.colonist.isGuard() && this.colonist.getTarget() == null && !Alarm.calls(this.colonist);
    }

    @Override
    public void stop() {
        super.stop();
        this.foot = null;
    }
}
