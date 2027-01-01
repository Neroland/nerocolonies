package za.co.neroland.nerocolonies.entity;

import java.util.Locale;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.visitors.VisitorCycle;
import za.co.neroland.nerocolonies.colony.visitors.VisitorKind;
import za.co.neroland.nerocolonies.entity.ai.VisitorGoal;
import za.co.neroland.nerocolonies.entity.ai.nav.NeranNavigation;

import za.co.neroland.nerocolonies.platform.VersionCompat;

/**
 * A visitor of a colony (since 2.0.0): the picture of a guest whose stay is kept in the colony's visitor store. It is
 * no Neran and nothing counts it as one: no home, no work, no goods. It cannot be hurt, and it is never saved, because
 * the store sends it out again; only one on show is.
 */
public class VisitorEntity extends PathfinderMob {

    private static final EntityDataAccessor<Byte> DATA_KIND =
            SynchedEntityData.defineId(VisitorEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> DATA_CART =
            SynchedEntityData.defineId(VisitorEntity.class, EntityDataSerializers.BOOLEAN);
    /** What it is doing, as the end of a {@code visitor.nerocolonies.does} key; empty for nothing to tell. */
    private static final EntityDataAccessor<String> DATA_DOING =
            SynchedEntityData.defineId(VisitorEntity.class, EntityDataSerializers.STRING);

    @Nullable
    private UUID colony;
    @Nullable
    private BlockPos exit;
    @Nullable
    private BlockPos bed;
    private int leavingFor;
    private boolean still;

    @SuppressWarnings("this-escape") // idiomatic Minecraft constructor wiring
    public VisitorEntity(EntityType<? extends VisitorEntity> type, Level level) {
        super(type, level);
        //? if >=26.3 {
        setPermanentlyInvulnerable(true);
        //?} else {
        /*setInvulnerable(true);
        *///?}
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.25D)
                .add(Attributes.FOLLOW_RANGE, 48.0D);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new NeranNavigation(this, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_KIND, (byte) 0);
        builder.define(DATA_CART, false);
        builder.define(DATA_DOING, "");
    }

    //? if <1.20.5 {
    /*@Override
    protected float getStandingEyeHeight(Pose pose, net.minecraft.world.entity.EntityDimensions dimensions) {
        return 1.62F;
    }
    *///?}

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new OpenDoorGoal(this, true));
        this.goalSelector.addGoal(2, new VisitorGoal(this));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 6.0F));
    }

    // --- who it is ----------------------------------------------------------------

    /** Makes this the body of one guest. */
    public void become(UUID guest, UUID ofColony, String nameKey, VisitorKind kind, boolean cart) {
        setUUID(guest);
        this.colony = ofColony;
        setCustomName(Component.translatable(nameKey));
        this.entityData.set(DATA_KIND, (byte) kind.ordinal());
        this.entityData.set(DATA_CART, cart);
    }

    /** Stands for good where it is put: one on show. */
    public void pose(VisitorKind kind, String nameKey, String doing, boolean cart) {
        setCustomName(Component.translatable(nameKey));
        this.entityData.set(DATA_KIND, (byte) kind.ordinal());
        this.entityData.set(DATA_CART, cart);
        this.still = true;
        setNoAi(true);
        doing(doing);
    }

    @Nullable
    public UUID colonyId() {
        return this.colony;
    }

    public VisitorKind kind() {
        VisitorKind[] kinds = VisitorKind.values();
        return kinds[Math.floorMod(this.entityData.get(DATA_KIND), kinds.length)];
    }

    public boolean cart() {
        return this.entityData.get(DATA_CART) && !isSleeping();
    }

    public void leaveCart() {
        this.entityData.set(DATA_CART, false);
    }

    public String doing() {
        return this.entityData.get(DATA_DOING);
    }

    public void doing(String what) {
        this.entityData.set(DATA_DOING, what);
    }

    /** What its name tag says after the name, or null. */
    @Nullable
    public Component doingText() {
        String doing = doing();
        return doing.isEmpty() ? null : Component.translatable("visitor.nerocolonies.does." + doing);
    }

    // --- going home -----------------------------------------------------------------

    /** Sends it off: it walks to {@code to} and is gone from the world there, or after a while wherever it is. */
    public void goHome(BlockPos to, boolean withCart) {
        wake();
        this.exit = to;
        this.leavingFor = 0;
        this.entityData.set(DATA_CART, withCart);
    }

    @Nullable
    public BlockPos exit() {
        return this.exit;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.exit != null && !level().isClientSide() && ++this.leavingFor > VisitorCycle.LONGEST_WAY_HOME) {
            discard();
        }
    }

    // --- sleep ----------------------------------------------------------------------

    /** Lies down in a bed of the Inn. The bed is not taken from anybody: its block does not change. */
    public void lieDown(BlockPos head) {
        if (head.equals(this.bed)) {
            return;
        }
        BlockState state = level().getBlockState(head);
        if (!(state.getBlock() instanceof BedBlock)) {
            return;
        }
        getNavigation().stop();
        this.bed = head;
        setNoGravity(true);
        setDeltaMovement(0.0D, 0.0D, 0.0D);
        setPos(head.getX() + 0.5D, head.getY() + 0.6875D, head.getZ() + 0.5D);
        setSleepingPos(head);
        setPose(Pose.SLEEPING);
        doing("sleeping");
    }

    public void wake() {
        if (this.bed == null) {
            return;
        }
        BlockPos was = this.bed;
        this.bed = null;
        clearSleepingPos();
        setPose(Pose.STANDING);
        setNoGravity(false);
        doing("");
        BlockPos beside = VisitorCycle.beside(level(), was);
        if (beside != null) {
            setPos(beside.getX() + 0.5D, beside.getY(), beside.getZ() + 0.5D);
        } else {
            setPos(was.getX() + 0.5D, was.getY() + 0.6D, was.getZ() + 0.5D);
        }
    }

    // --- people -----------------------------------------------------------------------

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (!level().isClientSide() && player instanceof ServerPlayer serverPlayer && !this.still) {
            VersionCompat.systemMessage(serverPlayer, VisitorCycle.says((ServerLevel) level(), this));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean isPushable() {
        return super.isPushable() && !isSleeping();
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public boolean requiresCustomPersistence() {
        return true;
    }

    @Override
    public boolean shouldBeSaved() {
        return this.still && super.shouldBeSaved();
    }

    // --- persistence, for one on show ---------------------------------------------------

    //? if >=1.21.6 {
    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
    //?} else {
    /*@Override
    public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        ValueOutput output = ValueOutput.of(tag, this.registryAccess());
    *///?}
        output.putBoolean("Still", this.still);
        output.putString("Kind", kind().id());
        output.putBoolean("Cart", this.entityData.get(DATA_CART));
        output.putString("Doing", doing());
    }

    //? if >=1.21.6 {
    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
    //?} else {
    /*@Override
    public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        ValueInput input = ValueInput.of(tag, this.registryAccess());
    *///?}
        this.still = input.getBooleanOr("Still", false);
        VisitorKind kind = VisitorKind.byId(input.getStringOr("Kind", "").toLowerCase(Locale.ROOT));
        this.entityData.set(DATA_KIND, (byte) (kind == null ? VisitorKind.TRAVELLER : kind).ordinal());
        this.entityData.set(DATA_CART, input.getBooleanOr("Cart", false));
        doing(input.getStringOr("Doing", ""));
    }

    /** Turns to look at a block. */
    public void face(BlockPos at) {
        getLookControl().setLookAt(at.getX() + 0.5D, at.getY() + 0.8D, at.getZ() + 0.5D);
    }

    /** The way a bed's sleeper looks is the bed's; kept here so nothing else has to know. */
    @Nullable
    public Direction bedWay() {
        return this.bed == null ? null : getBedOrientation();
    }
}
