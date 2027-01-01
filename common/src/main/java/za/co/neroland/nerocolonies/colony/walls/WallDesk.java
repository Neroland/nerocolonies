package za.co.neroland.nerocolonies.colony.walls;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyPermissions;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.colony.Paths;
import za.co.neroland.nerocolonies.colony.streets.Streets;
import za.co.neroland.nerocolonies.colony.streets.Turn;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.ItemTarget;
import za.co.neroland.nerocolonies.platform.VersionCompat;

/**
 * Everything a player may change about a colony's walls and its alarm bell (since 2.0.0), and the one place that
 * checks it: the Colony Planner, the bell and the commands all come here. Every method answers with the language key
 * of what happened.
 */
public final class WallDesk {

    private static final String KEY = "message.nerocolonies.walls.";
    private static final String BELL = "message.nerocolonies.bell.";

    public static final String DRAWN = KEY + "drawn";
    public static final String EXTENDED = KEY + "extended";
    public static final String UPGRADED = KEY + "upgraded";
    public static final String GATE_ADDED = KEY + "gate";
    public static final String REMOVED = KEY + "removed";
    public static final String NOT_ALLOWED = KEY + "not_allowed";
    public static final String OFF = KEY + "off";
    public static final String TOO_SHORT = KEY + "too_short";
    public static final String TOO_LONG = KEY + "too_long";
    public static final String NO_ROOM = KEY + "no_room";
    public static final String NOT_LOADED = KEY + "not_loaded";
    public static final String OUTSIDE = KEY + "outside";
    public static final String TOO_MANY = KEY + "too_many";
    public static final String HAS_RING = KEY + "has_ring";
    public static final String NO_WALL = KEY + "no_wall";
    public static final String BEST_ALREADY = KEY + "best_already";
    public static final String NO_GATE_HERE = KEY + "no_gate_here";

    public static final String RUNG = BELL + "rung";
    public static final String ALL_CLEAR = BELL + "all_clear";
    public static final String BELL_JOINED = BELL + "placed";
    public static final String BELL_ORNAMENT = BELL + "ornament";
    public static final String NO_BELL = BELL + "none";
    public static final String NOT_A_MEMBER = BELL + "not_member";
    public static final String CALM = BELL + "calm";
    public static final String TOO_MANY_BELLS = BELL + "too_many";

    private static final Set<String> GOOD = Set.of(DRAWN, EXTENDED, UPGRADED, GATE_ADDED, REMOVED, RUNG, ALL_CLEAR,
            BELL_JOINED);

    /** How close to an open end a new line has to start to carry the old wall on. */
    private static final int JOIN = 3;

    /**
     * A colony's walls in numbers, for the commands and the companion app.
     *
     * @param gaps  stretches the land left open
     * @param lacks what the next waiting block needs, or null when nothing lacks
     * @param cause why the bell rings, or an empty text when all is calm
     */
    public record View(int walls, int length, String grade, int standing, int waiting, int leaving, int gates,
            int towers, int gaps, @Nullable ItemTarget lacks, boolean shut, int bells, String cause) {
    }

    /** A wall as it would be drawn, or the reason it can't be. */
    record Draft(@Nullable Wall wall, @Nullable String refusal, boolean extended) {
        static Draft no(String why) {
            return new Draft(null, why, false);
        }
    }

    private WallDesk() {
    }

    public static boolean good(String key) {
        return GOOD.contains(key);
    }

    private static MinecraftServer server(ServerPlayer player) {
        return VersionCompat.level(player).getServer();
    }

    private static boolean plans(ServerPlayer player, Colony colony) {
        return !ColonyLife.isSandbox(server(player), colony.colonyId())
                && ColonyPermissions.can(player, colony, ColonyPermissions.Action.PLAN);
    }

    // --- drawing ----------------------------------------------------------------------------------

    /** The wall a line from one place to another would give. Changes nothing. */
    static Draft line(ServerLevel level, Colony colony, BlockPos from, BlockPos to) {
        if (!colony.contains(from) || !colony.contains(to)) {
            return Draft.no(OUTSIDE);
        }
        ColonyWalls.Account account = ColonyWalls.get(level.getServer()).peek(colony.colonyId());
        Wall old = account == null ? null : openEnd(account, from);
        if (old == null) {
            List<Long> corners = WallRules.line(from.getX(), from.getZ(), to.getX(), to.getZ());
            int hand = WallRules.hand(corners, colony.beaconPos().getX(), colony.beaconPos().getZ());
            return finish(level, colony, account, null, false, hand, corners);
        }
        List<Long> corners = new ArrayList<>(old.corners());
        int hand = old.hand();
        if (near(corners.get(0), from) && !near(corners.get(corners.size() - 1), from)) {
            Collections.reverse(corners);
            hand = -hand;
        }
        long end = corners.get(corners.size() - 1);
        boolean ring = corners.size() > 2 && near(corners.get(0), to);
        BlockPos goal = ring ? new BlockPos(Paths.unpackX(corners.get(0)), to.getY(), Paths.unpackZ(corners.get(0))) : to;
        List<Long> more = ring ? square(corners, goal) : WallRules.line(Paths.unpackX(end), Paths.unpackZ(end),
                goal.getX(), goal.getZ());
        int before = turn(corners.get(corners.size() - 2), end);
        int after = turn(end, more.get(1));
        if (after == Turn.opposite(before)) {
            return Draft.no(NO_ROOM);
        }
        if (after == before) {
            corners.remove(corners.size() - 1);
        }
        corners.addAll(more.subList(1, more.size()));
        if (ring) {
            corners.remove(corners.size() - 1);
        }
        return finish(level, colony, account, old, ring, hand, corners);
    }

    /** The last stretch of a ring: exact, so that it really closes. */
    private static List<Long> square(List<Long> corners, BlockPos goal) {
        long end = corners.get(corners.size() - 1);
        int x = Paths.unpackX(end);
        int z = Paths.unpackZ(end);
        if (x == goal.getX() || z == goal.getZ()) {
            return List.of(end, Paths.pack(goal.getX(), goal.getZ()));
        }
        int before = turn(corners.get(corners.size() - 2), end);
        long corner = Turn.dx(before) != 0 ? Paths.pack(x, goal.getZ()) : Paths.pack(goal.getX(), z);
        return List.of(end, corner, Paths.pack(goal.getX(), goal.getZ()));
    }

    private static int turn(long from, long to) {
        return Turn.between(Paths.unpackX(from), Paths.unpackZ(from), Paths.unpackX(to), Paths.unpackZ(to));
    }

    private static boolean near(long corner, BlockPos pos) {
        return Math.abs(Paths.unpackX(corner) - pos.getX()) <= JOIN && Math.abs(Paths.unpackZ(corner) - pos.getZ()) <= JOIN;
    }

    /** The open wall one of whose ends is at a place, or null. */
    @Nullable
    static Wall openEnd(ColonyWalls.Account account, BlockPos pos) {
        for (Wall wall : account.walls.values()) {
            if (!wall.ring() && wall.corners().size() > 1
                    && (near(wall.corners().get(0), pos) || near(wall.corners().get(wall.corners().size() - 1), pos))) {
                return wall;
            }
        }
        return null;
    }

    /** The wall round everything the colony has built. Changes nothing. */
    static Draft ring(ServerLevel level, Colony colony) {
        ColonyWalls.Account account = ColonyWalls.get(level.getServer()).peek(colony.colonyId());
        if (account != null && account.walls.values().stream().anyMatch(Wall::ring)) {
            return Draft.no(HAS_RING);
        }
        List<Long> corners = WallRules.ring(colony.beaconPos().getX(), colony.beaconPos().getZ(), colony.claimRadius(),
                Walls.buildings(level.getServer(), colony));
        return corners.isEmpty() ? Draft.no(NO_ROOM) : finish(level, colony, account, null, true, 1, corners);
    }

    private static Draft finish(ServerLevel level, Colony colony, @Nullable ColonyWalls.Account account,
            @Nullable Wall old, boolean ring, int hand, List<Long> corners) {
        if (account != null && old == null && account.walls.size() >= ColonyWalls.MAX_WALLS) {
            return Draft.no(TOO_MANY);
        }
        int id = old != null ? old.id()
                : account == null ? 1 : account.walls.keySet().stream().mapToInt(Integer::intValue).max().orElse(0) + 1;
        Wall wall = new Wall(id, ring, hand, old == null ? account == null ? WallGrade.WOOD : account.grade() : old.grade(),
                List.copyOf(corners), Map.of(), old == null ? List.of() : old.gates());
        List<Wall.Cell> cells = wall.cells();
        if (cells.size() < WallRules.SHORTEST) {
            return Draft.no(TOO_SHORT);
        }
        if (cells.size() > WallRules.LONGEST) {
            return Draft.no(TOO_LONG);
        }
        WallGround land = new WallGround(level, colony, id);
        Map<Long, Integer> ground = new HashMap<>(land.along(wall));
        if (land.away) {
            return Draft.no(NOT_LOADED);
        }
        long usable = cells.stream().filter(cell -> ground.containsKey(cell.column(0, 0))).count();
        if (usable * 2 < cells.size()) {
            return Draft.no(NO_ROOM);
        }
        List<Integer> gates = new ArrayList<>(Walls.gateIndices(wall, cells));
        for (int gate : WallRules.gates(cells, ring, ground, Streets.ways(level.getServer(), colony.colonyId()))) {
            if (WallRules.gateFits(cells, ring, ground, gates, gate)) {
                gates.add(gate);
            }
        }
        return new Draft(wall.withGround(ground).withGates(gates.stream().map(at -> cells.get(at).column(0, 0)).toList()),
                null, old != null);
    }

    private static String enter(ServerPlayer player, Colony colony, Draft draft) {
        if (draft.wall() == null) {
            return draft.refusal();
        }
        ServerLevel level = VersionCompat.level(player);
        ColonyWalls store = ColonyWalls.get(level.getServer());
        ColonyWalls.Account account = store.account(colony.colonyId());
        account.walls.put(draft.wall().id(), draft.wall());
        account.replan();
        Walls.openCutOff(level.getServer(), colony, account);
        Streets.makeWay(level, colony, Walls.columns(account.walls.get(draft.wall().id())));
        store.setDirty();
        return draft.extended() ? EXTENDED : DRAWN;
    }

    @Nullable
    private static String barred(ServerPlayer player, Colony colony) {
        return !plans(player, colony) ? NOT_ALLOWED : NeroColoniesConfig.WALLS_ENABLED.get() ? null : OFF;
    }

    /** Draws a wall from one place to another, or carries on the wall whose open end is at the first. */
    public static String draw(ServerPlayer player, Colony colony, BlockPos from, BlockPos to) {
        String barred = barred(player, colony);
        return barred != null ? barred : enter(player, colony, line(VersionCompat.level(player), colony, from, to));
    }

    /** Draws a wall round everything the colony has built. */
    public static String around(ServerPlayer player, Colony colony) {
        String barred = barred(player, colony);
        return barred != null ? barred : enter(player, colony, ring(VersionCompat.level(player), colony));
    }

    /** Has every wall rebuilt in place in a better material. */
    public static String upgrade(ServerPlayer player, Colony colony, WallGrade grade) {
        String barred = barred(player, colony);
        if (barred != null) {
            return barred;
        }
        ColonyWalls store = ColonyWalls.get(server(player));
        ColonyWalls.Account account = store.peek(colony.colonyId());
        if (account == null || account.walls.isEmpty()) {
            return NO_WALL;
        }
        boolean changed = false;
        for (Wall wall : account.walls()) {
            if (wall.grade().ordinal() < grade.ordinal()) {
                account.walls.put(wall.id(), wall.withGrade(grade));
                changed = true;
            }
        }
        if (!changed) {
            return BEST_ALREADY;
        }
        account.replan();
        store.setDirty();
        return UPGRADED;
    }

    /** The wall at a place, looked for within two blocks, or null. */
    @Nullable
    static Wall wallAt(ColonyWalls.Account account, BlockPos pos) {
        for (int reach = 0; reach <= 2; reach++) {
            for (int dx = -reach; dx <= reach; dx++) {
                for (int dz = -reach; dz <= reach; dz++) {
                    Wall wall = account.wallAt(Paths.pack(pos.getX() + dx, pos.getZ() + dz));
                    if (wall != null) {
                        return wall;
                    }
                }
            }
        }
        return null;
    }

    /** The place on a wall's line where a gate near a spot would go, or -1. */
    static int gateSpot(Wall wall, BlockPos pos) {
        List<Wall.Cell> cells = wall.cells();
        int best = -1;
        int least = Integer.MAX_VALUE;
        for (int i = 0; i < cells.size(); i++) {
            int far = Math.abs(cells.get(i).x() - pos.getX()) + Math.abs(cells.get(i).z() - pos.getZ());
            if (far < least) {
                least = far;
                best = i;
            }
        }
        return WallRules.gateNear(cells, wall.ring(), wall.ground(), Walls.gateIndices(wall, cells), best, 4);
    }

    /** Puts a gate into the wall at a place. */
    public static String gate(ServerPlayer player, Colony colony, BlockPos pos) {
        String barred = barred(player, colony);
        if (barred != null) {
            return barred;
        }
        ColonyWalls store = ColonyWalls.get(server(player));
        ColonyWalls.Account account = store.peek(colony.colonyId());
        Wall wall = account == null ? null : wallAt(account, pos);
        if (wall == null) {
            return NO_WALL;
        }
        int at = gateSpot(wall, pos);
        if (at < 0 || !Walls.addGate(account, wall, at)) {
            return NO_GATE_HERE;
        }
        store.setDirty();
        return GATE_ADDED;
    }

    /** Gives up the wall at a place, or every wall when there is none. Its blocks go back into storage one by one. */
    public static String remove(ServerPlayer player, Colony colony, @Nullable BlockPos pos) {
        if (!plans(player, colony)) {
            return NOT_ALLOWED;
        }
        ColonyWalls store = ColonyWalls.get(server(player));
        ColonyWalls.Account account = store.peek(colony.colonyId());
        if (account == null || account.walls.isEmpty()) {
            return NO_WALL;
        }
        if (pos == null) {
            account.walls.clear();
        } else {
            Wall wall = wallAt(account, pos);
            if (wall == null) {
                return NO_WALL;
            }
            account.walls.remove(wall.id());
        }
        account.replan();
        store.setDirty();
        return REMOVED;
    }

    // --- the bell ------------------------------------------------------------------------------------

    /** An Alarm Bell was put down. It belongs to the colony whose land it stands on. */
    public static String bellPlaced(ServerLevel level, BlockPos pos) {
        Colony colony = ColonyState.get(level.getServer()).colonyAt(level.dimension(), pos);
        if (colony == null || ColonyLife.isSandbox(level.getServer(), colony.colonyId())) {
            return BELL_ORNAMENT;
        }
        return join(level, colony, pos) ? BELL_JOINED : TOO_MANY_BELLS;
    }

    private static boolean join(ServerLevel level, Colony colony, BlockPos pos) {
        ColonyWalls store = ColonyWalls.get(level.getServer());
        ColonyWalls.Account account = store.account(colony.colonyId());
        if (account.bells.contains(pos.asLong())) {
            return true;
        }
        if (account.bells.size() >= ColonyWalls.MAX_BELLS) {
            return false;
        }
        account.bells.add(pos.asLong());
        store.setDirty();
        return true;
    }

    /** Somebody used an Alarm Bell: it rings, or gives the all clear when it rings already. */
    public static String bellUsed(ServerLevel level, ServerPlayer player, BlockPos pos) {
        Colony colony = ColonyState.get(level.getServer()).colonyAt(level.dimension(), pos);
        if (colony == null || ColonyLife.isSandbox(level.getServer(), colony.colonyId())
                || !NeroColoniesConfig.WALLS_ENABLED.get()) {
            level.playSound(null, pos, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 2.0F, 1.0F);
            return BELL_ORNAMENT;
        }
        if (!ColonyPermissions.can(player, colony, ColonyPermissions.Action.INTERACT)) {
            return NOT_A_MEMBER;
        }
        if (!join(level, colony, pos)) {
            return TOO_MANY_BELLS;
        }
        return Alarm.ringing(colony.colonyId()) ? clear(player, colony) : ring(player, colony);
    }

    /** Rings the colony's bells. */
    public static String ring(ServerPlayer player, Colony colony) {
        ServerLevel level = server(player).getLevel(colony.dimension());
        String barred = bell(player, colony);
        if (barred != null || level == null) {
            return barred == null ? NO_BELL : barred;
        }
        if (!Alarm.ringing(colony.colonyId())) {
            Alarm.start(level, colony, Alarm.Cause.HAND, null);
        }
        return RUNG;
    }

    /** Gives the all clear. */
    public static String clear(ServerPlayer player, Colony colony) {
        ServerLevel level = server(player).getLevel(colony.dimension());
        String barred = bell(player, colony);
        if (barred != null || level == null) {
            return barred == null ? NO_BELL : barred;
        }
        if (!Alarm.ringing(colony.colonyId())) {
            return CALM;
        }
        Alarm.end(level, colony);
        return ALL_CLEAR;
    }

    @Nullable
    private static String bell(ServerPlayer player, Colony colony) {
        if (!ColonyPermissions.can(player, colony, ColonyPermissions.Action.INTERACT)) {
            return NOT_A_MEMBER;
        }
        if (!NeroColoniesConfig.WALLS_ENABLED.get()) {
            return OFF;
        }
        ColonyWalls.Account account = ColonyWalls.get(server(player)).peek(colony.colonyId());
        return account == null || account.bells.isEmpty() ? NO_BELL : null;
    }

    // --- what is shown ------------------------------------------------------------------------------------

    public static View view(MinecraftServer server, Colony colony) {
        ColonyWalls.Account account = ColonyWalls.get(server).peek(colony.colonyId());
        ServerLevel level = server.getLevel(colony.dimension());
        Alarm.Cause cause = Alarm.cause(colony.colonyId());
        if (account == null) {
            return new View(0, 0, "", 0, 0, 0, 0, 0, 0, null, false, 0, "");
        }
        int length = 0;
        for (Wall wall : account.walls()) {
            length += wall.cells().size();
        }
        return new View(account.walls.size(), length, account.walls.isEmpty() ? "" : account.grade().id(),
                account.standingBlocks(), account.waiting(), account.leaving(), account.gates(), account.towers(),
                account.gaps(), WallWork.lacking(server, colony.colonyId(), account),
                level != null && account.gates() > 0 && Gates.shut(level, colony, false), account.bells.size(),
                cause == null ? "" : cause.id());
    }
}
