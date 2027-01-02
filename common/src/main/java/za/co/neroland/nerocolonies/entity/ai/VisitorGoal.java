package za.co.neroland.nerocolonies.entity.ai;

import java.util.EnumSet;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.visitors.VisitorCycle;
import za.co.neroland.nerocolonies.content.AttractionDefinition.Does;
import za.co.neroland.nerocolonies.entity.VisitorEntity;
import za.co.neroland.nerocolonies.entity.ai.nav.NeranNavigation;
import za.co.neroland.nerocolonies.entity.ai.nav.StuckDetector;
import za.co.neroland.nerocolonies.entity.ai.nav.TargetResolver;

/** Everything a visitor does (since 2.0.0): {@link VisitorCycle} says where to be, this goes there and looks round. */
public class VisitorGoal extends Goal {

    private static final int ASK = 10;
    /** Goal ticks between two looks at whether it gets on: a second. */
    private static final int CHECK = 10;
    /** Strolls that led nowhere before somebody gives it a lift. */
    private static final int ROOTED = 4;
    private static final int LOOKS_ROUND = 100; // goal ticks, every other game tick
    private static final double WALK = 0.85D;
    private static final double HURRY = 1.25D;

    private final VisitorEntity visitor;
    private final TargetResolver resolver = new TargetResolver();
    private final StuckDetector detector = new StuckDetector();

    @Nullable
    private VisitorCycle.Call call;
    private int ask;
    private int repath;
    private int check;
    private int stayed;
    private int idle;
    private int rooted;
    private BlockPos stood = BlockPos.ZERO;

    public VisitorGoal(VisitorEntity visitor) {
        this.visitor = visitor;
        setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return this.visitor.level() instanceof ServerLevel && !this.visitor.isPassenger();
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void stop() {
        this.visitor.getNavigation().stop();
        this.visitor.wake();
        hold(ItemStack.EMPTY);
        this.call = null;
    }

    @Override
    public void tick() {
        ServerLevel level = (ServerLevel) this.visitor.level();
        if (--this.ask <= 0) {
            this.ask = ASK;
            VisitorCycle.Call next = VisitorCycle.call(level, this.visitor);
            if (next == null) {
                this.visitor.discard();
                return;
            }
            if (!next.equals(this.call)) {
                begin(next);
            }
        }
        VisitorCycle.Call now = this.call;
        if (now == null || now.want() == VisitorCycle.Want.SLEEP && this.visitor.isSleeping()) {
            return;
        }
        if (now.want() == VisitorCycle.Want.STROLL) {
            stroll(now.where());
        } else if (there(now)) {
            this.detector.arrived();
            arrived(level, now);
        } else {
            walk(level, now);
        }
    }

    private void begin(VisitorCycle.Call next) {
        boolean slept = this.visitor.isSleeping();
        if (slept) {
            this.visitor.wake();
        }
        this.call = next;
        this.resolver.invalidate();
        this.detector.arrived();
        this.repath = 0;
        this.check = CHECK;
        this.stayed = 0;
        this.idle = 0;
        hold(ItemStack.EMPTY);
        this.visitor.getNavigation().stop();
        this.visitor.doing(switch (next.want()) {
            case ARRIVE -> "arriving";
            case LEAVE -> "leaving";
            case COVER -> "sheltering";
            default -> "";
        });
    }

    private boolean there(VisitorCycle.Call now) {
        BlockPos here = this.visitor.blockPosition();
        if (now.want() == VisitorCycle.Want.SLEEP) {
            return here.distSqr(now.where()) <= 6.0D;
        }
        return here.distSqr(now.where()) <= 2.0D
                || here.distSqr(this.resolver.resolve(this.visitor.level(), now.where())) <= 2.25D;
    }

    private void arrived(ServerLevel level, VisitorCycle.Call now) {
        this.visitor.getNavigation().stop();
        switch (now.want()) {
            case SLEEP -> this.visitor.lieDown(now.where());
            case ARRIVE -> {
                VisitorCycle.arrived(level, this.visitor);
                this.ask = 0;
            }
            case LEAVE -> this.visitor.discard();
            case VISIT -> look(level, now);
            default -> {
                // under cover: wait
            }
        }
    }

    private void walk(ServerLevel level, VisitorCycle.Call now) {
        double speed = now.want() == VisitorCycle.Want.COVER ? HURRY : WALK;
        BlockPos spot = this.resolver.resolve(level, now.where());
        if (--this.repath <= 0 || this.visitor.getNavigation().isDone() && this.repath < 15) {
            this.repath = 20;
            go(spot, speed);
        }
        if (--this.check > 0) {
            return;
        }
        this.check = CHECK;
        boolean hasPath = this.visitor.getNavigation().getPath() != null && !this.visitor.getNavigation().isDone();
        switch (this.detector.check(hasPath, NeranNavigation.left(this.visitor, this.detector,
                this.visitor.blockPosition().distSqr(spot)), level.getGameTime())) {
            case REPATH -> go(spot, speed);
            case ALTERNATE -> {
                this.resolver.nextAlternate(level);
                go(this.resolver.resolve(level, now.where()), speed);
            }
            case HOP -> {
                Vec3 hop = DefaultRandomPos.getPos(this.visitor, 4, 2);
                if (hop != null) {
                    this.visitor.getNavigation().moveTo(hop.x, hop.y, hop.z, speed);
                }
            }
            case GIVE_UP -> {
                this.resolver.invalidate();
                this.detector.arrived();
                VisitorCycle.failed(level, this.visitor, now);
                this.ask = 0;
            }
            default -> {
                // getting there
            }
        }
    }

    private void go(BlockPos spot, double speed) {
        this.visitor.getNavigation().moveTo(spot.getX() + 0.5D, spot.getY(), spot.getZ() + 0.5D, speed);
    }

    /** Walks about near a place, with pauses. */
    private void stroll(BlockPos near) {
        if (!this.visitor.getNavigation().isDone() || --this.idle > 0) {
            return;
        }
        this.idle = 40 + this.visitor.getRandom().nextInt(80);
        BlockPos here = this.visitor.blockPosition();
        this.rooted = here.equals(this.stood) ? this.rooted + 1 : 0;
        this.stood = here;
        if (this.rooted >= ROOTED) {
            this.rooted = 0;
            VisitorCycle.lift((ServerLevel) this.visitor.level(), this.visitor);
            return;
        }
        Vec3 to = this.visitor.blockPosition().distSqr(near) > 12.0D * 12.0D
                ? DefaultRandomPos.getPosTowards(this.visitor, 10, 4, Vec3.atBottomCenterOf(near), Math.PI / 2.0D)
                : DefaultRandomPos.getPos(this.visitor, 7, 3);
        if (to != null) {
            this.visitor.getNavigation().moveTo(to.x, to.y, to.z, WALK * 0.8D);
        }
    }

    // --- what it does there -----------------------------------------------------------

    private void look(ServerLevel level, VisitorCycle.Call now) {
        Does does = now.does();
        if (this.stayed++ == 0) {
            this.visitor.doing(does.id());
            hold(inHand(does));
        }
        if (this.stayed % 30 == 1) {
            this.visitor.face(now.at());
        }
        if (this.stayed % 20 == 0) {
            effect(level, does);
        }
        if (this.stayed < LOOKS_ROUND) {
            return;
        }
        boolean happy = VisitorCycle.done(level, this.visitor, now);
        if (happy) {
            puff(level, ParticleTypes.HEART, 3);
        }
        this.visitor.doing("");
        hold(ItemStack.EMPTY);
        this.ask = 0;
    }

    private static ItemStack inHand(Does does) {
        return switch (does) {
            case EAT -> new ItemStack(Items.BREAD);
            case SHOP -> new ItemStack(Items.EMERALD);
            case SEE -> new ItemStack(Items.SPYGLASS);
            default -> ItemStack.EMPTY;
        };
    }

    private void effect(ServerLevel level, Does does) {
        switch (does) {
            case EAT -> {
                swing();
                sound(level, SoundEvents.GENERIC_EAT, 0.5F);
            }
            case SHOP -> {
                swing();
                sound(level, SoundEvents.AMETHYST_BLOCK_CHIME, 0.5F);
            }
            case LISTEN, PLAY -> puff(level, ParticleTypes.NOTE, 1);
            case RIDE -> puff(level, ParticleTypes.HAPPY_VILLAGER, 3);
            default -> {
                if (this.visitor.getRandom().nextInt(3) == 0) {
                    puff(level, ParticleTypes.HAPPY_VILLAGER, 1);
                }
            }
        }
    }

    private void sound(ServerLevel level, Object sound, float volume) {
        SoundEvent event = sound instanceof net.minecraft.core.Holder<?> holder ? (SoundEvent) holder.value()
                : (SoundEvent) sound;
        level.playSound(null, this.visitor.blockPosition(), event, SoundSource.NEUTRAL, volume,
                0.9F + this.visitor.getRandom().nextFloat() * 0.2F);
    }

    private void puff(ServerLevel level, ParticleOptions what, int count) {
        level.sendParticles(what, this.visitor.getX(), this.visitor.getY() + 2.1D, this.visitor.getZ(), count, 0.25D,
                0.15D, 0.25D, 0.0D);
    }

    private void swing() {
        //? if >=26.3 {
        this.visitor.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
        //?} else {
        /*this.visitor.swing(InteractionHand.MAIN_HAND);
        *///?}
    }

    /** A picture in the hand: never dropped, because a visitor cannot die and is never saved. */
    private void hold(ItemStack stack) {
        this.visitor.setItemSlot(EquipmentSlot.MAINHAND, stack);
        this.visitor.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
    }
}
