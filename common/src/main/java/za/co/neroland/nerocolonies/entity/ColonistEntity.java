package za.co.neroland.nerocolonies.entity;

import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyPermissions;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.colony.PathWork;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.content.ProfessionDefinition;
import za.co.neroland.nerocolonies.entity.ai.DayCycle;
import za.co.neroland.nerocolonies.entity.ai.EatGoal;
import za.co.neroland.nerocolonies.entity.ai.GuardTargetGoal;
import za.co.neroland.nerocolonies.entity.ai.HoldClaimGoal;
import za.co.neroland.nerocolonies.entity.ai.MoveToHomeGoal;
import za.co.neroland.nerocolonies.entity.ai.MoveToWorkstationGoal;
import za.co.neroland.nerocolonies.entity.ai.SocialiseGoal;
import za.co.neroland.nerocolonies.entity.ai.WorkGoal;
import za.co.neroland.nerocolonies.entity.ai.nav.NeranNavigation;
import za.co.neroland.nerocolonies.entity.ai.profession.PenWork;
import za.co.neroland.nerocolonies.entity.ai.profession.WorkLedger;
import za.co.neroland.nerocolonies.entity.ai.profession.WorkLoad;

/**
 * A Neran: one of the people of a Neroland colony.
 *
 * <h2>What a Neran carries</h2>
 *
 * <p>Colony id, home, workstation and job; whether it arrived as a founder and when; its
 * <b>profession</b> and <b>experience</b> in it; a <b>small carry inventory</b> (nine slots) for
 * tools and loads; whether it is a <b>child</b> and when it was born; and an optional
 * <b>display name</b> drawn from the language file's name pool. Still nothing player-shaped: a Neran
 * does not know who owns its colony, so it is never in scope for a data-erasure request.
 *
 * <h2>Behaviour</h2>
 *
 * <p>A daily schedule (see {@link DayCycle}): work, a midday meal at a granary or canteen, an
 * evening near the plaza, and sleep at home. At work a Neran runs its trade's behaviour around its
 * workplace — farmers harvest and replant, foresters fell and replant, and so on — and gathers its
 * trade's share of the colony's goods on the colony tick whether or not anyone is watching. Guards
 * (and only guards) fight: hostile mobs, and players on the colony's Enemy list, inside the claim
 * plus a margin. Children play and grow up.
 *
 * <h2>Performance</h2>
 *
 * <p>With no member within {@code aiActiveRadius} a Neran goes <em>quiet</em>: goals start only
 * during a short pulse every {@value za.co.neroland.nerocolonies.entity.ai.AiBudget#QUIET_PERIOD}
 * ticks, which always overlaps a full goal-selector tick whatever the entity id's parity. A walk
 * that has started always finishes.
 */
public class ColonistEntity extends PathfinderMob {

    private static final EntityDataAccessor<Boolean> DATA_CHILD =
            SynchedEntityData.defineId(ColonistEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Byte> DATA_STATUS =
            SynchedEntityData.defineId(ColonistEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<String> DATA_PROFESSION =
            SynchedEntityData.defineId(ColonistEntity.class, EntityDataSerializers.STRING);
    /** What the Neran is doing, synced so the name tag can say it. Ordinal of {@link WorkLedger.Task}. */
    private static final EntityDataAccessor<Byte> DATA_TASK =
            SynchedEntityData.defineId(ColonistEntity.class, EntityDataSerializers.BYTE);
    /** The last finished stroke. Ordinal of {@link WorkLedger.Result}. */
    private static final EntityDataAccessor<Byte> DATA_RESULT =
            SynchedEntityData.defineId(ColonistEntity.class, EntityDataSerializers.BYTE);
    /** Blocks, crops or catches gathered this session. Not saved. */
    private static final EntityDataAccessor<Integer> DATA_GATHERED =
            SynchedEntityData.defineId(ColonistEntity.class, EntityDataSerializers.INT);
    /** Why this Neran is or is not working. Empty unless worker debug is on. */
    private static final EntityDataAccessor<String> DATA_DEBUG =
            SynchedEntityData.defineId(ColonistEntity.class, EntityDataSerializers.STRING);

    /** Whether a Porter pushes its handcart: a picture only, the goods are in its pocket (since 2.0.0). */
    private static final EntityDataAccessor<Boolean> DATA_HANDCART =
            SynchedEntityData.defineId(ColonistEntity.class, EntityDataSerializers.BOOLEAN);

    /** Carry slots. */
    public static final int INVENTORY_SLOTS = 9;

    /** Size of the lang-file name pool ({@code neran.nerocolonies.name.0..N-1}). */
    public static final int NAME_POOL = 64;

    private static final int DAY_CYCLE_INTERVAL = 20;
    private static final int GROWTH_CHECK_INTERVAL = 200;
    private static final long TICKS_PER_DAY = 24_000L;
    private static final int PATH_CHECK_INTERVAL = 10;

    /** The transient walking-speed bonus on colony paths (never saved, never on a player). */
    //? if >=1.21 {
    private static final Identifier PATH_SPEED_ID = Identifier.fromNamespaceAndPath("nerocolonies", "path_speed");
    //?} else {
    /*private static final UUID PATH_SPEED_ID = UUID.fromString("3f6c2a8e-7b1d-4e59-9a0c-5d2e8f41b7c3");
    *///?}

    @Nullable
    private UUID colonyId;
    @Nullable
    private BlockPos homePos;
    @Nullable
    private BlockPos jobStationPos;
    @Nullable
    private Identifier jobId;
    private boolean founder;
    private long arrivedAt;

    @Nullable
    private Identifier professionId;
    private int professionXp;
    private final SimpleContainer inventory = new SimpleContainer(INVENTORY_SLOTS);
    private long bornAt = -1L;

    private int presenceCountdown;
    private boolean memberNearby = true;
    private int quietCountdown;
    private int quietPulse;
    private DayCycle.Phase phase = DayCycle.Phase.WORK;
    private int dayCycleCountdown;
    private int growthCountdown;
    private int pathCheckCountdown;
    /** The path bonus applied now (a fraction), 0 when none. */
    private double pathBonus;
    /** The path column this Neran stood on last, so that standing still is not footfall. Session only. */
    private long lastPathColumn = Long.MIN_VALUE;

    /** Session-only work state: field, quarry, tree, load, last productive time. Never saved. */
    private final za.co.neroland.nerocolonies.entity.ai.profession.WorkMemory workMemory =
            new za.co.neroland.nerocolonies.entity.ai.profession.WorkMemory();

    @Nullable
    private Colony cachedColony;
    private long colonyCachedAt = ColonyLookup.UNSEEN;

    public ColonistEntity(EntityType<? extends ColonistEntity> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            this.setDropChance(slot, 0.0F); // tools come from, and return to, colony storage
        }
    }

    /** Ordinary people; guards hit a little harder because they carry a weapon. */
    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.28D)
                .add(Attributes.FOLLOW_RANGE, 32.0D)
                .add(Attributes.ATTACK_DAMAGE, 3.0D);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new NeranNavigation(this, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_CHILD, false);
        builder.define(DATA_STATUS, (byte) 0);
        builder.define(DATA_PROFESSION, "");
        builder.define(DATA_TASK, (byte) 0);
        builder.define(DATA_RESULT, (byte) 0);
        builder.define(DATA_GATHERED, 0);
        builder.define(DATA_DEBUG, "");
        builder.define(DATA_HANDCART, false);
    }

    //? if <1.20.5 {
    /*@Override
    protected float getStandingEyeHeight(net.minecraft.world.entity.Pose pose,
            net.minecraft.world.entity.EntityDimensions dimensions) {
        return 1.62F;
    }
    *///?}

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(0, new za.co.neroland.nerocolonies.entity.ai.LeaveMineGoal(this));
        this.goalSelector.addGoal(0, new za.co.neroland.nerocolonies.entity.ai.TourGoal(this, 1.0D));
        this.goalSelector.addGoal(1, new OpenDoorGoal(this, true));
        this.goalSelector.addGoal(1, new GuardMeleeGoal(this));
        // Work is 1, travel is 2. On 26.3 a goal takes a flag only from a strictly higher number,
        // so work must be able to take move away from the walk-to-station goal.
        this.goalSelector.addGoal(za.co.neroland.nerocolonies.entity.ai.WorkArbitration.WORK, new WorkGoal(this));
        this.goalSelector.addGoal(za.co.neroland.nerocolonies.entity.ai.WorkArbitration.TRAVEL,
                new MoveToWorkstationGoal(this, 1.0D));
        this.goalSelector.addGoal(za.co.neroland.nerocolonies.entity.ai.WorkArbitration.WORK,
                new za.co.neroland.nerocolonies.entity.ai.LearnGoal(this));
        this.goalSelector.addGoal(za.co.neroland.nerocolonies.entity.ai.WorkArbitration.WORK,
                new za.co.neroland.nerocolonies.entity.ai.RideTramGoal(this, 1.0D));
        this.goalSelector.addGoal(1, new za.co.neroland.nerocolonies.entity.ai.TakeCoverGoal(this, 1.25D));
        this.goalSelector.addGoal(1, new za.co.neroland.nerocolonies.entity.ai.ManWallGoal(this, 1.15D));
        this.goalSelector.addGoal(1, new za.co.neroland.nerocolonies.entity.ai.ComeDownGoal(this, 1.0D));
        this.goalSelector.addGoal(2, new EatGoal(this, 0.9D));
        this.goalSelector.addGoal(2, new SocialiseGoal(this, 0.8D));
        this.goalSelector.addGoal(3, new MoveToHomeGoal(this, 0.9D));
        this.goalSelector.addGoal(4, new HoldClaimGoal(this, 1.0D));
        this.goalSelector.addGoal(6, new GatedStrollGoal(this, 0.7D));
        this.goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 6.0F));
        this.goalSelector.addGoal(9, new RandomLookAroundGoal(this));
        // Guards only: see GuardTargetGoal for the rule (hostile mobs and listed enemies, nothing else).
        this.targetSelector.addGoal(1, new GuardTargetGoal(this));
    }

    // --- colony binding -----------------------------------------------------

    @Nullable
    public UUID colonyId() {
        return this.colonyId;
    }

    public void bind(UUID colony) {
        this.colonyId = colony;
    }

    @Nullable
    public BlockPos homePos() {
        return this.homePos;
    }

    public void setHomePos(@Nullable BlockPos pos) {
        this.homePos = pos == null ? null : pos.immutable();
    }

    @Nullable
    public BlockPos jobStationPos() {
        return this.jobStationPos;
    }

    public void setJobStationPos(@Nullable BlockPos pos) {
        this.jobStationPos = pos == null ? null : pos.immutable();
    }

    @Nullable
    public Identifier jobId() {
        return this.jobId;
    }

    public void setJobId(@Nullable Identifier job) {
        this.jobId = job;
    }

    public boolean isFounder() {
        return this.founder;
    }

    public long arrivedAt() {
        return this.arrivedAt;
    }

    public void markArrival(long gameTime, boolean asFounder) {
        this.arrivedAt = gameTime;
        this.founder = asFounder;
    }

    // --- profession, age, name ------------------------------------------------

    @Nullable
    public Identifier professionId() {
        return this.professionId;
    }

    /** The profession definition, or null. */
    @Nullable
    public ProfessionDefinition profession() {
        return this.professionId == null ? null : ColonyDefinitions.profession(this.professionId).orElse(null);
    }

    /** Sets (or clears) the profession; xp resets when the trade changes. */
    public void setProfession(@Nullable Identifier profession) {
        if (profession == null ? this.professionId == null : profession.equals(this.professionId)) {
            return;
        }
        returnToolToStorage();
        // What it knew of the old trade is kept, and what it knows of the new one is where it starts (2.0.0).
        int known = za.co.neroland.nerocolonies.colony.school.SchoolCycle.tradeChanged(this, this.professionId,
                this.professionXp, profession);
        this.professionId = profession;
        this.professionXp = known;
        this.entityData.set(DATA_PROFESSION, profession == null ? "" : profession.toString());
        updateHeldTool();
        attachWorkGoals();
    }

    /**
     * Seats the goal selector again. The constructor adds the goals before NBT is read, so a Neran
     * loaded from an older save has its profession only after {@code readAdditionalSaveData}. Calling
     * this then, and whenever a trade is handed out, puts the work goal on a Neran that already
     * exists. The selector is cleared first so the goals are not added twice.
     */
    public void attachWorkGoals() {
        //? if >=1.21.2 {
        this.goalSelector.removeAllGoals(goal -> true);
        this.targetSelector.removeAllGoals(goal -> true);
        this.registerGoals();
        //?} else {
        /*// Before 1.21.2 the selector cannot drop every goal. The constructor already added them,
        // and each goal reads the saved profession on the tick it runs.
        *///?}
    }

    /** The synced profession id string (client side), possibly empty. */
    public String syncedProfession() {
        return this.entityData.get(DATA_PROFESSION);
    }

    public int professionXp() {
        return this.professionXp;
    }

    public void addProfessionXp(int amount) {
        this.professionXp = Math.max(0, this.professionXp + amount);
    }

    /** Level in the current trade, 1-based. */
    public int professionLevel() {
        ProfessionDefinition definition = profession();
        return definition == null ? 1 : definition.levelFor(this.professionXp);
    }

    /** The carry inventory (tools and loads). */
    public SimpleContainer inventory() {
        return this.inventory;
    }

    /** Whether this Neran is a child (synced). */
    public boolean isChildNeran() {
        return this.entityData.get(DATA_CHILD);
    }

    /** Makes this Neran a child born at {@code gameTime}. */
    public void makeChild(long gameTime) {
        this.bornAt = gameTime;
        this.entityData.set(DATA_CHILD, true);
        this.refreshDimensions();
    }

    @Override
    public boolean isBaby() {
        return isChildNeran();
    }

    /** Its name as something to keep while it is away: the key of a generated name, or the text of a name tag. */
    public String nameToKeep() {
        Component name = this.getCustomName();
        if (name == null) {
            return "";
        }
        return name.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents generated
                ? generated.getKey() : name.getString();
    }

    /** Takes a name kept by {@link #nameToKeep()}. */
    public void takeName(String kept) {
        if (!kept.isEmpty()) {
            this.setCustomName(kept.startsWith("neran.nerocolonies.name.") ? Component.translatable(kept)
                    : Component.literal(kept));
        }
    }

    /** Gives this Neran a generated name from the pool, if names are enabled and it has none. */
    public void assignGeneratedName() {
        if (!NeroColoniesConfig.NERAN_NAMES_ENABLED.get() || this.hasCustomName()) {
            return;
        }
        int index = this.random.nextInt(NAME_POOL);
        this.setCustomName(Component.translatable("neran.nerocolonies.name." + index));
    }

    public NeranStatus status() {
        return NeranStatus.byOrdinal(this.entityData.get(DATA_STATUS));
    }

    public void setStatus(NeranStatus status) {
        this.entityData.set(DATA_STATUS, (byte) status.ordinal());
    }

    /** The work this Neran is in, synced to clients. */
    public WorkLedger.Task task() {
        return WorkLedger.Task.byOrdinal(this.entityData.get(DATA_TASK) & 0xFF);
    }

    /** The last stroke this Neran finished, synced to clients. */
    public WorkLedger.Result result() {
        return WorkLedger.Result.byOrdinal(this.entityData.get(DATA_RESULT) & 0xFF);
    }

    /** How much this Neran has gathered since it was loaded. */
    public int gathered() {
        return this.entityData.get(DATA_GATHERED);
    }

    /** The debug line drawn after the name while worker debug is on, or empty. */
    public String debugLine() {
        return this.entityData.get(DATA_DEBUG);
    }

    /** Publishes the debug line. Empty clears it. */
    public void setDebugLine(String line) {
        String next = line == null ? "" : line;
        if (next.length() > 80) {
            next = next.substring(0, 80);
        }
        if (!next.equals(this.entityData.get(DATA_DEBUG))) {
            this.entityData.set(DATA_DEBUG, next);
        }
    }

    /** Publishes the work ledger. Called from the server when a stroke changes it. */
    public void syncWork(WorkLedger.Task task, WorkLedger.Result result, int gathered) {
        byte taskByte = (byte) (task == null ? 0 : task.ordinal());
        byte resultByte = (byte) (result == null ? 0 : result.ordinal());
        if (this.entityData.get(DATA_TASK) != taskByte) {
            this.entityData.set(DATA_TASK, taskByte);
        }
        if (this.entityData.get(DATA_RESULT) != resultByte) {
            this.entityData.set(DATA_RESULT, resultByte);
        }
        if (this.entityData.get(DATA_GATHERED) != gathered) {
            this.entityData.set(DATA_GATHERED, gathered);
        }
    }

    /** Whether it pushes a loaded handcart. */
    public boolean handcart() {
        return this.entityData.get(DATA_HANDCART);
    }

    public void setHandcart(boolean handcart) {
        if (handcart() != handcart) {
            this.entityData.set(DATA_HANDCART, handcart);
        }
    }

    public DayCycle.Phase phase() {
        return this.phase;
    }

    /** Whether it is night for this Neran. */
    public boolean isNight() {
        return this.phase == DayCycle.Phase.SLEEP;
    }

    /** Whether this Neran is a guard (and so may fight). */
    public boolean isGuard() {
        return GUARD.equals(this.professionId) && !isChildNeran();
    }

    /** The guard profession id. */
    public static final Identifier GUARD = Identifier.fromNamespaceAndPath("nerocolonies", "guard");

    /** Holds the trade's tool if the colony could provide one, otherwise empty hands. */
    public void updateHeldTool() {
        ProfessionDefinition definition = profession();
        ItemStack tool = ItemStack.EMPTY;
        if (definition != null && !isChildNeran()) {
            for (int i = 0; i < this.inventory.getContainerSize(); i++) {
                ItemStack stack = this.inventory.getItem(i);
                if (!stack.isEmpty() && definition.toolItem() != null && stack.is(definition.toolItem())) {
                    tool = stack.copyWithCount(1);
                    break;
                }
            }
        }
        this.setItemSlot(EquipmentSlot.MAINHAND, tool);
    }

    /** This Neran's session-only work memory (see {@code WorkMemory}); never saved. */
    public za.co.neroland.nerocolonies.entity.ai.profession.WorkMemory workMemory() {
        return this.workMemory;
    }

    /** Whether the Neran carries its trade's tool (or the trade needs none). */
    public boolean hasTool() {
        ProfessionDefinition definition = profession();
        return definition == null || definition.toolItem() == null
                || this.inventory.hasAnyMatching(stack -> stack.is(definition.toolItem()));
    }

    /**
     * Puts everything this Neran carries (its tool and any goods) back in colony storage, never voided, and
     * shuts any pen gate it was herding through. Called before a Neran leaves its colony for lost housing,
     * so goods it was walking to storage are not lost with it.
     */
    public void returnInventoryToStorage() {
        if (this.level() instanceof ServerLevel serverLevel) {
            PenWork.release(serverLevel, this, colony()); // a pen gate it was herding through is shut
        }
        returnToolToStorage();
    }

    /**
     * A Neran whose colony is gone (dissolved) drops the goods it was carrying where it stands, so nothing
     * waits in its pocket for a colony that will never take it. Its own tool stays with it.
     */
    private void dropGoodsIfOrphaned(ServerLevel level) {
        if (this.colonyId == null || colony() != null || this.inventory.isEmpty()) {
            return;
        }
        ProfessionDefinition definition = profession();
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack stack = this.inventory.getItem(i);
            if (stack.isEmpty() || (definition != null && definition.toolItem() != null
                    && stack.is(definition.toolItem()))) {
                continue;
            }
            this.inventory.setItem(i, ItemStack.EMPTY);
            //? if >=1.21.2 {
            this.spawnAtLocation(level, stack);
            //?} else {
            /*this.spawnAtLocation(stack);
            *///?}
        }
    }

    /** Puts a carried tool back in colony storage (on a trade change); never voided. */
    private void returnToolToStorage() {
        if (!(this.level() instanceof ServerLevel level) || this.colonyId == null) {
            return;
        }
        Colony colony = colony();
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack stack = this.inventory.removeItemNoUpdate(i);
            if (stack.isEmpty()) {
                continue;
            }
            int left = colony == null ? stack.getCount()
                    : ColonyStorage.insert(level.getServer(), this.colonyId, stack.copy(),
                            ColonyStorage.usableSlots(level, colony));
            if (left > 0) {
                //? if >=1.21.2 {
                this.spawnAtLocation(level, stack.copyWithCount(left));
                //?} else {
                /*this.spawnAtLocation(stack.copyWithCount(left));
                *///?}
            }
        }
    }

    /** Counts a stuck event for this Neran's colony (aggregate only). */
    public void reportStuck() {
        if (this.colonyId != null && this.level() instanceof ServerLevel level) {
            ColonyLife store = ColonyLife.get(level.getServer());
            store.life(this.colonyId).countStuck();
            store.touch();
        }
    }

    /**
     * The colony record this Neran belongs to, cached for {@value ColonyLookup#CACHE_TICKS} ticks.
     * A Neran that has not looked yet uses {@link ColonyLookup#UNSEEN}, which must count as due:
     * subtracting the game time from it overflows, and the record would stay null.
     */
    @Nullable
    public Colony colony() {
        if (this.colonyId == null || !(this.level() instanceof ServerLevel level)) {
            return null;
        }
        long now = level.getGameTime();
        if (ColonyLookup.due(this.colonyCachedAt, now, ColonyLookup.CACHE_TICKS)) {
            this.cachedColony = ColonyState.get(level.getServer()).colony(this.colonyId);
            this.colonyCachedAt = now;
        }
        return this.cachedColony;
    }

    // --- AI budget, schedule, growth ------------------------------------------

    public boolean aiActive() {
        return new za.co.neroland.nerocolonies.entity.ai.AiBudget.State(
                this.memberNearby, this.presenceCountdown, this.quietCountdown, this.quietPulse).active()
                || za.co.neroland.nerocolonies.colony.tour.Tours.guiding(this);
    }

    /**
     * Why {@link #aiActive()} is false, in words the debug line can show. No player name is included.
     */
    public String quietReason() {
        boolean noAi = this.isNoAi();
        int radius = NeroColoniesConfig.AI_ACTIVE_RADIUS.get();
        Colony colony = colony();
        int nearest = -1;
        if (!noAi && radius > 0 && colony != null && this.level() instanceof ServerLevel level) {
            nearest = nearestMemberBlocks(level, colony);
        }
        return za.co.neroland.nerocolonies.entity.ai.AiBudget.quietReason(
                noAi, radius, colony != null, nearest);
    }

    /** Blocks to the nearest owner or access-list member in this dimension, or -1 when there is none. */
    private int nearestMemberBlocks(ServerLevel level, Colony colony) {
        double best = Double.MAX_VALUE;
        boolean found = false;
        for (ServerPlayer player : level.players()) {
            if (!colony.isMember(player.getUUID())) {
                continue;
            }
            double distance = player.distanceToSqr(this);
            if (distance < best) {
                best = distance;
                found = true;
            }
        }
        if (!found) {
            return -1;
        }
        return (int) Math.sqrt(best);
    }

    //? if >=1.21.2 {
    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
    //?} else {
    /*@Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        ServerLevel level = (ServerLevel) this.level();
    *///?}
        za.co.neroland.nerocolonies.entity.ai.AiBudget.State budget =
                new za.co.neroland.nerocolonies.entity.ai.AiBudget.State(
                        this.memberNearby, this.presenceCountdown, this.quietCountdown, this.quietPulse)
                        .tick(anyMemberNearby(level));
        this.memberNearby = budget.memberNearby();
        this.presenceCountdown = budget.presenceCountdown();
        this.quietCountdown = budget.quietCountdown();
        this.quietPulse = budget.quietPulse();
        if (--this.dayCycleCountdown <= 0) {
            this.dayCycleCountdown = DAY_CYCLE_INTERVAL;
            DayCycle.Phase next = DayCycle.phase(level, this.phase);
            if (next == DayCycle.Phase.EAT && za.co.neroland.nerocolonies.colony.GalleryExhibit.is(colonyId())) {
                next = DayCycle.Phase.WORK; // the demo world's clock stands at noon: the exhibit works through lunch
            }
            if (next != this.phase) {
                this.phase = next;
                if (next == DayCycle.Phase.SLEEP) {
                    setStatus(NeranStatus.SLEEPING);
                } else if (status() == NeranStatus.SLEEPING) {
                    setStatus(NeranStatus.NONE);
                }
            }
        }
        if (--this.growthCountdown <= 0) {
            this.growthCountdown = GROWTH_CHECK_INTERVAL;
            growUpIfDue(level);
            dropGoodsIfOrphaned(level);
        }
        if (--this.pathCheckCountdown <= 0) {
            this.pathCheckCountdown = PATH_CHECK_INTERVAL;
            updatePathSpeed(level);
        }
    }

    /**
     * Walking on a colony path (a block in {@code nerocolonies:paths} under its feet) inside its own
     * colony's claim makes a Neran faster by {@code pathSpeedBonusPercent}. A transient modifier: never
     * saved, so it can never stack across a reload.
     */
    private void updatePathSpeed(ServerLevel level) {
        AttributeInstance speed = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        int percent = Math.max(0, NeroColoniesConfig.PATH_SPEED_BONUS_PERCENT.get());
        double wanted = percent > 0 && onOwnColonyPath(level) ? percent / 100.0D : 0.0D;
        boolean has = speed.getModifier(PATH_SPEED_ID) != null;
        if (wanted == this.pathBonus && has == (wanted > 0.0D)) {
            return;
        }
        if (has) {
            speed.removeModifier(PATH_SPEED_ID);
        }
        this.pathBonus = wanted;
        if (wanted <= 0.0D) {
            return;
        }
        //? if >=1.21 {
        speed.addTransientModifier(new AttributeModifier(PATH_SPEED_ID, wanted,
                AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        //?} else if >=1.20.5 {
        /*speed.addTransientModifier(new AttributeModifier(PATH_SPEED_ID, "nerocolonies:path_speed",
                wanted, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        *///?} else {
        /*speed.addTransientModifier(new AttributeModifier(PATH_SPEED_ID, "nerocolonies:path_speed",
                wanted, AttributeModifier.Operation.MULTIPLY_BASE));
        *///?}
    }

    /** Whether this Neran stands on a colony path inside its own colony's claim. */
    private boolean onOwnColonyPath(ServerLevel level) {
        Colony colony = colony();
        if (colony == null || !level.dimension().equals(colony.dimension())) {
            return false;
        }
        BlockPos feet = this.blockPosition();
        if (!colony.contains(feet)) {
            return false;
        }
        // A dirt path is lower than a full block, so a Neran on one has its feet in the path block.
        boolean path = level.getBlockState(feet).is(PathWork.PATHS) || level.getBlockState(feet.below()).is(PathWork.PATHS);
        long column = BlockPos.asLong(feet.getX(), 0, feet.getZ());
        if (path && column != this.lastPathColumn) {
            this.lastPathColumn = column;
            za.co.neroland.nerocolonies.colony.streets.Streets.step(colony.colonyId(), feet.getX(), feet.getZ());
        }
        return path;
    }

    private void growUpIfDue(ServerLevel level) {
        if (!isChildNeran()) {
            return;
        }
        long age = level.getGameTime() - this.bornAt;
        if (this.bornAt < 0 || age >= NeroColoniesConfig.CHILD_GROWTH_DAYS.get() * TICKS_PER_DAY) {
            this.entityData.set(DATA_CHILD, false);
            this.bornAt = -1L;
            this.refreshDimensions();
            za.co.neroland.nerocolonies.colony.school.SchoolCycle.grownUp(level, this);
            // A trade is handed out by the colony on its next cycle.
        }
    }

    private boolean anyMemberNearby(ServerLevel level) {
        int radius = NeroColoniesConfig.AI_ACTIVE_RADIUS.get();
        if (radius <= 0) {
            return false;
        }
        Colony colony = colony();
        if (colony == null) {
            return false;
        }
        double radiusSqr = (double) radius * radius;
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(this) <= radiusSqr && colony.isMember(player.getUUID())) {
                return true;
            }
        }
        return false;
    }

    // --- interaction ----------------------------------------------------------

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (!this.level().isClientSide() && player instanceof ServerPlayer serverPlayer) {
            if (za.co.neroland.nerocolonies.colony.tour.Tours.used(serverPlayer, this)) {
                return InteractionResult.SUCCESS;
            }
            boolean member = ColonyPermissions.check(player, colony(), ColonyPermissions.Action.NERAN);
            if (held.is(Items.NAME_TAG)) {
                // Renaming a Neran is a member's privilege; strangers are told so and nothing happens.
                if (!member) {
                    return InteractionResult.FAIL;
                }
            } else if (member) {
                serverPlayer.sendSystemMessage(Component.translatable("message.nerocolonies.neran.status",
                        this.getName(), Component.translatable(task().key()),
                        Component.translatable(result().key()), gathered()));
                za.co.neroland.nerocolonies.command.JobCommands.told(serverPlayer, this);
                return InteractionResult.SUCCESS;
            }
        }
        return super.mobInteract(player, hand);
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
    public boolean shouldDropExperience() {
        return false;
    }

    @Override
    public void die(DamageSource source) {
        if (this.level() instanceof ServerLevel serverLevel) {
            PenWork.release(serverLevel, this, colony()); // a pen gate it was herding through is shut
        }
        returnToolToStorage(); // a Neran's tools go back to the colony, not onto the ground
        if (this.level() instanceof ServerLevel serverLevel) {
            za.co.neroland.nerocolonies.colony.school.SchoolCycle.gone(serverLevel.getServer(), this.colonyId, getUUID());
        }
        super.die(source);
    }

    // --- persistence --------------------------------------------------------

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
        if (this.colonyId != null) {
            output.putString("ColonyId", this.colonyId.toString());
        }
        putPos(output, "Home", this.homePos);
        putPos(output, "Station", this.jobStationPos);
        if (this.jobId != null) {
            output.putString("JobId", this.jobId.toString());
        }
        output.putBoolean("Founder", this.founder);
        output.putLong("ArrivedAt", this.arrivedAt);
        if (this.professionId != null) {
            output.putString("Profession", this.professionId.toString());
        }
        output.putInt("ProfessionXp", this.professionXp);
        output.putBoolean("Child", isChildNeran());
        output.putLong("BornAt", this.bornAt);
        if (isNoAi()) {
            output.putInt("Pose", status().ordinal()); // somebody on show keeps their seat
        }
        //? if >=1.21.6 {
        this.inventory.storeAsItemList(output.list("Inventory", ItemStack.CODEC));
        //?} else {
        /*output.tag().put("Inventory", this.inventory.createTag(this.registryAccess()));
        *///?}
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
        String rawColony = input.getStringOr("ColonyId", "");
        this.colonyId = rawColony.isEmpty() ? null : parseUuid(rawColony);
        this.homePos = readPos(input, "Home");
        this.jobStationPos = readPos(input, "Station");
        String rawJob = input.getStringOr("JobId", "");
        this.jobId = rawJob.isEmpty() ? null : Identifier.tryParse(rawJob);
        // Nerans saved before 0.3 carry none of the keys below: they read as adult, unnamed,
        // tradeless non-founders that arrived at time zero, and the colony hands them a trade on its
        // next cycle.
        this.founder = input.getBooleanOr("Founder", false);
        this.arrivedAt = input.getLongOr("ArrivedAt", 0L);
        String rawProfession = input.getStringOr("Profession", "");
        this.professionId = rawProfession.isEmpty() ? null : Identifier.tryParse(rawProfession);
        this.entityData.set(DATA_PROFESSION, this.professionId == null ? "" : this.professionId.toString());
        this.professionXp = input.getIntOr("ProfessionXp", 0);
        this.entityData.set(DATA_CHILD, input.getBooleanOr("Child", false));
        this.bornAt = input.getLongOr("BornAt", -1L);
        if (isNoAi()) {
            setStatus(NeranStatus.byOrdinal(input.getIntOr("Pose", 0)));
        }
        //? if >=1.21.6 {
        input.list("Inventory", ItemStack.CODEC).ifPresent(this.inventory::fromItemList);
        //?} else if >=1.21.5 {
        /*this.inventory.fromTag(input.tag().getListOrEmpty("Inventory"), this.registryAccess());
        *///?} else {
        /*this.inventory.fromTag(input.tag().getList("Inventory", net.minecraft.nbt.Tag.TAG_COMPOUND), this.registryAccess());
        *///?}
        // Profession and workplace are on the entity now. Seat the work goal for this save, including
        // one written before work tasks existed (those keys are simply absent and read as defaults).
        if (WorkLoad.needsWorkGoal(new WorkLoad.Legacy(
                this.professionId == null ? "" : this.professionId.toString(), isChildNeran(),
                this.jobStationPos != null, 0, 0, 0))) {
            attachWorkGoals();
        }
    }

    @Nullable
    private static UUID parseUuid(String raw) {
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static void putPos(ValueOutput output, String prefix, @Nullable BlockPos pos) {
        if (pos == null) {
            return;
        }
        output.putInt(prefix + "X", pos.getX());
        output.putInt(prefix + "Y", pos.getY());
        output.putInt(prefix + "Z", pos.getZ());
    }

    @Nullable
    private static BlockPos readPos(ValueInput input, String prefix) {
        //? if >=1.21.6 {
        if (input.getInt(prefix + "X").isEmpty()) {
        //?} else {
        /*if (!input.tag().contains(prefix + "X")) {
        *///?}
            return null;
        }
        return new BlockPos(input.getIntOr(prefix + "X", 0), input.getIntOr(prefix + "Y", 0),
                input.getIntOr(prefix + "Z", 0));
    }

    // --- goals defined here -----------------------------------------------------

    /** The vanilla stroll, started only within the AI budget; children stroll, adults at work do not. */
    private static final class GatedStrollGoal extends WaterAvoidingRandomStrollGoal {

        private final ColonistEntity colonist;

        GatedStrollGoal(ColonistEntity colonist, double speed) {
            super(colonist, speed);
            this.colonist = colonist;
        }

        @Override
        public boolean canUse() {
            if (!this.colonist.aiActive() || this.colonist.phase() == DayCycle.Phase.SLEEP
                    || za.co.neroland.nerocolonies.colony.walls.Alarm.calls(this.colonist)) {
                return false;
            }
            if (this.colonist.isInWater()) {
                trigger(); // nobody floats about in a canal until a player comes near: out of it, now
            }
            return super.canUse();
        }
    }

    /** Vanilla melee, for guards only. */
    private static final class GuardMeleeGoal extends MeleeAttackGoal {

        private final ColonistEntity colonist;

        GuardMeleeGoal(ColonistEntity colonist) {
            super(colonist, 1.1D, true);
            this.colonist = colonist;
        }

        @Override
        public boolean canUse() {
            return this.colonist.isGuard() && super.canUse();
        }

        @Override
        public boolean canContinueToUse() {
            return this.colonist.isGuard() && super.canContinueToUse();
        }

        @Override
        public void start() {
            super.start();
            this.colonist.setStatus(NeranStatus.GUARDING);
        }
    }

    // --- sounds -----------------------------------------------------------------

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.VILLAGER_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource damageSource) {
        return SoundEvents.VILLAGER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.VILLAGER_DEATH;
    }
}
