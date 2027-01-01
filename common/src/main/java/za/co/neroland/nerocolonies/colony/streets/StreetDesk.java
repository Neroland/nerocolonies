package za.co.neroland.nerocolonies.colony.streets;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyPaths;
import za.co.neroland.nerocolonies.colony.ColonyPermissions;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.colony.Paths;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.ItemTarget;
import za.co.neroland.nerocolonies.platform.VersionCompat;

/**
 * Everything a player may change about a colony's streets and trams (since 2.0.0), and the one place that checks
 * it: the Colony Planner, a tram stop placed by hand and the commands all come here. Every method answers with the
 * language key of what happened.
 */
public final class StreetDesk {

    private static final String KEY = "message.nerocolonies.streets.";
    private static final String TRAM = "message.nerocolonies.tram.";

    public static final String DRAWN = KEY + "drawn";
    public static final String REMOVED = KEY + "removed";
    public static final String NOT_ALLOWED = KEY + "not_allowed";
    public static final String OFF = KEY + "off";
    public static final String NO_WAY = KEY + "no_way";
    public static final String NO_STREET = KEY + "no_street";
    public static final String TOO_MUCH = KEY + "too_much";

    public static final String STOP_ADDED = TRAM + "added";
    public static final String STOP_FIRST = TRAM + "first";
    public static final String STOP_ORNAMENT = TRAM + "ornament";
    public static final String TRAMS_OFF = TRAM + "off";
    public static final String NO_SPOT = TRAM + "no_spot";
    public static final String TOO_MANY = TRAM + "too_many";
    public static final String CLEARED = TRAM + "cleared";
    public static final String LEFT_TO_COLONY = TRAM + "auto";

    private static final Set<String> GOOD = Set.of(DRAWN, REMOVED, STOP_ADDED, STOP_FIRST, CLEARED, LEFT_TO_COLONY);

    /**
     * A colony's streets in numbers, for the commands and the companion app.
     *
     * @param lacks what the next waiting block needs, or null when nothing lacks
     */
    public record View(int street, int wide, int lamps, int signs, int steps, int bridges, int waiting,
            @Nullable ItemTarget lacks, int stops, int track, boolean running, String tram) {
    }

    private StreetDesk() {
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

    // --- streets ------------------------------------------------------------------------

    /** The way a street between two places would take, or an empty list. Changes nothing. */
    static List<Crossings.Cell> way(ServerLevel level, Colony colony, BlockPos from, BlockPos to) {
        if (!colony.contains(from) || !colony.contains(to)) {
            return List.of();
        }
        return Streets.search(colony, new StreetGround(level, colony, null, from.getX(), from.getZ()), from, to, 0);
    }

    /** Draws a street from one place to another: the owner and Chiefs. */
    public static String draw(ServerPlayer player, Colony colony, BlockPos from, BlockPos to) {
        if (!plans(player, colony)) {
            return NOT_ALLOWED;
        }
        if (!NeroColoniesConfig.STREETS_ENABLED.get()) {
            return OFF;
        }
        ServerLevel level = VersionCompat.level(player);
        List<Crossings.Cell> way = way(level, colony, from, to);
        if (way.size() < 2) {
            return NO_WAY;
        }
        ColonyPaths paths = ColonyPaths.get(level.getServer());
        StreetGround ground = new StreetGround(level, colony, null, from.getX(), from.getZ());
        if (!Streets.layWay(level, colony, paths.network(colony.colonyId()), ground, way)) {
            return TOO_MUCH;
        }
        ColonyStreets store = ColonyStreets.get(level.getServer());
        ColonyStreets.Account account = store.account(colony.colonyId());
        for (Crossings.Cell cell : way) {
            if (!cell.bridge()) {
                Streets.want(account, BlockPos.asLong(cell.x(), cell.walk() - 1, cell.z()), StreetRules.STREET, true);
            }
        }
        account.touch();
        store.setDirty();
        return DRAWN;
    }

    /** The middles of a street from one place to another along it, or an empty list. */
    static List<Long> stretch(ColonyStreets.Account account, BlockPos from, BlockPos to) {
        Long start = near(account, from);
        Long end = near(account, to);
        if (start == null || end == null) {
            return List.of();
        }
        Map<Long, Long> before = new HashMap<>();
        Deque<Long> next = new ArrayDeque<>();
        before.put(start, start);
        next.add(start);
        while (!next.isEmpty() && !before.containsKey(end)) {
            long at = next.poll();
            for (int turn = 0; turn < 4; turn++) {
                long beside = Paths.pack(Paths.unpackX(at) + Turn.dx(turn), Paths.unpackZ(at) + Turn.dz(turn));
                if (account.middles.containsKey(beside) && before.putIfAbsent(beside, at) == null) {
                    next.add(beside);
                }
            }
        }
        if (!before.containsKey(end)) {
            return List.of();
        }
        List<Long> out = new ArrayList<>();
        for (long at = end;; at = before.get(at)) {
            out.add(at);
            if (at == start) {
                return out;
            }
        }
    }

    @Nullable
    private static Long near(ColonyStreets.Account account, BlockPos pos) {
        Long best = null;
        int least = 4;
        for (Long column : account.middles.keySet()) {
            int far = Math.max(Math.abs(Paths.unpackX(column) - pos.getX()), Math.abs(Paths.unpackZ(column) - pos.getZ()));
            if (far < least) {
                least = far;
                best = column;
            }
        }
        return best;
    }

    /** Gives up the street between two places: lamps and signs go back to storage, the paving stays as a path. */
    public static String remove(ServerPlayer player, Colony colony, BlockPos from, BlockPos to) {
        if (!plans(player, colony)) {
            return NOT_ALLOWED;
        }
        ServerLevel level = VersionCompat.level(player);
        ColonyStreets store = ColonyStreets.get(level.getServer());
        ColonyStreets.Account account = store.peek(colony.colonyId());
        List<Long> stretch = account == null ? List.of() : stretch(account, from, to);
        if (stretch.isEmpty()) {
            return NO_STREET;
        }
        for (Long column : stretch) {
            account.middles.remove(column);
            account.lanes.add(column); // busy or not, it does not become a street again by itself
        }
        account.touch();
        Set<Long> lost = new HashSet<>();
        for (Long column : stretch) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    lost.add(Paths.pack(Paths.unpackX(column) + dx, Paths.unpackZ(column) + dz));
                }
            }
        }
        for (Long column : account.middles.keySet()) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    lost.remove(Paths.pack(Paths.unpackX(column) + dx, Paths.unpackZ(column) + dz));
                }
            }
        }
        List<Piece> pieces = new ArrayList<>(account.built.values());
        pieces.addAll(account.queue);
        for (Piece piece : pieces) {
            if (!lost.contains(piece.column())) {
                continue;
            }
            switch (piece.part()) {
                case LAMP, SIGN -> StreetWork.takeUp(level, colony, account, piece);
                case KERB -> {
                    account.built.remove(piece.pos());
                    account.queue.remove(piece);
                }
                default -> {
                    // stairs, bridges and track stay
                }
            }
        }
        account.touch();
        store.setDirty();
        return REMOVED;
    }

    // --- tram stops ---------------------------------------------------------------------------

    /** The place a stop would get for a click on or beside a street, or null. Changes nothing. */
    @Nullable
    static TramLines.Spot spot(ServerLevel level, Colony colony, BlockPos clicked) {
        ColonyStreets.Account account = ColonyStreets.get(level.getServer()).account(colony.colonyId());
        StreetGround ground = new StreetGround(level, colony, null, Integer.MIN_VALUE / 2, 0);
        TramLines.Spot best = null;
        int least = Integer.MAX_VALUE;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                BlockPos cell = clicked.offset(dx, 0, dz);
                int far = Math.abs(dx) + Math.abs(dz) + (account.middleColumns().contains(Paths.pack(cell.getX(),
                        cell.getZ())) ? 0 : 3);
                if (far < least) {
                    TramLines.Spot found = TramLines.spotAt(ground, account, cell);
                    if (found != null) {
                        best = found;
                        least = far;
                    }
                }
            }
        }
        return best;
    }

    /** Plans a stop beside the street at a place; Nerans put it up from storage. */
    public static String addStop(ServerPlayer player, Colony colony, BlockPos clicked) {
        if (!plans(player, colony)) {
            return NOT_ALLOWED;
        }
        if (!NeroColoniesConfig.TRAMS_ENABLED.get()) {
            return TRAMS_OFF;
        }
        ServerLevel level = VersionCompat.level(player);
        TramLines.Spot spot = colony.contains(clicked) ? spot(level, colony, clicked) : null;
        return spot == null ? NO_SPOT : enter(level, colony, new Piece(StreetPart.STOP, spot.pos().asLong(), spot.turn()),
                false);
    }

    /** A stop was placed by hand. It joins the line when the player may plan for the colony it stands in. */
    public static String stopPlaced(ServerPlayer player, BlockPos pos, int turn) {
        ServerLevel level = VersionCompat.level(player);
        Colony colony = ColonyState.get(level.getServer()).colonyAt(level.dimension(), pos);
        if (colony == null || !plans(player, colony)) {
            return STOP_ORNAMENT;
        }
        return NeroColoniesConfig.TRAMS_ENABLED.get()
                ? enter(level, colony, new Piece(StreetPart.STOP, pos.asLong(), turn), true) : TRAMS_OFF;
    }

    private static String enter(ServerLevel level, Colony colony, Piece stop, boolean stands) {
        ColonyStreets store = ColonyStreets.get(level.getServer());
        ColonyStreets.Account account = store.account(colony.colonyId());
        if (account.stops.size() >= ColonyStreets.MAX_STOPS) {
            return TOO_MANY;
        }
        List<int[]> columns = new ArrayList<>();
        for (Long other : account.stops) {
            columns.add(new int[] {BlockPos.getX(other), BlockPos.getZ(other)});
        }
        account.stops.remove(Long.valueOf(stop.pos()));
        account.stops.add(Math.min(account.stops.size(),
                TramRules.insertAt(columns, BlockPos.getX(stop.pos()), BlockPos.getZ(stop.pos()))), stop.pos());
        account.ownLine = true;
        if (stands) {
            account.stands(stop);
        } else {
            account.addAll(List.of(stop));
        }
        TramLines.again(colony.colonyId());
        store.setDirty();
        return account.stops.size() < 2 ? STOP_FIRST : STOP_ADDED;
    }

    /**
     * Takes the whole tram line up: stops and track go, paving stays.
     *
     * @param auto whether the colony may pick stops of its own from now on
     */
    public static String clearTram(ServerPlayer player, Colony colony, boolean auto) {
        if (!plans(player, colony)) {
            return NOT_ALLOWED;
        }
        ServerLevel level = VersionCompat.level(player);
        ColonyStreets store = ColonyStreets.get(level.getServer());
        ColonyStreets.Account account = store.account(colony.colonyId());
        for (Long stop : account.stops()) {
            Piece piece = account.at(stop);
            if (piece != null) {
                StreetWork.takeUp(level, colony, account, piece);
            }
        }
        account.stops.clear();
        account.ownLine = !auto;
        TramLines.relay(level, colony, account, List.of());
        store.setDirty();
        return auto ? LEFT_TO_COLONY : CLEARED;
    }

    /** Somebody used a stop: calls the tram, and says when it comes or why it does not. Anybody may ride. */
    public static Component call(ServerLevel level, Colony colony, BlockPos pos) {
        ColonyStreets.Account account = ColonyStreets.get(level.getServer()).peek(colony.colonyId());
        if (account == null || !account.stops.contains(pos.asLong())) {
            return Component.translatable(STOP_ORNAMENT);
        }
        int far = Trams.call(level, colony.colonyId(), pos);
        MutableComponent answer;
        if (far == 0) {
            answer = Component.translatable(TRAM + "here");
        } else if (far > 0) {
            answer = Component.translatable(TRAM + "coming", Math.max(1, (int) Math.ceil(far / TramRules.SPEED / 20.0D)));
        } else {
            answer = Component.translatable(state(account), account.waiting());
        }
        for (TramLines.Found found : TramLines.links(colony.colonyId())) {
            if (TramLines.far(found.pos(), pos) <= TramLines.SERVES) {
                answer.append(" ").append(Component.translatable(found.link().key()));
            }
        }
        return answer;
    }

    private static String state(ColonyStreets.Account account) {
        if (!NeroColoniesConfig.TRAMS_ENABLED.get()) {
            return TRAMS_OFF;
        }
        if (account.stops.isEmpty()) {
            return TRAM + "none";
        }
        if (account.stops.size() < 2) {
            return STOP_FIRST;
        }
        if (Trams.running(account.colony())) {
            return TRAM + "running";
        }
        return TramLines.noWay(account.colony()) ? TRAM + "no_way" : TRAM + "building";
    }

    /** A colony's streets in numbers; null while it has none. */
    @Nullable
    public static View view(MinecraftServer server, Colony colony) {
        ColonyStreets.Account account = ColonyStreets.get(server).peek(colony.colonyId());
        if (account == null) {
            return null;
        }
        int bridges = 0;
        for (Piece piece : account.built.values()) {
            if (piece.part() == StreetPart.DECK && !piece.stone()) {
                bridges++;
            }
        }
        int street = account.streets(StreetRules.STREET);
        return new View(street, account.streets(StreetRules.WIDE) - street,
                account.count(StreetPart.LAMP), account.count(StreetPart.SIGN), account.count(StreetPart.STEP), bridges,
                account.waiting(), StreetWork.lacking(server, colony.colonyId(), account), account.stops.size(),
                account.count(StreetPart.TRACK), Trams.running(colony.colonyId()), state(account));
    }
}
