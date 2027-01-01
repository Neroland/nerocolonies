package za.co.neroland.nerocolonies.entity.ai;

import java.util.EnumSet;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.mine.ColonyMines;
import za.co.neroland.nerocolonies.colony.mine.Mine;
import za.co.neroland.nerocolonies.colony.mine.MineSites;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.MineLiftEntity;
import za.co.neroland.nerocolonies.entity.ai.profession.MineWork;

/**
 * Brings a Neran up from the Deep Mine when it has nothing to do down there: after work, when the mine is stopped,
 * or when somebody who is no Miner got in. It walks to the lift and rides up.
 */
public class LeaveMineGoal extends Goal {

    private static final int INTERVAL = 10;

    private final ColonistEntity neran;
    private int next;

    public LeaveMineGoal(ColonistEntity neran) {
        this.neran = neran;
        setFlags(EnumSet.of(Goal.Flag.MOVE));
    }

    @Nullable
    private Mine mine() {
        Colony colony = this.neran.colony();
        if (colony == null || !(this.neran.level() instanceof ServerLevel level)) {
            return null;
        }
        Mine mine = ColonyMines.get(level.getServer()).peek(colony.colonyId());
        return mine != null && (this.neran.getVehicle() instanceof MineLiftEntity || MineSites.inside(mine, this.neran))
                ? mine : null;
    }

    @Override
    public boolean canUse() {
        return mine() != null && !MineWork.onShift(this.neran);
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void start() {
        this.next = 0;
    }

    @Override
    public void tick() {
        Mine mine = mine();
        if (mine != null && --this.next <= 0) {
            this.next = adjustedTickDelay(INTERVAL);
            MineWork.leave(this.neran, mine);
        }
    }

    @Override
    public void stop() {
        this.neran.getNavigation().stop();
    }
}
