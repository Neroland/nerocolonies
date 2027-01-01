package za.co.neroland.nerocolonies.entity;

import net.minecraft.core.BlockPos;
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

import za.co.neroland.nerocolonies.colony.machines.MachineRules;
import za.co.neroland.nerocolonies.registry.NeroColoniesEntityTypes;

/**
 * The little tag that turns above a tagged machine while somebody near it holds a Machine Tag (since 1.14.0). It is
 * only a picture: it is never saved, cannot be touched, and goes by itself a moment after nobody looks for it.
 * Its light shows how the machine is doing.
 */
public class MachineTagEntity extends Entity {

    private static final int ORPHAN_TICKS = 30;

    private static final EntityDataAccessor<Integer> DATA_LIGHT =
            SynchedEntityData.defineId(MachineTagEntity.class, EntityDataSerializers.INT);

    private int silent;
    private boolean still;

    @SuppressWarnings("this-escape") // idiomatic Minecraft constructor wiring
    public MachineTagEntity(EntityType<? extends MachineTagEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        setNoGravity(true);
        //? if >=26.3 {
        setPermanentlyInvulnerable(true);
        //?} else {
        /*setInvulnerable(true);
        *///?}
    }

    /** Makes one over a machine, not yet in the world. */
    public static MachineTagEntity create(ServerLevel level, BlockPos machine, MachineRules.Light light) {
        MachineTagEntity tag = new MachineTagEntity(NeroColoniesEntityTypes.MACHINE_TAG.get(), level);
        tag.setPos(machine.getX() + 0.5D, machine.getY() + 1.0D, machine.getZ() + 0.5D);
        tag.show(light);
        return tag;
    }

    /** Sets its light and keeps it for a little longer. */
    public void show(MachineRules.Light light) {
        this.silent = 0;
        this.entityData.set(DATA_LIGHT, light.ordinal());
    }

    /** Leaves it where it is until something removes it: the gallery and the demo world. */
    public void standStill() {
        this.still = true;
    }

    public MachineRules.Light light() {
        MachineRules.Light[] lights = MachineRules.Light.values();
        return lights[Math.clamp(this.entityData.get(DATA_LIGHT), 0, lights.length - 1)];
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_LIGHT, 0);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide() && !this.still && ++this.silent > ORPHAN_TICKS) {
            discard();
        }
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

    /** Only one left standing on show is kept. */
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
        this.entityData.set(DATA_LIGHT, input.getIntOr("Light", 0));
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
        output.putInt("Light", light().ordinal());
    }
}
