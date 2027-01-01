package za.co.neroland.nerocolonies.colony.mine;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyPermissions;
import za.co.neroland.nerocolonies.colony.Construction;
import za.co.neroland.nerocolonies.colony.mine.MineLayout.Cell;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.content.MineOre;
import za.co.neroland.nerocolonies.platform.VersionCompat;
import za.co.neroland.nerocolonies.registry.NeroColoniesBlocks;

/**
 * Everything a person can decide about the Deep Mine (since 2.0.0), in one place for the Mine Desk's screen, the
 * commands and the app. Each call checks the permission itself and answers with the language key of what happened.
 * The owner and Chiefs decide; who did is never kept.
 */
public final class MineDesk {

    private static final String KEY = "message.nerocolonies.mine.";

    public static final String OPENED = KEY + "opened";
    public static final String STARTED = KEY + "started";
    public static final String STOPPED = KEY + "stopped";
    public static final String DEPTH = KEY + "depth";
    public static final String ORE = KEY + "ore";
    public static final String FIND_OPENED = KEY + "find_opened";
    public static final String CLOSED = KEY + "closed";

    public static final String NOT_ALLOWED = KEY + "not_allowed";
    public static final String OFF = KEY + "off";
    public static final String NO_HEAD = KEY + "no_head";
    public static final String NO_PLACE = KEY + "no_place";
    public static final String TOO_SHALLOW = KEY + "too_shallow";
    public static final String NO_MINE = KEY + "no_mine";
    public static final String HAVE_MINE = KEY + "have_mine";
    public static final String NO_ORE = KEY + "no_ore";
    public static final String NO_FIND = KEY + "no_find";
    public static final String FIND_FLUID = KEY + "find_fluid";
    public static final String FIND_BLOCKED = KEY + "find_blocked";
    public static final String FIND_NO_LEVEL = KEY + "find_no_level";
    public static final String WAIT = KEY + "wait";
    public static final String SOMEBODY = KEY + "somebody";
    public static final String NEED_LID = KEY + "need_lid";

    /** Blocks that close the top of the shaft. */
    static final int LID = 9;

    private MineDesk() {
    }

    /** Whether the answer is a success, for its colour. */
    public static boolean good(String key) {
        return List.of(OPENED, STARTED, STOPPED, DEPTH, ORE, FIND_OPENED, CLOSED).contains(key);
    }

    private static boolean manages(ServerPlayer player, Colony colony) {
        return ColonyPermissions.can(player, colony, ColonyPermissions.Action.PLAN)
                && !ColonyLife.isSandbox(VersionCompat.level(player).getServer(), colony.colonyId());
    }

    @Nullable
    private static ServerLevel home(ServerPlayer player, Colony colony) {
        return VersionCompat.level(player).getServer().getLevel(colony.dimension());
    }

    private static ColonyMines store(ServerLevel level) {
        return ColonyMines.get(level.getServer());
    }

    /** How deep a mine may go: what the Mine Head, the settings and the world allow. */
    static int maxDepth(ServerLevel level, Colony colony, Mine mine) {
        return clamp(level, colony, mine.shaft(), Integer.MAX_VALUE);
    }

    private static int clamp(ServerLevel level, Colony colony, BlockPos shaft, int depth) {
        int most = Math.max(MineLayout.MIN_DEPTH, NeroColoniesConfig.DEEP_MINE_MAX_DEPTH.get() / MineLayout.STEP
                * MineLayout.STEP);
        return MineLayout.clampDepth(Math.min(depth, most), Math.max(1, MineCycle.head(level, colony)),
                shaft.getY(), level.getMinY());
    }

    /** Opens a mine at the nearest good place by the Mine Head. */
    public static String open(ServerPlayer player, Colony colony) {
        if (!manages(player, colony)) {
            return NOT_ALLOWED;
        }
        ServerLevel level = home(player, colony);
        return level == null ? NO_HEAD : open(level, colony);
    }

    static String open(ServerLevel level, Colony colony) {
        if (!NeroColoniesConfig.DEEP_MINE.get()) {
            return OFF;
        }
        if (store(level).peek(colony.colonyId()) != null) {
            return HAVE_MINE;
        }
        var head = MineSites.head(level, colony);
        if (head == null) {
            return NO_HEAD;
        }
        BlockPos shaft = MineSites.search(level, colony, head.access() != null ? head.access() : head.centre());
        if (shaft == null) {
            return NO_PLACE;
        }
        if (!MineLayout.deepEnough(shaft.getY(), level.getMinY())) {
            return TOO_SHALLOW;
        }
        MineCycle.changed(colony.colonyId());
        store(level).add(new Mine(colony.colonyId(), shaft, clamp(level, colony, shaft, 3 * MineLayout.STEP)));
        return OPENED;
    }

    /** Lets the Miners work in the mine, or sends them back to the quarry. The lift runs either way. */
    public static String dig(ServerPlayer player, Colony colony, boolean on) {
        if (!manages(player, colony)) {
            return NOT_ALLOWED;
        }
        ServerLevel level = home(player, colony);
        Mine mine = level == null ? null : store(level).peek(colony.colonyId());
        if (mine == null) {
            return NO_MINE;
        }
        if (on && !NeroColoniesConfig.DEEP_MINE.get()) {
            return OFF;
        }
        mine.digging = on;
        store(level).setDirty();
        MineCycle.changed(colony.colonyId());
        return on ? STARTED : STOPPED;
    }

    /** Chooses how deep the next level shall lie. Levels that are there stay. */
    public static String depth(ServerPlayer player, Colony colony, int depth) {
        if (!manages(player, colony)) {
            return NOT_ALLOWED;
        }
        ServerLevel level = home(player, colony);
        Mine mine = level == null ? null : store(level).peek(colony.colonyId());
        if (mine == null) {
            return NO_MINE;
        }
        mine.depth = clamp(level, colony, mine.shaft(), depth);
        store(level).setDirty();
        MineCycle.changed(colony.colonyId());
        return DEPTH;
    }

    /** Chooses which ore the Miners follow into the walls; null takes whatever they see beside a tunnel. */
    public static String ore(ServerPlayer player, Colony colony, @Nullable Identifier ore) {
        if (!manages(player, colony)) {
            return NOT_ALLOWED;
        }
        ServerLevel level = home(player, colony);
        Mine mine = level == null ? null : store(level).peek(colony.colonyId());
        if (mine == null) {
            return NO_MINE;
        }
        MineOre known = ore == null ? null : ColonyDefinitions.mineOres().get(ore);
        if (ore != null && (known == null || !known.present())) {
            return NO_ORE;
        }
        mine.ore = ore;
        store(level).setDirty();
        MineCycle.changed(colony.colonyId());
        return ORE;
    }

    /** Has the way into something the Miners closed off opened again, two blocks high. */
    public static String find(ServerPlayer player, Colony colony, int id) {
        if (!manages(player, colony)) {
            return NOT_ALLOWED;
        }
        ServerLevel level = home(player, colony);
        Mine mine = level == null ? null : store(level).peek(colony.colonyId());
        if (mine == null) {
            return NO_MINE;
        }
        return open(level, colony, mine, id);
    }

    static String open(ServerLevel level, Colony colony, Mine mine, int id) {
        Mine.Find find = mine.find(id);
        if (find == null || find.opened()) {
            return NO_FIND;
        }
        MineRules.Opening result = MineRules.openFind(mine, new ServerMineWorld(level, colony, mine, find.cell()),
                MineCycle.mined(level, colony, mine), find);
        store(level).setDirty();
        return switch (result) {
            case OPENED -> FIND_OPENED;
            case FLUID -> FIND_FLUID;
            case BLOCKED -> FIND_BLOCKED;
            case WAIT -> WAIT;
            case NO_LEVEL -> FIND_NO_LEVEL;
        };
    }

    /**
     * Gives the mine up: the headframe goes back to storage, a lid of stone closes the shaft and the lift goes. The
     * tunnels stay as they are. Never while somebody is down there.
     */
    public static String close(ServerPlayer player, Colony colony) {
        if (!manages(player, colony)) {
            return NOT_ALLOWED;
        }
        ServerLevel level = home(player, colony);
        Mine mine = level == null ? null : store(level).peek(colony.colonyId());
        return mine == null ? NO_MINE : close(level, colony, mine);
    }

    static String close(ServerLevel level, Colony colony, Mine mine) {
        if (!level.isLoaded(mine.shaft()) || !level.isLoaded(mine.shaft().offset(4, 0, 4))
                || !level.isLoaded(mine.shaft().offset(-4, 0, -4))) {
            return WAIT;
        }
        if (MineSites.anyoneBelow(level, mine)) {
            return SOMEBODY;
        }
        ServerMineWorld world = new ServerMineWorld(level, colony, mine, new Cell(0, 0, 0));
        List<Cell> lid = new ArrayList<>();
        for (int x = -MineLayout.HALF; x <= MineLayout.HALF; x++) {
            for (int z = -MineLayout.HALF; z <= MineLayout.HALF; z++) {
                Cell cell = new Cell(x, 0, z);
                MineWorld.Kind kind = world.kind(cell);
                if (kind == MineWorld.Kind.UNKNOWN) {
                    return SOMEBODY;
                }
                if (kind == MineWorld.Kind.OPEN || kind == MineWorld.Kind.FLUID) {
                    lid.add(cell);
                }
            }
        }
        if (world.fill(lid.size()) < lid.size()) {
            return NEED_LID;
        }
        lid.forEach(world::close);
        for (MineLayout.Fitting part : MineLayout.surface()) {
            BlockPos pos = mine.pos(part.cell());
            BlockState state = level.getBlockState(pos);
            if (state.is(NeroColoniesBlocks.MINE_SUPPORT.get())) {
                Construction.breakToStorage(level, colony, pos, state);
            }
        }
        store(level).remove(colony.colonyId());
        MineCycle.changed(colony.colonyId());
        return CLOSED;
    }
}
