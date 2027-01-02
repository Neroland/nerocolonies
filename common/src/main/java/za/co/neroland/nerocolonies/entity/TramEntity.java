package za.co.neroland.nerocolonies.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.block.TramTrackBlock;
import za.co.neroland.nerocolonies.colony.streets.TramRules;
import za.co.neroland.nerocolonies.colony.streets.Trams;
import za.co.neroland.nerocolonies.registry.NeroColoniesEntityTypes;

/**
 * A colony's tram car (since 2.0.0). It never moves by itself: {@link Trams} puts it on the line every tick. It
 * carries riders and never goods, and keeps nothing about who they are. It is saved only while a Neran sits in it,
 * so the Neran is never lost: a car that comes back from a save belongs to no line, sets everybody down and is gone.
 */
public class TramEntity extends Entity {

    private static final EntityDataAccessor<Boolean> DATA_BOARDING =
            SynchedEntityData.defineId(TramEntity.class, EntityDataSerializers.BOOLEAN);

    private static final int ORPHAN_TICKS = 40;
    /** Where a rider's feet are over the rails, sitting. */
    private static final double SEAT = 0.12D;
    private static final int REACH = 3;

    private int silent;
    private boolean driven;
    private boolean still;

    // Client only.
    private double rolled;
    private double rolledO;
    @Nullable
    private Vec3 lastSeen;

    //? if >=1.21.5 && <26.3 {
    /*private final net.minecraft.world.entity.InterpolationHandler interpolation =
            new net.minecraft.world.entity.InterpolationHandler(this);
    *///?}
    //? if <1.21.5 {
    /*private int lerpSteps;
    private Vec3 lerpTarget = Vec3.ZERO;
    private float lerpYaw;
    private float lerpPitch;
    *///?}

    @SuppressWarnings("this-escape") // idiomatic Minecraft constructor wiring
    public TramEntity(EntityType<? extends TramEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        setNoGravity(true);
        //? if >=26.3 {
        setPermanentlyInvulnerable(true);
        //?} else {
        /*setInvulnerable(true);
        *///?}
    }

    /** Makes one, not yet in the world: put it in place with {@link #drive}, then add it to the level. */
    public static TramEntity create(ServerLevel level) {
        return new TramEntity(NeroColoniesEntityTypes.TRAM.get(), level);
    }

    /** Puts it on the line. Call it every tick. */
    public void drive(TramRules.Place place) {
        this.silent = 0;
        this.driven = true;
        setYRot(place.yaw());
        setXRot(place.pitch());
        setPos(place.x(), place.y(), place.z());
    }

    /** Leaves it standing where it is until something removes it: the gallery and the demo world. */
    public void standStill() {
        this.still = true;
    }

    /** Whether it stands at a stop, where people get on and off. */
    public boolean boarding() {
        return this.entityData.get(DATA_BOARDING);
    }

    public void setBoarding(boolean boarding) {
        if (boarding() != boarding) {
            this.entityData.set(DATA_BOARDING, boarding);
        }
    }

    public boolean hasRoom() {
        return getPassengers().size() < TramRules.SEATS;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_BOARDING, false);
    }

    // --- Smooth movement on the client ---

    //? if >=26.3 {
    @Override
    protected net.minecraft.world.entity.InterpolationHandler createInterpolationHandler() {
        return net.minecraft.world.entity.LinearInterpolationHandler.create(this);
    }
    //?} else if >=1.21.5 {
    /*@Override
    public net.minecraft.world.entity.InterpolationHandler getInterpolation() {
        return this.interpolation;
    }
    *///?} else if >=1.20.2 {
    /*@Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        lerpTowards(x, y, z, yRot, xRot, steps);
    }
    *///?} else {
    /*@Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps, boolean teleport) {
        lerpTowards(x, y, z, yRot, xRot, steps);
    }
    *///?}

    //? if <1.21.5 {
    /*private void lerpTowards(double x, double y, double z, float yaw, float pitch, int steps) {
        this.lerpTarget = new Vec3(x, y, z);
        this.lerpYaw = yaw;
        this.lerpPitch = pitch;
        this.lerpSteps = Math.max(1, steps);
    }
    *///?}

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            //? if >=1.21.5 && <26.3 {
            /*if (this.interpolation.hasActiveInterpolation()) {
                this.interpolation.interpolate();
            }
            *///?}
            //? if <1.21.5 {
            /*if (this.lerpSteps > 0) {
                Vec3 next = position().lerp(this.lerpTarget, 1.0D / this.lerpSteps);
                setPos(next.x, next.y, next.z);
                setYRot(Mth.rotLerp(1.0F / this.lerpSteps, getYRot(), this.lerpYaw));
                setXRot(Mth.lerp(1.0F / this.lerpSteps, getXRot(), this.lerpPitch));
                this.lerpSteps--;
            }
            *///?}
            this.rolledO = this.rolled;
            Vec3 step = this.lastSeen == null ? Vec3.ZERO : position().subtract(this.lastSeen);
            this.lastSeen = position();
            if (step.lengthSqr() < 9.0D) {
                float yaw = getYRot() * Mth.DEG_TO_RAD;
                this.rolled += step.length() * (step.x * -Mth.sin(yaw) + step.z * Mth.cos(yaw) < 0.0D ? -1.0D : 1.0D);
            }
            return;
        }
        if (!this.still && (!this.driven || ++this.silent > ORPHAN_TICKS)) {
            // From a save, or its line is gone: nobody stays behind in it.
            ejectPassengers();
            discard();
        }
    }

    /** Blocks rolled along the line, for the wheels. */
    public float rolledAt(float partialTick) {
        return (float) Mth.lerp(partialTick, this.rolledO, this.rolled);
    }

    // --- Riders ---

    @Override
    //? if >=26.1 {
    public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
    //?} else {
    /*public InteractionResult interact(Player player, InteractionHand hand) {
    *///?}
        if (this.still || player.isSecondaryUseActive() || player.isPassenger()) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer guest) {
            Trams.boardPlayer(guest, this);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return (passenger instanceof Player || passenger instanceof ColonistEntity) && hasRoom();
    }

    /** Two seats in a row, four rows: back to back in the middle, and facing them at either end. */
    @Override
    protected void positionRider(Entity passenger, MoveFunction move) {
        int seat = Math.max(0, getPassengers().indexOf(passenger));
        Vec3 at = seat(seat);
        move.accept(passenger, at.x, at.y, at.z);
        if (passenger instanceof ColonistEntity neran) {
            float yaw = getYRot() + (seat / 2 == 0 || seat / 2 == 3 ? 0.0F : 180.0F);
            neran.setYRot(yaw);
            neran.yBodyRot = yaw;
            neran.yHeadRot = Mth.approachDegrees(yaw, neran.yHeadRot, 45.0F);
        }
    }

    private Vec3 seat(int seat) {
        double side = seat % 2 == 0 ? 0.33D : -0.33D;
        double along = switch (seat / 2) {
            case 0 -> -1.58D;
            case 1 -> 1.58D;
            case 2 -> -0.25D;
            default -> 0.25D;
        };
        float yaw = getYRot() * Mth.DEG_TO_RAD;
        float pitch = getXRot() * Mth.DEG_TO_RAD;
        double flat = along * Mth.cos(pitch);
        return new Vec3(getX() - Mth.sin(yaw) * flat + Mth.cos(yaw) * side, getY() + SEAT - Mth.sin(pitch) * along,
                getZ() + Mth.cos(yaw) * flat + Mth.sin(yaw) * side);
    }

    /** Beside the car on firm ground, off the track; on the track itself when there is nowhere else. */
    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        Vec3 best = null;
        double bestFar = Double.MAX_VALUE;
        for (int dy = 1; dy >= -2; dy--) {
            for (int dx = -REACH; dx <= REACH; dx++) {
                for (int dz = -REACH; dz <= REACH; dz++) {
                    BlockPos feet = BlockPos.containing(passenger.getX() + dx, getY() + 0.1D + dy, passenger.getZ() + dz);
                    Vec3 spot = standing(passenger, feet);
                    if (spot == null) {
                        continue;
                    }
                    double far = spot.distanceToSqr(passenger.position()) + Math.abs(dy) * 2.0D;
                    if (far < bestFar) {
                        bestFar = far;
                        best = spot;
                    }
                }
            }
        }
        return best != null ? best : new Vec3(getX(), getY() + 0.1D, getZ());
    }

    @Nullable
    private Vec3 standing(LivingEntity who, BlockPos feet) {
        BlockPos floor = feet.below();
        if (!level().isLoaded(floor)) {
            return null;
        }
        VoxelShape shape = level().getBlockState(floor).getCollisionShape(level(), floor);
        if (shape.isEmpty() || level().getBlockState(floor).getBlock() instanceof TramTrackBlock) {
            return null;
        }
        double top = shape.max(Direction.Axis.Y);
        if (top > 1.0D) {
            return null; // not on a fence
        }
        Vec3 spot = new Vec3(feet.getX() + 0.5D, floor.getY() + top, feet.getZ() + 0.5D);
        return level().getFluidState(feet).isEmpty() && level().noCollision(who,
                who.getDimensions(Pose.STANDING).makeBoundingBox(spot.add(0.0D, 1.0E-3D, 0.0D))) ? spot : null;
    }

    // --- Nothing in the world acts on it ---

    @Override
    //? if >=1.21.2 {
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
    //?} else {
    /*public boolean hurt(DamageSource source, float amount) {
    *///?}
        return false;
    }

    @Override
    public boolean isPickable() {
        return !isRemoved();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected boolean canRide(Entity vehicle) {
        return false;
    }

    /**
     * Never true: the game would otherwise take the car, and every Neran in it, out of the world together with the
     * last player on board when that player leaves.
     */
    @Override
    public boolean hasExactlyOnePlayerPassenger() {
        return false;
    }

    /** A car on its line is made anew; one that stands on show, or has a Neran aboard, is kept. */
    @Override
    public boolean shouldBeSaved() {
        return super.shouldBeSaved()
                && (this.still || getPassengers().stream().anyMatch(rider -> !(rider instanceof Player)));
    }

    //? if >=1.21.6 {
    @Override
    protected void readAdditionalSaveData(ValueInput input) {
    //?} else {
    /*@Override
    protected void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        ValueInput input = ValueInput.of(tag, this.registryAccess());
    *///?}
        this.still = input.getBooleanOr("Still", false);
    }

    //? if >=1.21.6 {
    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
    //?} else {
    /*@Override
    protected void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        ValueOutput output = ValueOutput.of(tag, this.registryAccess());
    *///?}
        output.putBoolean("Still", this.still);
    }
}
