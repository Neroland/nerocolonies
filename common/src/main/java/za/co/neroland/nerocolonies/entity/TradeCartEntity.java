package za.co.neroland.nerocolonies.entity;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import za.co.neroland.nerocolonies.registry.NeroColoniesEntityTypes;

/**
 * A caravan or an expedition party on the road. It is only a picture: the goods and the Nerans stay
 * in the colony's records, a moving one is never saved, and it cannot be hurt, pushed, ridden or picked.
 *
 * <p>The server moves it with {@link #moveAlong} every tick; without a call for
 * {@value #ORPHAN_TICKS} ticks it removes itself. Each client works out for itself where the people
 * walk: one ahead between the shafts, the others behind along the way the cart came, each on the
 * ground under its own feet.
 */
public class TradeCartEntity extends Entity {

    /** The most people one cart shows. */
    public static final int MAX_WALKERS = 5;
    /** The fullest a cart looks. */
    public static final int MAX_LOAD = 3;

    private static final int ORPHAN_TICKS = 40;

    private static final EntityDataAccessor<Integer> DATA_WALKERS =
            SynchedEntityData.defineId(TradeCartEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_LOAD =
            SynchedEntityData.defineId(TradeCartEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_PARTY =
            SynchedEntityData.defineId(TradeCartEntity.class, EntityDataSerializers.BOOLEAN);

    /** How far ahead of the axle the puller walks, in blocks. */
    private static final double PULLER_AHEAD = 1.4D;
    /** How far behind the axle the first follower walks, and the gap between two people. */
    private static final double FOLLOWER_BEHIND = 1.7D;
    private static final double WALKER_GAP = 1.15D;
    /** The way back is kept as points this far apart, a little longer than the longest file. */
    private static final double TRAIL_STEP = 0.2D;
    private static final int TRAIL_POINTS = 36;
    /** A step longer than this is a jump, not a walk: the file closes up at once. */
    private static final double JUMP_SQ = 36.0D;
    private static final float TURN_PER_TICK = 14.0F;

    private int silent;
    private boolean still;

    // Client only: what is drawn, worked out once a tick.
    private final Walker[] file = new Walker[MAX_WALKERS];
    private final Deque<Vec3> trail = new ArrayDeque<>();
    private Vec3 lastSeen;
    private float shownYaw;
    private float shownYawO;
    private float travelled;
    private float travelledO;
    private float pace;
    private float paceO;

    //? if >=1.21.5 && <26.3 {
    /*private final net.minecraft.world.entity.InterpolationHandler interpolation =
            new net.minecraft.world.entity.InterpolationHandler(this);
    *///?}
    //? if <1.21.5 {
    /*private int lerpSteps;
    private Vec3 lerpTarget = Vec3.ZERO;
    private float lerpYaw;
    *///?}

    @SuppressWarnings("this-escape") // idiomatic Minecraft constructor wiring
    public TradeCartEntity(EntityType<? extends TradeCartEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        setNoGravity(true);
        //? if >=26.3 {
        setPermanentlyInvulnerable(true);
        //?} else {
        /*setInvulnerable(true);
        *///?}
        for (int i = 0; i < this.file.length; i++) {
            this.file[i] = new Walker();
        }
    }

    /**
     * Makes one, not yet in the world: put it in place with {@link #moveAlong}, then add it with
     * {@code level.addFreshEntity}.
     *
     * @param party   {@code true} for an expedition party with backpacks and no cart, {@code false}
     *                for a caravan with a handcart
     * @param walkers how many people, 1 to {@value #MAX_WALKERS}
     * @param load    how full the cart looks, 0 to {@value #MAX_LOAD}
     */
    public static TradeCartEntity create(ServerLevel level, boolean party, int walkers, int load) {
        TradeCartEntity cart = new TradeCartEntity(NeroColoniesEntityTypes.TRADE_CART.get(), level);
        cart.entityData.set(DATA_PARTY, party);
        cart.entityData.set(DATA_WALKERS, Math.clamp(walkers, 1, MAX_WALKERS));
        cart.setLoad(load);
        return cart;
    }

    /** Moves it to {@code pos} (the ground under the axle), looking along {@code yaw}. Call it every tick. */
    public void moveAlong(Vec3 pos, float yaw) {
        this.silent = 0;
        setYRot(yaw);
        setPos(pos.x, pos.y, pos.z);
    }

    /** Leaves it standing where it is until something removes it: the gallery and the demo world. */
    public void standStill() {
        this.still = true;
    }

    public void setLoad(int load) {
        this.entityData.set(DATA_LOAD, Math.clamp(load, 0, MAX_LOAD));
    }

    public int walkers() {
        return Math.clamp(this.entityData.get(DATA_WALKERS), 1, MAX_WALKERS);
    }

    public int load() {
        return Math.clamp(this.entityData.get(DATA_LOAD), 0, MAX_LOAD);
    }

    /** Whether this is an expedition party on foot rather than a caravan with a cart. */
    public boolean isParty() {
        return this.entityData.get(DATA_PARTY);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_WALKERS, 1);
        builder.define(DATA_LOAD, 0);
        builder.define(DATA_PARTY, false);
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
        lerpTowards(x, y, z, yRot, steps);
    }
    *///?} else {
    /*@Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps, boolean teleport) {
        lerpTowards(x, y, z, yRot, steps);
    }
    *///?}

    //? if <1.21.5 {
    /*private void lerpTowards(double x, double y, double z, float yaw, int steps) {
        this.lerpTarget = new Vec3(x, y, z);
        this.lerpYaw = yaw;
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
                this.lerpSteps--;
            }
            *///?}
            walkOn();
            return;
        }
        if (!this.still && ++this.silent > ORPHAN_TICKS) {
            discard();
        }
    }

    /** One client tick of walking: the trail, the pace and where every person now is. */
    private void walkOn() {
        Vec3 here = position();
        boolean jumped = this.lastSeen == null || this.lastSeen.distanceToSqr(here) > JUMP_SQ;
        this.shownYawO = this.shownYaw;
        this.travelledO = this.travelled;
        this.paceO = this.pace;
        if (jumped) {
            this.trail.clear();
            this.shownYaw = getYRot();
            this.shownYawO = this.shownYaw;
        } else {
            double dx = here.x - this.lastSeen.x;
            double dz = here.z - this.lastSeen.z;
            float step = (float) Math.sqrt(dx * dx + dz * dz);
            this.travelled += step;
            this.pace += (Math.min(1.0F, step * 5.0F) - this.pace) * 0.35F;
            float turn = Mth.wrapDegrees(getYRot() - this.shownYaw);
            this.shownYaw += Math.clamp(turn, -TURN_PER_TICK, TURN_PER_TICK);
        }
        this.lastSeen = here;
        if (this.trail.isEmpty() || this.trail.peekFirst().distanceToSqr(here) > TRAIL_STEP * TRAIL_STEP) {
            this.trail.addFirst(here);
            if (this.trail.size() > TRAIL_POINTS) {
                this.trail.removeLast();
            }
        }
        int people = walkers();
        boolean party = isParty();
        for (int i = 0; i < people; i++) {
            Walker walker = this.file[i];
            double behind;
            if (party) {
                behind = i * WALKER_GAP;
            } else {
                behind = i == 0 ? -PULLER_AHEAD : FOLLOWER_BEHIND + (i - 1) * WALKER_GAP;
            }
            // Everyone but the leader walks a little to one side, so a file does not look like a rail.
            double side = i == 0 ? 0.0D : (i % 2 == 0 ? 0.32D : -0.32D);
            place(walker, here, behind, side, jumped);
        }
    }

    private void place(Walker walker, Vec3 here, double behind, double side, boolean jumped) {
        Vec3 ahead = facing(this.shownYaw);
        Vec3 spot;
        float yaw;
        if (behind <= 0.0D) {
            spot = here.subtract(ahead.scale(behind));
            yaw = this.shownYaw;
        } else {
            Vec3 from = here;
            Vec3 heading = ahead;
            double left = behind;
            spot = null;
            for (Iterator<Vec3> points = this.trail.iterator(); points.hasNext() && spot == null;) {
                Vec3 to = points.next();
                Vec3 leg = new Vec3(from.x - to.x, 0.0D, from.z - to.z);
                double length = leg.length();
                if (length < 1.0E-4D) {
                    continue;
                }
                heading = leg.scale(1.0D / length);
                if (length >= left) {
                    spot = from.lerp(to, left / length);
                } else {
                    left -= length;
                    from = to;
                }
            }
            if (spot == null) {
                spot = from.subtract(heading.scale(left));
            }
            yaw = (float) (Mth.atan2(-heading.x, heading.z) * Mth.RAD_TO_DEG);
        }
        Vec3 across = facing(yaw);
        double x = spot.x - across.z * side;
        double z = spot.z + across.x * side;
        double y = ground(x, spot.y, z);
        walker.xo = jumped || !walker.shown ? x : walker.x;
        walker.yo = jumped || !walker.shown ? y : walker.y;
        walker.zo = jumped || !walker.shown ? z : walker.z;
        walker.yawO = jumped || !walker.shown ? yaw : walker.yaw;
        walker.x = x;
        walker.y = walker.yo + (y - walker.yo) * 0.45D;
        walker.z = z;
        walker.yaw = walker.yawO + Math.clamp(Mth.wrapDegrees(yaw - walker.yawO), -TURN_PER_TICK, TURN_PER_TICK);
        walker.shown = true;
    }

    /** The top of the ground near {@code y} at a spot, or {@code y} where there is none within two blocks. */
    private double ground(double x, double y, double z) {
        BlockPos.MutableBlockPos cell = new BlockPos.MutableBlockPos();
        int top = Mth.floor(y + 0.1D) + 1;
        for (int cy = top; cy >= top - 3; cy--) {
            cell.set(Mth.floor(x), cy, Mth.floor(z));
            VoxelShape shape = level().getBlockState(cell).getCollisionShape(level(), cell);
            if (!shape.isEmpty()) {
                double height = cy + shape.max(Direction.Axis.Y);
                if (height <= y + 1.1D) {
                    return height;
                }
            }
        }
        return y;
    }

    private static Vec3 facing(float yaw) {
        float angle = yaw * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(angle), 0.0D, Mth.cos(angle));
    }

    // --- What the renderer reads (client) ---

    /** One person of the file, or {@code null} before the first client tick. */
    public Walker walker(int index) {
        Walker walker = this.file[index];
        return walker.shown ? walker : null;
    }

    public float yawAt(float partialTick) {
        return Mth.rotLerp(partialTick, this.shownYawO, this.shownYaw);
    }

    /** Blocks travelled so far, for the wheels and the walk. */
    public float travelledAt(float partialTick) {
        return Mth.lerp(partialTick, this.travelledO, this.travelled);
    }

    /** How strongly the legs swing, 0 to 1. */
    public float paceAt(float partialTick) {
        return Mth.lerp(partialTick, this.paceO, this.pace);
    }

    /** Where one person of the file is, this client tick and the one before. */
    public static final class Walker {

        private boolean shown;
        private double x;
        private double y;
        private double z;
        private double xo;
        private double yo;
        private double zo;
        private float yaw;
        private float yawO;

        private Walker() {
        }

        public Vec3 at(float partialTick) {
            return new Vec3(Mth.lerp(partialTick, this.xo, this.x), Mth.lerp(partialTick, this.yo, this.y),
                    Mth.lerp(partialTick, this.zo, this.z));
        }

        public float yawAt(float partialTick) {
            return Mth.rotLerp(partialTick, this.yawO, this.yaw);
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

    /** A cart on the road is made anew by its trade; only one left standing on show is kept. */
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
        this.entityData.set(DATA_PARTY, input.getBooleanOr("Party", false));
        this.entityData.set(DATA_WALKERS, Math.clamp(input.getIntOr("Walkers", 1), 1, MAX_WALKERS));
        setLoad(input.getIntOr("Load", 0));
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
        output.putBoolean("Party", isParty());
        output.putInt("Walkers", walkers());
        output.putInt("Load", load());
    }
}
