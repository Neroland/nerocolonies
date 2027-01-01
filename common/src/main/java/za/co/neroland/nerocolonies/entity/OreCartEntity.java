package za.co.neroland.nerocolonies.entity;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import za.co.neroland.nerocolonies.registry.NeroColoniesEntityTypes;

/**
 * An ore cart on the track of a Deep Mine (since 2.0.0). It is only a picture: what the Miners dug is in the
 * colony's storage already. It rolls from the end of a tunnel to the lift, empties, rolls back and is gone. A
 * moving one is never saved, and nothing in the world acts on it.
 */
public class OreCartEntity extends Entity {

    private static final EntityDataAccessor<Boolean> DATA_LOADED =
            SynchedEntityData.defineId(OreCartEntity.class, EntityDataSerializers.BOOLEAN);

    private static final double PACE = 0.11D;
    private static final int REST_TICKS = 50;

    private Vec3 far = Vec3.ZERO;
    private Vec3 near = Vec3.ZERO;
    private double rolled;
    private int rest = REST_TICKS / 2;
    private boolean still;
    private boolean onItsWay;

    // Client only: how far the wheels have turned.
    private Vec3 last;
    private float turned;
    private float turnedO;

    //? if >=1.21.5 && <26.3 {
    /*private final net.minecraft.world.entity.InterpolationHandler interpolation =
            new net.minecraft.world.entity.InterpolationHandler(this);
    *///?}
    //? if <1.21.5 {
    /*private int lerpSteps;
    private Vec3 lerpTarget = Vec3.ZERO;
    *///?}

    @SuppressWarnings("this-escape") // idiomatic Minecraft constructor wiring
    public OreCartEntity(EntityType<? extends OreCartEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        setNoGravity(true);
        //? if >=26.3 {
        setPermanentlyInvulnerable(true);
        //?} else {
        /*setInvulnerable(true);
        *///?}
    }

    /** One that rolls from {@code far} to {@code near} and back. Both are places on the floor. */
    public static OreCartEntity create(ServerLevel level, Vec3 far, Vec3 near) {
        OreCartEntity cart = standing(level, far, (float) Math.toDegrees(Math.atan2(far.x - near.x, near.z - far.z)),
                true);
        cart.still = false;
        cart.far = far;
        cart.near = near;
        cart.onItsWay = true;
        return cart;
    }

    /** One that stands still, for the gallery and the demo world. */
    public static OreCartEntity standing(ServerLevel level, Vec3 at, float yaw, boolean loaded) {
        OreCartEntity cart = new OreCartEntity(NeroColoniesEntityTypes.ORE_CART.get(), level);
        cart.still = true;
        cart.setYRot(yaw);
        cart.setPos(at.x, at.y, at.z);
        cart.entityData.set(DATA_LOADED, loaded);
        return cart;
    }

    public boolean loaded() {
        return this.entityData.get(DATA_LOADED);
    }

    /** How far it rolled, in blocks, for its wheels (client). */
    public float rolledAt(float partialTick) {
        return this.turnedO + (this.turned - this.turnedO) * partialTick;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_LOADED, true);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            glide();
            this.turnedO = this.turned;
            if (this.last != null) {
                double ahead = position().subtract(this.last).dot(Vec3.directionFromRotation(0.0F, getYRot()));
                this.turned += (float) ahead;
            }
            this.last = position();
            return;
        }
        if (this.still) {
            return;
        }
        if (!this.onItsWay) {
            discard(); // one that came back from a save belongs to nobody
            return;
        }
        if (this.rest > 0) {
            this.rest--;
            return;
        }
        double way = this.far.distanceTo(this.near);
        this.rolled = Math.min(way, this.rolled + PACE);
        double share = way <= 0.0D ? 1.0D : this.rolled / way;
        Vec3 now = loaded() ? this.far.lerp(this.near, share) : this.near.lerp(this.far, share);
        setPos(now.x, now.y, now.z);
        if (this.rolled >= way) {
            if (!loaded()) {
                discard();
                return;
            }
            this.entityData.set(DATA_LOADED, false);
            this.rolled = 0.0D;
            this.rest = REST_TICKS;
        }
    }

    private void glide() {
        //? if >=1.21.5 && <26.3 {
        /*if (this.interpolation.hasActiveInterpolation()) {
            this.interpolation.interpolate();
        }
        *///?}
        //? if <1.21.5 {
        /*if (this.lerpSteps > 0) {
            Vec3 next = position().lerp(this.lerpTarget, 1.0D / this.lerpSteps);
            setPos(next.x, next.y, next.z);
            this.lerpSteps--;
        }
        *///?}
    }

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
        this.lerpTarget = new Vec3(x, y, z);
        this.lerpSteps = Math.max(1, steps);
        setYRot(yRot);
    }
    *///?} else {
    /*@Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps, boolean teleport) {
        this.lerpTarget = new Vec3(x, y, z);
        this.lerpSteps = Math.max(1, steps);
        setYRot(yRot);
    }
    *///?}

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
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected boolean canRide(Entity vehicle) {
        return false;
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return this.still && super.shouldBeSaved();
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
        this.entityData.set(DATA_LOADED, input.getBooleanOr("Loaded", true));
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
        output.putBoolean("Loaded", loaded());
    }
}
