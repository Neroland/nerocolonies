package za.co.neroland.nerocolonies.entity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.mine.ColonyMines;
import za.co.neroland.nerocolonies.colony.mine.LiftRules;
import za.co.neroland.nerocolonies.colony.mine.Mine;
import za.co.neroland.nerocolonies.colony.mine.MineLayout;
import za.co.neroland.nerocolonies.registry.NeroColoniesEntityTypes;

/**
 * The cage of a Deep Mine's lift (since 2.0.0). Players and Nerans sit in it, and it runs up and down the shaft by
 * {@link LiftRules}: a stop where somebody waits, and the stops its riders want.
 *
 * <p><b>Nobody gets lost in it.</b> It is saved with the Nerans and animals in it. Whoever gets off is put on the
 * firm ground of the nearest stop, also in the middle of the shaft and also when the mine is closed down. It has no
 * hard sides, so it crushes nobody, it catches whoever falls into the shaft, and a fall in the shaft does not hurt.
 * It saves which colony it belongs to and nothing about who rides.
 */
public class MineLiftEntity extends Entity {

    private static final EntityDataAccessor<Integer> DATA_TOP =
            SynchedEntityData.defineId(MineLiftEntity.class, EntityDataSerializers.INT);

    /** From the shaft's ground block up to the beam the ropes hang from. */
    private static final int TOP = 5;
    /** How far from the middle of the shaft somebody may board from. */
    public static final double BOARD_REACH = 3.9D;
    private static final double CALL_REACH = 4.0D;
    private static final double SEAT_SIDE = 0.62D;
    private static final double SEAT_ALONG = 0.48D;
    /** Riders this tall sit on a bench; the others stand on the floor. */
    private static final double SITS_FROM = 1.3D;
    /** How long it stands after somebody got on or off. */
    private static final int BOARD_TICKS = 20;

    /** Where somebody rides to. {@code stay}: they work from the cage and keep their seat. */
    private record Ride(int depth, int direction, boolean stay) {
    }

    @Nullable
    private UUID colony;
    /** Depth below the surface, server only. */
    private double at;
    private int heading;
    private int wait;
    private boolean exhibit;
    private boolean gone;
    private List<Integer> stops = List.of(0);
    private List<Integer> landings = List.of(0);
    private final Map<UUID, Ride> rides = new HashMap<>();
    private final Set<Integer> calls = new TreeSet<>();

    //? if >=1.21.5 && <26.3 {
    /*private final net.minecraft.world.entity.InterpolationHandler interpolation =
            new net.minecraft.world.entity.InterpolationHandler(this);
    *///?}
    //? if <1.21.5 {
    /*private int lerpSteps;
    private Vec3 lerpTarget = Vec3.ZERO;
    *///?}

    @SuppressWarnings("this-escape") // idiomatic Minecraft constructor wiring
    public MineLiftEntity(EntityType<? extends MineLiftEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        setNoGravity(true);
        //? if >=26.3 {
        setPermanentlyInvulnerable(true);
        //?} else {
        /*setInvulnerable(true);
        *///?}
    }

    /** Makes the cage of a mine, standing at the surface, not yet in the world. */
    public static MineLiftEntity create(ServerLevel level, Mine mine) {
        MineLiftEntity lift = at(level, mine.shaft());
        lift.colony = mine.colony();
        return lift;
    }

    /** One for the gallery and the demo world: it stands still over {@code shaft} and belongs to no mine. */
    public static MineLiftEntity exhibit(ServerLevel level, BlockPos shaft) {
        MineLiftEntity lift = at(level, shaft);
        lift.exhibit = true;
        return lift;
    }

    private static MineLiftEntity at(ServerLevel level, BlockPos shaft) {
        MineLiftEntity lift = new MineLiftEntity(NeroColoniesEntityTypes.MINE_LIFT.get(), level);
        lift.entityData.set(DATA_TOP, shaft.getY() + TOP);
        lift.setPos(shaft.getX() + 0.5D, shaft.getY() + 1.0D, shaft.getZ() + 0.5D);
        return lift;
    }

    public boolean belongsTo(UUID who) {
        return who.equals(this.colony);
    }

    /** World height of the beam the ropes hang from. */
    public int ropeTop() {
        return this.entityData.get(DATA_TOP);
    }

    /** How deep it is now, in blocks below the surface. */
    public double depth() {
        return ropeTop() - TOP + 1.0D - getY();
    }

    /** Whether it stands still at this stop. */
    public boolean standsAt(int depth) {
        return Math.abs(this.at - depth) < 0.01D;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_TOP, 0);
    }

    // --- riding -------------------------------------------------------------------

    /**
     * Somebody wants to be at a stop: they board when the cage is there and has a seat, and call it otherwise.
     *
     * @param direction the side of the shaft to get off at
     * @param stay      to stay in the cage there, to work from it
     * @return whether they sit in the cage
     */
    public boolean rideTo(LivingEntity who, int depth, int direction, boolean stay) {
        if (who.getVehicle() == this) {
            this.rides.put(who.getUUID(), new Ride(depth, direction, stay));
            return true;
        }
        int here = LiftRules.closest(this.stops, ropeTop() - TOP + 1.0D - who.getY());
        if (!standsAt(here)) {
            this.calls.add(here);
            return false;
        }
        double dx = who.getX() - getX();
        double dz = who.getZ() - getZ();
        if (dx * dx + dz * dz > BOARD_REACH * BOARD_REACH || Math.abs(who.getY() - getY()) > 2.0D
                || !who.startRiding(this)) {
            return false;
        }
        this.rides.put(who.getUUID(), new Ride(depth, direction, stay));
        this.wait = Math.max(this.wait, BOARD_TICKS);
        return true;
    }

    /** A free seat for one more. */
    public boolean hasRoom() {
        return getPassengers().size() < LiftRules.SEATS;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand
            //? if >=26.1 {
            , Vec3 location
            //?}
    ) {
        if (this.exhibit || player.isSecondaryUseActive() || player.isPassenger()) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer && hasRoom()) {
            board(player);
        }
        return InteractionResult.SUCCESS;
    }

    /** Somebody gets on without saying where to. A player rides on to the end, everybody else to the surface. */
    private void board(LivingEntity who) {
        if (!who.startRiding(this)) {
            return;
        }
        int depth = 0;
        if (who instanceof Player) {
            int here = LiftRules.closest(this.landings, this.at);
            depth = LiftRules.end(this.landings, LiftRules.way(this.landings, here, who.getXRot() > 0.0F));
        }
        this.rides.put(who.getUUID(), new Ride(depth, MineLayout.DIRECTIONS, false));
        this.wait = Math.max(this.wait, BOARD_TICKS);
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return !this.exhibit && passenger instanceof LivingEntity && !(passenger instanceof Enemy) && hasRoom();
    }

    @Override
    protected void positionRider(Entity passenger, MoveFunction move) {
        int seat = Math.max(0, getPassengers().indexOf(passenger));
        double side = seat % 2 == 0 ? -SEAT_SIDE : SEAT_SIDE;
        double along = seat < 2 ? -SEAT_ALONG : SEAT_ALONG;
        boolean sits = passenger.getBbHeight() > SITS_FROM;
        move.accept(passenger, getX() + side, getY() + (sits ? -0.05D : 0.13D), getZ() + along);
        if (!(passenger instanceof Player) && !passenger.level().isClientSide()) {
            return;
        }
        if (passenger instanceof LivingEntity body && !(passenger instanceof Player)) {
            body.yBodyRot = side < 0.0D ? -90.0F : 90.0F; // the benches face each other
        }
    }

    /** Minecraft asks this after the rider has left the seat. */
    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        Ride ride = this.rides.remove(passenger.getUUID());
        int stop = this.gone ? 0 : LiftRules.closest(this.landings, depth());
        int direction = ride == null || ride.direction() >= MineLayout.DIRECTIONS
                ? looking(passenger.getYRot()) : ride.direction();
        return landing(stop, direction);
    }

    /** Where feet stand beside the shaft at a stop. The surface is open only at the front. */
    private Vec3 landing(int stop, int direction) {
        int way = stop == 0 ? 0 : direction;
        return new Vec3(getX() + MineLayout.dirX(way) * MineLayout.STATION, ropeTop() - TOP + 1.0D - stop,
                getZ() + MineLayout.dirZ(way) * MineLayout.STATION);
    }

    /** The tunnel somebody looks towards. */
    private static int looking(float yaw) {
        double x = -Math.sin(Math.toRadians(yaw));
        double z = Math.cos(Math.toRadians(yaw));
        return Math.abs(x) > Math.abs(z) ? x > 0.0D ? 2 : 3 : z > 0.0D ? 0 : 1;
    }

    /** So Minecraft never saves the cage with a player who leaves the server in it. */
    @Override
    public boolean hasExactlyOnePlayerPassenger() {
        return false;
    }

    // --- running ------------------------------------------------------------------

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) {
            glide();
            return;
        }
        if (this.exhibit) {
            return;
        }
        Mine mine = ColonyMines.get(level.getServer()).peek(this.colony);
        if (mine == null || mine.shaft().getY() + TOP != ropeTop()) {
            this.gone = true;
            ejectPassengers();
            discard();
            return;
        }
        if (this.tickCount % 10 == 1) {
            look(level, mine);
        }
        for (Entity rider : List.copyOf(getPassengers())) {
            if (rider.isRemoved()) {
                rider.stopRiding(); // a player who left the server
            }
        }
        catchPeople(level, mine);
        move(level);
    }

    /** Reads the stops again, and who waits at one. */
    private void look(ServerLevel level, Mine mine) {
        this.stops = mine.stops();
        List<Integer> firm = new ArrayList<>();
        for (int stop : this.stops) {
            Mine.Level there = mine.level(stop);
            if (stop == 0 || there != null && there.reachable()) {
                firm.add(stop);
            }
        }
        this.landings = firm;
        this.rides.keySet().removeIf(id -> getPassengers().stream().noneMatch(rider -> rider.getUUID().equals(id)));
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator() || player.isPassenger() || Math.abs(player.getX() - getX()) > CALL_REACH
                    || Math.abs(player.getZ() - getZ()) > CALL_REACH) {
                continue;
            }
            double deep = ropeTop() - TOP + 1.0D - player.getY();
            int stop = LiftRules.closest(firm, deep);
            if (Math.abs(stop - deep) <= 2.0D && !standsAt(stop)) {
                this.calls.add(stop);
            }
        }
    }

    /** Nobody falls to their death in the shaft: who drops in at the cage is caught, the rest are fetched. */
    private void catchPeople(ServerLevel level, Mine mine) {
        AABB shaft = new AABB(getX() - 1.4D, ropeTop() - TOP - mine.deepest() - 1.0D, getZ() - 1.4D,
                getX() + 1.4D, ropeTop() - TOP + 3.0D, getZ() + 1.4D);
        boolean floor = !level.getBlockState(blockPosition().below())
                .getCollisionShape(level, blockPosition().below()).isEmpty();
        for (LivingEntity who : level.getEntitiesOfClass(LivingEntity.class, shaft,
                who -> who.isAlive() && !who.isPassenger() && !(who instanceof Enemy))) {
            if (who instanceof Player player && (player.isSpectator() || player.getAbilities().flying)) {
                continue;
            }
            who.resetFallDistance();
            if (!(who instanceof Player) && !(who instanceof PathfinderMob)) {
                continue;
            }
            double above = who.getY() - getY();
            boolean passed = above < 0.0D && who.yo >= getY();
            double off = Math.max(Math.abs(who.getX() - getX()), Math.abs(who.getZ() - getZ()));
            boolean here = above > -1.2D && above < 1.2D || passed;
            if (here && hasRoom()) {
                boolean caught = who instanceof ColonistEntity ? !who.onGround() && !floor
                        : who instanceof Player ? floor ? off < 0.8D : !who.onGround() && off < 1.35D : true;
                if (caught) {
                    board(who);
                }
            } else if (!here && this.tickCount % 10 == 0 && !(who instanceof ColonistEntity && who.onGround())) {
                this.calls.add(LiftRules.closest(this.stops, ropeTop() - TOP + 1.0D - who.getY()));
            }
        }
    }

    private void move(ServerLevel level) {
        if (this.wait > 0) {
            this.wait--;
            return;
        }
        this.calls.removeIf(stop -> standsAt(stop) || !this.stops.contains(stop));
        Set<Integer> wanted = new TreeSet<>(this.calls);
        for (Entity rider : getPassengers()) {
            Ride ride = this.rides.computeIfAbsent(rider.getUUID(), id -> new Ride(0, 0, false));
            int stop = LiftRules.closest(ride.stay() ? this.stops : this.landings, ride.depth());
            if (!ride.stay() || !standsAt(stop)) {
                wanted.add(stop);
            }
            if (rider instanceof Player) {
                // A player may get off at every level on the way, so it stops there.
                for (int level1 : this.landings) {
                    if (!standsAt(level1) && (level1 - this.at) * (stop - level1) > 0.0D) {
                        wanted.add(level1);
                    }
                }
            }
        }
        int target = LiftRules.next(wanted, this.at, this.heading);
        if (target < 0) {
            this.heading = 0;
            return;
        }
        if (!standsAt(target)) {
            this.heading = target > this.at ? 1 : -1;
            this.at = LiftRules.move(this.at, target);
            setPos(getX(), ropeTop() - TOP + 1.0D - this.at, getZ());
            if (!standsAt(target)) {
                return;
            }
            level.playSound(null, blockPosition(), SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, 0.35F, 0.6F);
        }
        this.calls.remove(target);
        boolean stayed = false;
        for (Entity rider : List.copyOf(getPassengers())) {
            Ride ride = this.rides.get(rider.getUUID());
            if (ride != null && !ride.stay() && LiftRules.closest(this.landings, ride.depth()) == target) {
                rider.stopRiding();
            } else if (rider instanceof Player) {
                stayed = true;
            }
        }
        this.wait = stayed ? LiftRules.WAIT_TICKS : BOARD_TICKS;
    }

    // --- smooth movement on the client ----------------------------------------------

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
    }
    *///?} else {
    /*@Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps, boolean teleport) {
        this.lerpTarget = new Vec3(x, y, z);
        this.lerpSteps = Math.max(1, steps);
    }
    *///?}

    // --- what the world does to it ----------------------------------------------------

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
        return !this.exhibit && !isRemoved();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected boolean canRide(Entity vehicle) {
        return false;
    }

    //? if >=1.21.6 {
    @Override
    protected void readAdditionalSaveData(ValueInput input) {
    //?} else {
    /*@Override
    protected void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        ValueInput input = ValueInput.of(tag, this.registryAccess());
    *///?}
        this.exhibit = input.getBooleanOr("Still", false);
        this.entityData.set(DATA_TOP, input.getIntOr("RopeTop", 0));
        this.at = depth();
        try {
            this.colony = UUID.fromString(input.getStringOr("Colony", ""));
        } catch (IllegalArgumentException e) {
            this.colony = null;
        }
    }

    //? if >=1.21.6 {
    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
    //?} else {
    /*@Override
    protected void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        ValueOutput output = ValueOutput.of(tag, this.registryAccess());
    *///?}
        output.putBoolean("Still", this.exhibit);
        output.putInt("RopeTop", ropeTop());
        output.putString("Colony", this.colony == null ? "" : this.colony.toString());
    }
}
