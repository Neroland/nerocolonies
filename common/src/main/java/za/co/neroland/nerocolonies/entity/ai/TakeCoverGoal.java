package za.co.neroland.nerocolonies.entity.ai;

import net.minecraft.core.BlockPos;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.walls.Alarm;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.NeranStatus;

/** Going indoors while the alarm bell rings (since 2.0.0). Guards and sleepers stay where they are. */
public class TakeCoverGoal extends WalkToGoal {

    public TakeCoverGoal(ColonistEntity colonist, double speed) {
        super(colonist, speed, 1.0D);
    }

    @Override
    @Nullable
    protected BlockPos target() {
        return Alarm.shelter(this.colonist);
    }

    @Override
    protected boolean wanted() {
        return this.colonist.phase() != DayCycle.Phase.SLEEP && Alarm.indoors(this.colonist)
                && Alarm.calls(this.colonist);
    }

    @Override
    protected NeranStatus walkingStatus() {
        return NeranStatus.SHELTERING;
    }

    @Override
    protected void gaveUp() {
        Alarm.noCover(this.colonist);
    }
}
