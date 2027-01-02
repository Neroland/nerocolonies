package za.co.neroland.nerocolonies.entity.ai;

import net.minecraft.core.BlockPos;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.walls.Alarm;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.NeranStatus;

/** A Guard going to its place on the wall while the alarm bell rings (since 2.0.0). It fights only what it always may. */
public class ManWallGoal extends WalkToGoal {

    public ManWallGoal(ColonistEntity colonist, double speed) {
        super(colonist, speed, 1.0D);
    }

    @Override
    @Nullable
    protected BlockPos target() {
        return Alarm.wayToPost(this.colonist);
    }

    @Override
    protected boolean wanted() {
        return this.colonist.isGuard() && Alarm.calls(this.colonist);
    }

    @Override
    protected NeranStatus walkingStatus() {
        return NeranStatus.ON_WALL;
    }

    @Override
    protected void gaveUp() {
        Alarm.unreachable(this.colonist);
    }
}
