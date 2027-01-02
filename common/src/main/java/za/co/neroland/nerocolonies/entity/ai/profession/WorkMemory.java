package za.co.neroland.nerocolonies.entity.ai.profession;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.trade.TradeCycle;
import za.co.neroland.nerocolonies.colony.WorkAccounting;
import za.co.neroland.nerocolonies.colony.WorkSiteWork;

/**
 * What one Neran remembers about its work for this session: where its field or quarry is, which tree
 * it is felling, what it is carrying and for whom, which animal it is herding into its pen, where it
 * fishes, when it last milked, how far along the paths it has lit, and when it last did productive work.
 *
 * <p><b>Never saved.</b> It holds positions the colony already owns and timings, nothing about any
 * player. After a restart a Neran simply finds its field, quarry or tree again (the searches are
 * deterministic); goods it was carrying are still in its saved nine-slot inventory and are walked to
 * storage (or, failing that, stored directly) on its next working call. A herd in progress is simply
 * forgotten: the animal stays where it is, and the pen's gate is shut by the next Beastkeeper call.
 */
public final class WorkMemory {

    /** What a carrier is doing with what it holds. */
    public enum Carry {
        /** Nothing in hand for a job (anything held goes back to storage). */
        NONE,
        /** Food for the beacon's supply slots. */
        FOOD,
        /** A trade tool for {@link #recipient}. */
        TOOL,
        /** What a Miner, Farmer or Forester gathered, on its way to a Storage Crate or Colony Depot. */
        GOODS,
        /** A trade lane's goods, on their way to the Trade Dock (since 1.10.0). */
        DOCK,
        /** Parts or products of a colony order (since 2.0.0). */
        ORDER
    }

    /** How long a walk target keeps the extended leash after it was last set. */
    private static long targetTtl() {
        // At least as long as the pause between two strokes of a Neran without a tool.
        return Math.max(60L, 20L * za.co.neroland.nerocolonies.config.NeroColoniesConfig.UNTOOLED_WORK_PACE.get() + 5L);
    }

    private long lastProductive = WorkAccounting.NEVER;
    private long lastAtWork = WorkAccounting.NEVER;

    @Nullable
    private BlockPos target;
    private long targetSetAt;

    /** Farmer: the centre of its field, and where the site search has got to. */
    @Nullable
    BlockPos field;
    int fieldSearchCursor;
    long fieldRetryAt;
    int fieldCellCursor;

    /** Miner: the corner of its quarry, the dig cursor, and the search cursor. */
    @Nullable
    BlockPos quarry;
    int quarryCursor;
    int quarrySearchCursor;
    long quarryRetryAt;
    final List<BlockPos> finishedQuarries = new ArrayList<>();

    /**
     * Miner and Farmer with work sites on: where this Neran's search for its building's site has got to,
     * and how many calls it has waited on a fence cell somebody stands in. The site itself is the
     * building's and is saved ({@code colony/ColonyWorkSites}); only these cursors are session state.
     */
    final WorkSiteWork.Search siteSearch = new WorkSiteWork.Search();
    int dressStall;

    /** Forester: the logs of the tree being felled, its trunk base cells, and the search cursor. */
    final List<BlockPos> tree = new ArrayList<>();
    final List<BlockPos> stumps = new ArrayList<>();
    @Nullable
    String treeSapling;
    int treeSearchCursor;
    long treeRetryAt;

    /** Carriers (Hauler, Toolsmith, Cook): what they carry and to whom. */
    Carry carry = Carry.NONE;
    @Nullable
    UUID recipient;
    long carryStartedAt;

    /** What the Neran carries right now. */
    public Carry carry() {
        return this.carry;
    }

    /** Porter: the trade job it is on, whether it holds the goods yet, and calls spent without moving. */
    @Nullable
    TradeCycle.Job dockJob;
    int dockStall;
    @Nullable
    BlockPos dockLast;

    /** Orders: the batch in hand, whether it is made, where it is worked on, and until when to leave orders be. */
    @Nullable
    za.co.neroland.nerocolonies.colony.orders.OrderCycle.Job orderJob;
    boolean orderDone;
    int orderStrokes;
    int orderStall;
    long orderRest;
    @Nullable
    BlockPos orderLast;
    @Nullable
    BlockPos orderPlace;

    /** Goods on foot: whether a walk to storage is under way, and calls it has gone without moving. */
    boolean goodsTrip;
    int goodsStall;
    @Nullable
    BlockPos goodsLast;

    /** Beastkeeper: the animal being herded into the pen, since when, and the pen's gate. */
    @Nullable
    UUID herded;
    long herdStartedAt;
    @Nullable
    BlockPos penGate;

    /** Fisher: its shore spot, the water it fishes, the search cursor, and the cast in progress. */
    @Nullable
    BlockPos fishSpot;
    @Nullable
    BlockPos fishWater;
    int fishCursor;
    long fishRetryAt;
    long castAt = WorkAccounting.NEVER;
    int castWait;

    /** Rancher: when it last milked a cow. */
    long lastMilk = WorkAccounting.NEVER;

    /** Lamplighter: where the walk along the laid path cells has got to. */
    int lampCursor;

    /** Trades of a building's job (since 2.0.0): where it works now, strokes there, and calls without arriving. */
    @Nullable
    BlockPos dutySpot;
    int dutyStrokes;
    int dutyStall;

    /** Builder and Mason: the queued repair cell being walked to, and calls spent without reaching it. */
    @Nullable
    BlockPos repairCell;
    int repairStall;

    /**
     * Engineer (since 1.0.0): the machine being walked to with its inputs, calls spent there without moving,
     * and which machine to look at next.
     */
    @Nullable
    BlockPos tendMachine;
    int tendStall;
    @Nullable
    BlockPos tendLast;
    int tendCursor;

    /** Calls spent walking to the current cell without reaching it (forester, miner). */
    int stall;

    /** The block whose cracks are showing, and how many strokes it has taken. Session only. */
    @Nullable
    BlockPos breakPos;
    int breakStage;

    /** Deep Mine: strokes on a cell that has no block to crack. Session only. */
    int mineStrokes;

    /** Whether this Neran stands at its workplace right now with the parts of an order in hand. */
    public boolean makingOrder() {
        return this.carry == Carry.ORDER && this.orderStrokes > 0 && !this.orderDone;
    }

    /** Whether this Neran is bringing something from one place to another, so its walk may pass its leash. */
    public boolean carriesLoad() {
        return this.carry != Carry.NONE && this.carry != Carry.GOODS;
    }

    /** Last worker-debug line logged for this Neran, so a steady state is not printed every tick. */
    @Nullable
    public String debugLogged;

    /** What this Neran is doing, the last thing it finished, and how much it has gathered this session. */
    WorkLedger.Task task = WorkLedger.Task.NONE;
    WorkLedger.Result result = WorkLedger.Result.NONE;
    int gathered;

    /** Forester: natural leaves of the tree just felled, queued once per tree. */
    final List<BlockPos> leaves = new ArrayList<>();
    boolean leavesReady;

    /** Researcher: the station it studies at, and when to look again. */
    @Nullable
    BlockPos station;
    long stationRetryAt;

    /** Quartermaster: which store it walks to next. */
    int roundCursor;

    /** Builder: the cached build order of the blueprint being built. */
    @Nullable
    Identifier orderOf;

    /** Builder: the street block it is on its way to, and since when (since 2.0.0). */
    @Nullable
    BlockPos street;
    long streetSince;

    /** Builder: the wall block it is on its way to, and since when (since 2.0.0). */
    @Nullable
    BlockPos wall;
    long wallSince;
    @Nullable
    List<BlockPos> order;

    /** The trade these memories belong to; a change of trade forgets them. */
    @Nullable
    Identifier trade;

    /** Forgets everything work-specific when the Neran's trade changes. */
    public void resetFor(@Nullable Identifier newTrade) {
        if (newTrade == null ? this.trade == null : newTrade.equals(this.trade)) {
            return;
        }
        this.trade = newTrade;
        this.field = null;
        this.fieldSearchCursor = 0;
        this.fieldRetryAt = 0L;
        this.fieldCellCursor = 0;
        this.quarry = null;
        this.quarryCursor = 0;
        this.quarrySearchCursor = 0;
        this.quarryRetryAt = 0L;
        this.finishedQuarries.clear();
        this.siteSearch.reset();
        this.dressStall = 0;
        this.tree.clear();
        this.stumps.clear();
        this.treeSapling = null;
        this.treeSearchCursor = 0;
        this.treeRetryAt = 0L;
        this.carry = Carry.NONE;
        this.recipient = null;
        this.dockJob = null;
        this.dockStall = 0;
        this.dutySpot = null;
        this.dutyStrokes = 0;
        this.dutyStall = 0;
        this.dockLast = null;
        this.orderJob = null;
        this.orderDone = false;
        this.orderStrokes = 0;
        this.orderStall = 0;
        this.orderRest = 0L;
        this.orderLast = null;
        this.orderPlace = null;
        this.goodsTrip = false;
        this.goodsStall = 0;
        this.goodsLast = null;
        this.herded = null;
        this.herdStartedAt = 0L;
        this.penGate = null;
        this.station = null;
        this.stationRetryAt = 0L;
        this.fishSpot = null;
        this.fishWater = null;
        this.fishCursor = 0;
        this.fishRetryAt = 0L;
        this.castAt = WorkAccounting.NEVER;
        this.castWait = 0;
        this.lastMilk = WorkAccounting.NEVER;
        this.lampCursor = 0;
        this.repairCell = null;
        this.repairStall = 0;
        this.tendMachine = null;
        this.tendStall = 0;
        this.tendLast = null;
        this.tendCursor = 0;
        this.roundCursor = 0;
        this.stall = 0;
        this.orderOf = null;
        this.order = null;
        this.target = null;
        this.lastProductive = WorkAccounting.NEVER;
        this.task = WorkLedger.Task.NONE;
        this.result = WorkLedger.Result.NONE;
        this.gathered = 0;
        this.leaves.clear();
        this.leavesReady = false;
        this.breakPos = null;
        this.breakStage = 0;
    }

    /** Records productive work (goods into storage) at {@code gameTime}. */
    public void markProductive(long gameTime) {
        this.lastProductive = gameTime;
    }

    /** When this Neran last did productive work, or {@link WorkAccounting#NEVER}. */
    public long lastProductive() {
        return this.lastProductive;
    }

    /** Records that the Neran's trade behaviour ran at {@code gameTime}. */
    public void markAtWork(long gameTime) {
        this.lastAtWork = gameTime;
    }

    /** When this Neran's trade behaviour last ran, or {@link WorkAccounting#NEVER}. */
    public long lastAtWork() {
        return this.lastAtWork;
    }

    /** Sets the cell the Neran is walking to for its work. */
    public void setTarget(@Nullable BlockPos pos, long gameTime) {
        this.target = pos == null ? null : pos.immutable();
        this.targetSetAt = gameTime;
    }

    /** The work target set within the last few seconds, or null. */
    @Nullable
    public BlockPos activeTarget(long gameTime) {
        if (this.target == null || gameTime < this.targetSetAt || gameTime - this.targetSetAt > targetTtl()) {
            return null;
        }
        return this.target;
    }
}
