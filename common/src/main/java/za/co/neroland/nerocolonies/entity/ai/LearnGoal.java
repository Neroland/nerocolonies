package za.co.neroland.nerocolonies.entity.ai;

import java.util.EnumSet;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.school.SchoolCycle;
import za.co.neroland.nerocolonies.colony.school.SchoolRules;
import za.co.neroland.nerocolonies.colony.school.SchoolSites;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.NeranStatus;
import za.co.neroland.nerocolonies.entity.ai.profession.MineWork;
import za.co.neroland.nerocolonies.entity.ai.profession.WorkLedger;

/**
 * Going to learn (since 2.0.0): a child or a learner walks to its chair in the School and sits through the lesson,
 * a child spends part of the afternoon beside somebody at work, and an apprentice walks over to watch its mentor.
 *
 * <p>The colony cycle says who is called where ({@link SchoolCycle#call}); this goal only does it and says when it
 * is done. Whoever cannot get there gives up, and the cycle counts the day later.
 */
public class LearnGoal extends Goal {

    /** How long somebody tries to get there, and how long the class waits for its teacher. */
    private static final int PATIENCE = 1_200;
    private static final int WATCH_TICKS = 200;
    private static final double BESIDE_SQR = 9.0D;
    private static final double CLOSE_SQR = 36.0D;

    private final ColonistEntity neran;
    @Nullable
    private SchoolCycle.Call call;
    private int learned;
    private int waited;
    private boolean seated;

    public LearnGoal(ColonistEntity neran) {
        this.neran = neran;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    /** Where a Neran is called to and may go now, or null. Work stops for it. */
    @Nullable
    public static SchoolCycle.Call called(ColonistEntity neran) {
        SchoolCycle.Call call = SchoolCycle.call(neran);
        if (call == null || neran.isNoAi() || !neran.aiActive() || neran.phase() != DayCycle.Phase.WORK
                || neran.workMemory().carriesLoad()
                || za.co.neroland.nerocolonies.colony.tour.Tours.guiding(neran)) {
            return null;
        }
        Colony colony = neran.colony();
        // A class breaks up when the alarm bell rings, and the lesson goes on after the all clear.
        return colony == null || MineWork.below(neran, colony)
                || za.co.neroland.nerocolonies.colony.walls.Alarm.calls(neran) ? null : call;
    }

    @Override
    public boolean canUse() {
        return called(this.neran) != null;
    }

    @Override
    public boolean canContinueToUse() {
        return this.call != null && this.call.equals(called(this.neran));
    }

    @Override
    public void start() {
        SchoolCycle.Call now = called(this.neran);
        if (now == null || !now.equals(this.call)) {
            this.learned = 0;
        }
        this.call = now;
        this.waited = 0;
        this.seated = false;
        this.neran.setStatus(NeranStatus.STUDYING);
        WorkLedger.note(this.neran, WorkLedger.Task.LEARNING, WorkLedger.Result.NONE, false);
    }

    @Override
    public void stop() {
        this.neran.getNavigation().stop();
        if (this.neran.status() == NeranStatus.STUDYING || this.neran.status() == NeranStatus.SEATED) {
            this.neran.setStatus(NeranStatus.NONE);
        }
        if (this.neran.task() == WorkLedger.Task.LEARNING) {
            WorkLedger.note(this.neran, WorkLedger.Task.IDLE, WorkLedger.Result.NONE, false);
        }
        this.seated = false;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        if (this.call == null || !(this.neran.level() instanceof ServerLevel level)) {
            return;
        }
        if (this.call.errand() == SchoolCycle.Errand.LESSON) {
            lesson(level, this.call);
        } else {
            watch(level, this.call);
        }
    }

    private void lesson(ServerLevel level, SchoolCycle.Call lesson) {
        Colony colony = this.neran.colony();
        SchoolSites.Seat seat = lesson.seat();
        SchoolSites.Room room = colony == null ? null : SchoolCycle.room(colony);
        if (seat == null || room == null) {
            giveUp(level);
            return;
        }
        if (!this.seated) {
            BlockPos feet = this.neran.blockPosition();
            if (feet.distManhattan(seat.pos()) <= 1) {
                this.seated = true;
                this.waited = 0;
                this.neran.getNavigation().stop();
                this.neran.setStatus(NeranStatus.SEATED);
            } else {
                walk(level, room.way(feet, seat.pos().relative(seat.looks())));
                return;
            }
        }
        sit(seat);
        this.neran.getLookControl().setLookAt(room.board().getX() + 0.5D, room.board().getY() + 0.4D,
                room.board().getZ() + 0.5D);
        if (!SchoolCycle.inClass(level, colony)) {
            if (++this.waited > PATIENCE) {
                giveUp(level);
            }
            return;
        }
        this.waited = 0;
        if (++this.learned >= SchoolRules.LESSON_TICKS) {
            done(level, null);
        }
    }

    /** On the chair, facing the board. Nothing pushes a sitter off it. */
    private void sit(SchoolSites.Seat seat) {
        Vec3 at = SchoolSites.sitting(seat);
        this.neran.setDeltaMovement(Vec3.ZERO);
        if (this.neran.position().distanceToSqr(at) > 1.0E-4D) {
            this.neran.setPos(at.x, at.y, at.z);
        }
        float yaw = seat.looks().toYRot();
        this.neran.setYRot(yaw);
        this.neran.setYBodyRot(yaw);
    }

    private void watch(ServerLevel level, SchoolCycle.Call visit) {
        Entity found = visit.at() == null ? null : level.getEntity(visit.at());
        if (!(found instanceof ColonistEntity host) || !host.isAlive()) {
            giveUp(level);
            return;
        }
        double away = host.distanceToSqr(this.neran);
        if (away > (this.learned == 0 ? BESIDE_SQR : CLOSE_SQR)) {
            walk(level, host.blockPosition());
            return;
        }
        this.waited = 0;
        this.neran.getNavigation().stop();
        this.neran.getLookControl().setLookAt(host, 30.0F, 30.0F);
        this.learned++;
        if (this.learned % 60 == 30) {
            level.sendParticles(ParticleTypes.ENCHANT, this.neran.getX(), this.neran.getEyeY() + 0.4D,
                    this.neran.getZ(), 3, 0.2D, 0.1D, 0.2D, 0.02D);
        }
        if (this.learned >= (visit.errand() == SchoolCycle.Errand.VISIT ? SchoolRules.VISIT_TICKS : WATCH_TICKS)) {
            done(level, host.professionId());
        }
    }

    private void walk(ServerLevel level, BlockPos to) {
        if (++this.waited > PATIENCE) {
            giveUp(level);
        } else if (this.waited % 20 == 1 && (this.neran.getNavigation().isDone() || this.waited % 60 == 1)) {
            this.neran.getNavigation().moveTo(to.getX() + 0.5D, to.getY(), to.getZ() + 0.5D, 1.0D);
        }
    }

    private void giveUp(ServerLevel level) {
        SchoolCycle.giveUp(level, this.neran);
        this.call = null;
    }

    private void done(ServerLevel level, @Nullable Identifier seen) {
        SchoolCycle.Call done = this.call;
        this.call = null;
        this.learned = 0;
        SchoolCycle.done(level, this.neran, done, seen);
    }
}
