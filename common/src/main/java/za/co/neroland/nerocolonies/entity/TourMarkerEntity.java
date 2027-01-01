package za.co.neroland.nerocolonies.entity;

import java.util.UUID;

import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.registry.NeroColoniesEntityTypes;

/**
 * The pin that hangs over the place a guide talks about (since 2.0.0). Only the one guest of that tour is sent it, it
 * shines through walls, and it is never saved.
 */
public class TourMarkerEntity extends Entity {

    private static final int ORPHAN_TICKS = 30;

    private int silent;
    @Nullable
    private UUID guest;

    @SuppressWarnings("this-escape") // idiomatic Minecraft constructor wiring
    public TourMarkerEntity(EntityType<? extends TourMarkerEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        setNoGravity(true);
        //? if >=26.3 {
        setPermanentlyInvulnerable(true);
        //?} else {
        /*setInvulnerable(true);
        *///?}
        setGlowingTag(true);
    }

    /** Makes one for a guest, not yet in the world. Its point is where it is put. */
    public static TourMarkerEntity create(ServerLevel level, UUID guest, double x, double y, double z) {
        TourMarkerEntity pin = new TourMarkerEntity(NeroColoniesEntityTypes.TOUR_MARKER.get(), level);
        pin.setPos(x, y, z);
        pin.guest = guest;
        return pin;
    }

    /** Keeps it for a little longer. */
    public void keep() {
        this.silent = 0;
    }

    @Override
    public boolean broadcastToPlayer(ServerPlayer player) {
        return player.getUUID().equals(this.guest);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        // nothing: it only hangs there
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide() && ++this.silent > ORPHAN_TICKS) {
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

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    //? if >=1.21.6 {
    @Override
    protected void readAdditionalSaveData(ValueInput input) {
    //?} else {
    /*@Override
    protected void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
    *///?}
    }

    //? if >=1.21.6 {
    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
    //?} else {
    /*@Override
    protected void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
    *///?}
    }
}
