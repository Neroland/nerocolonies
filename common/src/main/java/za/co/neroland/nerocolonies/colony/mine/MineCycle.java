package za.co.neroland.nerocolonies.colony.mine;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.colony.Morale;
import za.co.neroland.nerocolonies.colony.Population;
import za.co.neroland.nerocolonies.colony.WorkAccounting;
import za.co.neroland.nerocolonies.colony.WorkNotices;
import za.co.neroland.nerocolonies.colony.machines.TaggedMachine;
import za.co.neroland.nerocolonies.colony.machines.TaggedMachines;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.ItemAmount;
import za.co.neroland.nerocolonies.content.ItemTarget;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.ai.DayCycle;

/**
 * Digs Deep Mines (since 2.0.0). A Miner's finished blow and the colony cycle both end in {@link #dig}, the one
 * place that moves the work on, so the same rock is never dug twice. The cycle only works for Miners who did
 * nothing themselves for a while, and what it can't dig because the mine is not loaded is owed and dug later.
 */
public final class MineCycle {

    /** How a mine stands, for screens and the app. */
    public enum Status {
        /** The setting is off. */
        OFF,
        /** No finished Mine Head. */
        NO_HEAD, STOPPED, FRAME, SHAFT, LEVEL, DONE, BLOCKED, NO_MINERS, NO_FILL, NO_SUPPORT, NO_LIGHT, NO_TOOL,
        STORAGE_FULL,
        /** Somebody is in the way, or the mine is not loaded. */
        WAITING;

        public String key() {
            return "gui.nerocolonies.mine.state." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** What the needs list shows for the mine. */
    public record Shortfall(ItemTarget target, int needed, int have) {
    }

    /** Machines that speed the digging up when they stand near the shaft and the colony looks after them. */
    private static final TagKey<Block> DRILLS = TagKey.create(Registries.BLOCK,
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "mine_drills"));
    private static final int DRILL_REACH = 24;
    static final int MAX_BONUS = 4;
    private static final int STEPS_PER_BATCH = 64;
    private static final long RETRY_TICKS = 600L;
    private static final long WAIT_TICKS = 40L;
    /** The most work the mine remembers from while nobody was near. */
    private static final int MAX_OWED = 512;
    private static final Identifier COBBLESTONE = Identifier.withDefaultNamespace("cobblestone");

    /** What is worked out again after a restart. */
    private static final class Session {
        @Nullable
        Mine mine;
        int segments;
        Set<Long> mined = Set.of();
        MineRules.Result trouble = MineRules.Result.WORKED;
        boolean full;
        long quietUntil;
        long cycleFrom = Long.MAX_VALUE;
        int dugInCycle;
        int bonus;
        long bonusAt = Long.MAX_VALUE;
        int head;
        long headAt = Long.MAX_VALUE;
        boolean miners = true;
    }

    private static final Map<UUID, Session> SESSIONS = new ConcurrentHashMap<>();

    private MineCycle() {
    }

    private static Session session(UUID colony) {
        return SESSIONS.computeIfAbsent(colony, id -> new Session());
    }

    /** Forgets everything worked out. Called when the server stops. */
    public static void clear() {
        SESSIONS.clear();
    }

    /** The colony is gone: so is its mine. The shaft stays as it is, the lift sets its riders down and goes. */
    public static void forget(MinecraftServer server, UUID colony) {
        SESSIONS.remove(colony);
        ColonyMines.get(server).remove(colony);
    }

    /** Something was decided at the desk: look again at once. */
    static void changed(UUID colony) {
        Session session = session(colony);
        session.quietUntil = 0L;
        session.trouble = MineRules.Result.WORKED;
        session.full = false;
        session.mine = null;
    }

    // --- looking ----------------------------------------------------------------

    /** Level of the best Mine Head, looked up at most every five seconds (sooner while there is none). */
    static int head(ServerLevel level, Colony colony) {
        Session session = session(colony.colonyId());
        long now = level.getGameTime();
        if (now < session.headAt || now - session.headAt >= (session.head == 0 ? 10L : 100L)) {
            session.head = MineSites.headLevel(level, colony);
            session.headAt = now;
        }
        return session.head;
    }

    /** Extra blocks a blow digs because of drills near the shaft. */
    static int bonus(ServerLevel level, Colony colony, Mine mine) {
        Session session = session(colony.colonyId());
        long now = level.getGameTime();
        if (now < session.bonusAt || now - session.bonusAt >= 200L) {
            int drills = 0;
            for (TaggedMachine machine : TaggedMachines.active(level.getServer(), colony.colonyId())) {
                BlockPos pos = machine.pos();
                if (Math.abs(pos.getX() - mine.shaft().getX()) <= DRILL_REACH
                        && Math.abs(pos.getZ() - mine.shaft().getZ()) <= DRILL_REACH && level.isLoaded(pos)
                        && level.getBlockState(pos).is(DRILLS)) {
                    drills++;
                }
            }
            session.bonus = Math.min(MAX_BONUS, 2 * drills);
            session.bonusAt = now;
        }
        return session.bonus;
    }

    /** Blocks one finished blow digs: a mine works in bigger pieces than a quarry. */
    public static int units(ServerLevel level, Colony colony, Mine mine) {
        return 2 + Math.max(1, head(level, colony)) + bonus(level, colony, mine);
    }

    static int segments(ServerLevel level, Colony colony) {
        return MineLayout.segments(Math.max(1, head(level, colony)));
    }

    /** What the mine does next. */
    public static MineRules.Job job(ServerLevel level, Colony colony, Mine mine) {
        return MineRules.job(mine, segments(level, colony));
    }

    /** The colony's mine when there is work in it now; null sends the Miners to their quarry. */
    @Nullable
    public static Mine workable(ServerLevel level, Colony colony) {
        Mine mine = ColonyMines.get(level.getServer()).peek(colony.colonyId());
        if (mine == null || !mine.digging || !NeroColoniesConfig.DEEP_MINE.get()
                || ColonyLife.isSandbox(level.getServer(), colony.colonyId())
                || !level.dimension().equals(colony.dimension()) || head(level, colony) <= 0) {
            return null;
        }
        Session session = session(colony.colonyId());
        long now = level.getGameTime();
        if (now < session.quietUntil && (session.full || session.trouble != MineRules.Result.WAIT)) {
            return null;
        }
        MineRules.State state = job(level, colony, mine).state();
        return state == MineRules.State.DONE || state == MineRules.State.BLOCKED ? null : mine;
    }

    public static Status status(ServerLevel level, Colony colony, Mine mine) {
        if (!NeroColoniesConfig.DEEP_MINE.get()) {
            return Status.OFF;
        }
        if (head(level, colony) <= 0) {
            return Status.NO_HEAD;
        }
        if (!mine.digging) {
            return Status.STOPPED;
        }
        MineRules.State state = job(level, colony, mine).state();
        if (state == MineRules.State.DONE) {
            return Status.DONE;
        }
        if (state == MineRules.State.BLOCKED) {
            return Status.BLOCKED;
        }
        Session session = session(colony.colonyId());
        if (session.full) {
            return Status.STORAGE_FULL;
        }
        switch (session.trouble) {
            case NO_FILL:
                return Status.NO_FILL;
            case NO_SUPPORT:
                return Status.NO_SUPPORT;
            case NO_LIGHT:
                return Status.NO_LIGHT;
            case NO_TOOL:
                return Status.NO_TOOL;
            case WAIT:
                return Status.WAITING;
            default:
                break;
        }
        if (!session.miners) {
            return Status.NO_MINERS;
        }
        return state == MineRules.State.SURFACE ? Status.FRAME
                : state == MineRules.State.SHAFT ? Status.SHAFT : Status.LEVEL;
    }

    // --- digging ----------------------------------------------------------------

    /** The cells that are open, worked out once per session and kept up to date by the digging. */
    static Set<Long> mined(ServerLevel level, Colony colony, Mine mine) {
        Session session = session(colony.colonyId());
        int segments = segments(level, colony);
        if (session.mine != mine || session.segments != segments) {
            session.mine = mine;
            session.segments = segments;
            session.mined = MineRules.mined(mine, segments);
        }
        return session.mined;
    }

    /**
     * Digs up to {@code units} blocks.
     *
     * @return how much work was done; 0 when the mine has to wait for something
     */
    public static int dig(ServerLevel level, Colony colony, Mine mine, int units) {
        Session session = session(colony.colonyId());
        long now = level.getGameTime();
        if (now < session.quietUntil) {
            return 0;
        }
        long cycle = NeroColoniesConfig.colonyTickInterval();
        if (now < session.cycleFrom || now - session.cycleFrom >= cycle) {
            session.cycleFrom = now;
            session.dugInCycle = 0;
        }
        int most = Math.min(units, NeroColoniesConfig.DEEP_MINE_BLOCKS.get() - session.dugInCycle);
        if (most <= 0) {
            return 0;
        }
        MinecraftServer server = level.getServer();
        session.full = !ColonyStorage.fits(server, colony.colonyId(), new ItemAmount(COBBLESTONE, 64),
                ColonyStorage.usableSlots(level, colony));
        if (session.full) {
            session.quietUntil = now + RETRY_TICKS;
            WorkNotices.markStorageFull(level, colony);
            return 0;
        }
        int segments = segments(level, colony);
        MineLayout.Cell about = MineRules.job(mine, segments).cell();
        if (about == null) {
            return 0;
        }
        Set<Long> mined = mined(level, colony, mine);
        ServerMineWorld world = new ServerMineWorld(level, colony, mine, about);
        int reach = 2 + Math.max(1, head(level, colony));
        int done = 0;
        int depth = mine.depth;
        MineRules.Result result = MineRules.Result.WORKED;
        for (int i = 0; i < STEPS_PER_BATCH && done < most; i++) {
            result = MineRules.step(mine, world, mined, segments, reach);
            if (result == MineRules.Result.WORKED) {
                done++;
            } else if (result != MineRules.Result.PASSED) {
                break;
            }
        }
        session.dugInCycle += done;
        session.trouble = result;
        ColonyMines.get(server).setDirty();
        switch (result) {
            case NO_FILL, NO_SUPPORT, NO_LIGHT, NO_TOOL -> session.quietUntil = now + RETRY_TICKS;
            case WAIT -> session.quietUntil = now + WAIT_TICKS;
            default -> {
            }
        }
        if (MineRules.job(mine, segments).state() == MineRules.State.DONE) {
            WorkNotices.tellMembers(level, colony, net.minecraft.network.chat.Component.translatable(
                    "message.nerocolonies.mine.level_done", colony.name(), depth));
        }
        return done;
    }

    /** One colony cycle: digs for every Miner who got nothing done, and what is owed. */
    public static void tick(ServerLevel level, Colony colony) {
        Mine mine = ColonyMines.get(level.getServer()).peek(colony.colonyId());
        if (mine == null) {
            return;
        }
        List<ColonistEntity> miners = miners(level, colony);
        session(colony.colonyId()).miners = !miners.isEmpty();
        if (workable(level, colony) == null || miners.isEmpty() || Morale.workStopped(colony)) {
            return;
        }
        int units = 0;
        if (!DayCycle.isNight(level, false)) {
            long now = level.getGameTime();
            long window = WorkAccounting.window(NeroColoniesConfig.colonyTickInterval());
            for (ColonistEntity miner : miners) {
                if (!WorkAccounting.recent(miner.workMemory().lastProductive(), now, window)) {
                    units += units(level, colony, mine);
                }
            }
        }
        if (!loaded(level, mine)) {
            int owed = Math.min(MAX_OWED, mine.owed + units);
            if (owed != mine.owed) {
                mine.owed = owed;
                ColonyMines.get(level.getServer()).setDirty();
            }
            return;
        }
        int more = Math.min(mine.owed, NeroColoniesConfig.DEEP_MINE_BLOCKS.get());
        if (units + more > 0) {
            int done = dig(level, colony, mine, units + more);
            mine.owed -= Math.max(0, Math.min(mine.owed, done - units));
        }
    }

    /** Whether the chunks the work is in are there. */
    static boolean loaded(ServerLevel level, Mine mine) {
        MineLayout.Cell cell = MineRules.job(mine, MineLayout.segments(3)).cell();
        BlockPos pos = cell == null ? mine.shaft() : mine.pos(cell);
        return level.isLoaded(mine.shaft()) && level.isLoaded(pos);
    }

    static List<ColonistEntity> miners(ServerLevel level, Colony colony) {
        return Population.colonistsOf(level, colony).stream().filter(MineCycle::isMiner).toList();
    }

    public static boolean isMiner(ColonistEntity neran) {
        return !neran.isBaby() && neran.profession() != null
                && "miner".equals(neran.profession().behaviour().getPath());
    }

    // --- needs ------------------------------------------------------------------

    /** What the mine waits for. */
    public static List<Shortfall> shortfalls(ServerLevel level, Colony colony) {
        Mine mine = ColonyMines.get(level.getServer()).peek(colony.colonyId());
        if (mine == null || !NeroColoniesConfig.DEEP_MINE.get() || !mine.digging) {
            return List.of();
        }
        List<Shortfall> out = new ArrayList<>();
        switch (status(level, colony, mine)) {
            case NO_FILL -> add(level, colony, out, item(COBBLESTONE, 16));
            case NO_SUPPORT -> add(level, colony, out,
                    item(Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "mine_support"), 16));
            case NO_LIGHT -> add(level, colony, out, tag("mine_lights", 4));
            case NO_TOOL -> add(level, colony, out, tag("deep_mine_tools", 1));
            default -> {
            }
        }
        return out;
    }

    private static ItemTarget item(Identifier item, int count) {
        return new ItemTarget(Optional.of(item), Optional.empty(), count);
    }

    private static ItemTarget tag(String name, int count) {
        return new ItemTarget(Optional.empty(),
                Optional.of(Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, name)), count);
    }

    private static void add(ServerLevel level, Colony colony, List<Shortfall> out, ItemTarget target) {
        int have = ColonyStorage.count(level.getServer(), colony.colonyId(), target);
        out.add(new Shortfall(target, target.count(), Math.min(have, target.count() - 1)));
    }
}
