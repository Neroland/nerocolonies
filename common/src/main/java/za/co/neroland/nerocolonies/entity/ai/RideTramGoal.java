package za.co.neroland.nerocolonies.entity.ai;

import java.util.EnumSet;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.streets.Trams;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.TramEntity;
import za.co.neroland.nerocolonies.entity.ai.profession.WorkMemory;

/**
 * Takes the colony's tram to work or home when that is quicker than walking (since 2.0.0): walk to the stop, wait,
 * get on, and get off where {@link Trams} says so. When the tram does not come in time the Neran walks after all.
 */
public class RideTramGoal extends Goal {

    /** Shorter ways than this are walked without a thought. */
    private static final int SHORTEST = 24;
    /** How often a Neran on its way asks for a ride, in checks (every other tick). */
    private static final int ASK_EVERY = 20;
    private static final int WALK_TICKS = 600;
    private static final int WAIT_TICKS = 1_000;
    private static final int COOLDOWN = 1_200;

    private final ColonistEntity colonist;
    private final double speed;
    private int ask;
    private long notBefore;
    private long deadline;
    private int repath;
    private boolean waiting;
    private boolean boarded;
    @Nullable
    private UUID line;
    @Nullable
    private Trams.Trip trip;

    public RideTramGoal(ColonistEntity colonist, double speed) {
        this.colonist = colonist;
        this.speed = speed;
        setFlags(EnumSet.of(Goal.Flag.MOVE));
    }

    /** Where the Neran has to be now: its workplace by day, its home at night. */
    @Nullable
    private BlockPos destination() {
        DayCycle.Phase phase = this.colonist.phase();
        if (phase == DayCycle.Phase.SLEEP) {
            return this.colonist.homePos();
        }
        if (phase != DayCycle.Phase.WORK || this.colonist.isChildNeran()) {
            return null;
        }
        return this.colonist.jobStationPos() != null ? this.colonist.jobStationPos() : this.colonist.homePos();
    }

    private long now() {
        return this.colonist.level().getGameTime();
    }

    @Override
    public boolean canUse() {
        if (--this.ask > 0) {
            return false;
        }
        this.ask = ASK_EVERY;
        UUID colony = this.colonist.colonyId();
        if (colony == null || !Trams.running(colony) || now() < this.notBefore || !this.colonist.aiActive()
                || za.co.neroland.nerocolonies.colony.walls.Alarm.calls(this.colonist)
                || this.colonist.isPassenger() || this.colonist.getTarget() != null
                || this.colonist.workMemory().carry() != WorkMemory.Carry.NONE) {
            return false;
        }
        BlockPos goal = destination();
        BlockPos here = this.colonist.blockPosition();
        if (goal == null || Math.abs(goal.getX() - here.getX()) + Math.abs(goal.getZ() - here.getZ()) < SHORTEST) {
            return false;
        }
        this.trip = Trams.trip(colony, here, goal);
        this.line = colony;
        return this.trip != null;
    }

    @Override
    public void start() {
        this.deadline = now() + WALK_TICKS;
        this.waiting = false;
        this.boarded = false;
        this.repath = 0;
    }

    @Override
    public boolean canContinueToUse() {
        if (this.trip == null || this.line == null) {
            return false;
        }
        if (this.boarded) {
            return this.colonist.getVehicle() instanceof TramEntity;
        }
        return now() < this.deadline && this.colonist.getTarget() == null && Trams.running(this.line)
                && destination() != null;
    }

    @Override
    public void tick() {
        if (this.boarded || this.trip == null || this.line == null) {
            return;
        }
        BlockPos platform = this.trip.platform();
        boolean there = this.colonist.blockPosition().distSqr(platform) <= 4.0D;
        if (there && !this.waiting) {
            this.waiting = true;
            this.deadline = now() + WAIT_TICKS;
            this.colonist.getNavigation().stop();
        }
        if (!this.waiting && --this.repath <= 0) {
            this.repath = 20;
            this.colonist.getNavigation().moveTo(platform.getX() + 0.5D, platform.getY(), platform.getZ() + 0.5D,
                    this.speed);
        }
        // Calling it while still on the way means the tram is there sooner.
        if (!Trams.await(this.colonist, this.line, this.trip)) {
            this.deadline = now();
            return;
        }
        if (this.waiting) {
            TramEntity tram = Trams.car(this.line);
            if (tram != null) {
                this.colonist.getLookControl().setLookAt(tram);
            }
            if (Trams.board(this.colonist, this.line, this.trip)) {
                this.boarded = true;
            }
        }
    }

    @Override
    public void stop() {
        if (this.line != null) {
            Trams.leave(this.colonist, this.line);
        }
        if (!this.boarded) {
            this.notBefore = now() + COOLDOWN; // it walks this time
            this.colonist.getNavigation().stop();
        }
        this.trip = null;
        this.line = null;
        this.boarded = false;
    }
}
