package za.co.neroland.nerocolonies.colony.trade;

import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyPermissions;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;

/**
 * Everything a person can do about trade (since 1.10.0), in one place for the dock's screen and the commands.
 * Each call checks the permission itself and answers with the language key of what happened.
 */
public final class TradeDesk {

    private static final String KEY = "message.nerocolonies.trade.";

    public static final String DONE = KEY + "done";
    public static final String NOT_ALLOWED = KEY + "not_allowed";
    public static final String NO_COLONY = KEY + "no_colony";
    public static final String SAME = KEY + "same";
    public static final String LINKED = KEY + "linked";
    public static final String ASKED = KEY + "asked";
    public static final String UNLINKED = KEY + "unlinked";
    public static final String TOO_MANY_LINKS = KEY + "too_many_links";
    public static final String NOT_LINKED = KEY + "not_linked";
    public static final String NO_DOCK = KEY + "no_dock";
    public static final String NO_LANE = KEY + "no_lane";
    public static final String LANE_OPEN = KEY + "lane_open";
    public static final String LANE_CLOSED = KEY + "lane_closed";
    public static final String TOO_MANY_LANES = KEY + "too_many_lanes";
    public static final String LANE_EXISTS = KEY + "lane_exists";
    public static final String TOO_MANY_ORDERS = KEY + "too_many_orders";
    public static final String NO_ITEM = KEY + "no_item";
    public static final String OFF = KEY + "off";
    public static final String EXPEDITIONS_OFF = KEY + "expeditions_off";
    public static final String ONE_AT_A_TIME = KEY + "one_at_a_time";
    public static final String TOO_FEW = KEY + "too_few";
    public static final String NO_FOOD = KEY + "no_food";
    public static final String NO_TOOL = KEY + "no_tool";
    public static final String SENT = KEY + "sent";

    private TradeDesk() {
    }

    /** Whether the answer is a success, for its colour. */
    public static boolean good(String key) {
        return key.equals(DONE) || key.equals(LINKED) || key.equals(ASKED) || key.equals(UNLINKED)
                || key.equals(LANE_OPEN) || key.equals(LANE_CLOSED) || key.equals(SENT);
    }

    private static boolean manages(ServerPlayer player, @Nullable Colony colony) {
        return ColonyPermissions.can(player, colony, ColonyPermissions.Action.PLAN);
    }

    private static MinecraftServer server(ServerPlayer player) {
        return ((ServerLevel) player.level()).getServer();
    }

    /** A player used the dock at {@code pos}. */
    public static void opened(ServerLevel level, Colony colony, BlockPos pos) {
        if (!ColonyLife.isSandbox(level.getServer(), colony.colonyId())) {
            ColonyTrade store = ColonyTrade.get(level.getServer());
            TradeDocks.opened(level, colony, store, store.account(colony.colonyId()), pos);
        }
    }

    // --- sister colonies --------------------------------------------------------

    /**
     * Links two colonies. Done at once when the player manages both, or when the other side asked already;
     * otherwise the other side has to agree.
     */
    public static String link(ServerPlayer player, Colony from, @Nullable Colony to) {
        if (!manages(player, from)) {
            return NOT_ALLOWED;
        }
        MinecraftServer server = server(player);
        if (to == null || ColonyLife.isSandbox(server, to.colonyId())) {
            return NO_COLONY;
        }
        if (to.colonyId().equals(from.colonyId())) {
            return SAME;
        }
        ColonyTrade store = ColonyTrade.get(server);
        ColonyTrade.Account mine = store.account(from.colonyId());
        ColonyTrade.Account theirs = store.account(to.colonyId());
        if (mine.sisters.contains(to.colonyId())) {
            return LINKED;
        }
        if (mine.sisters.size() >= ColonyTrade.MAX_LINKS || theirs.sisters.size() >= ColonyTrade.MAX_LINKS) {
            return TOO_MANY_LINKS;
        }
        if (theirs.asked.remove(from.colonyId()) || manages(player, to)) {
            mine.asked.remove(to.colonyId());
            mine.sisters.add(to.colonyId());
            theirs.sisters.add(from.colonyId());
            store.setDirty();
            return LINKED;
        }
        if (mine.asked.size() >= ColonyTrade.MAX_LINKS) {
            return TOO_MANY_LINKS;
        }
        mine.asked.add(to.colonyId());
        store.setDirty();
        return ASKED;
    }

    /** Ends a link, takes back a request or turns one down. Lane cargo goes back to storage. */
    public static String unlink(ServerPlayer player, Colony from, UUID to) {
        if (!manages(player, from)) {
            return NOT_ALLOWED;
        }
        ColonyTrade store = ColonyTrade.get(server(player));
        ColonyTrade.Account mine = store.account(from.colonyId());
        ColonyTrade.Account theirs = store.peek(to);
        boolean any = mine.sisters.remove(to) | mine.asked.remove(to);
        if (theirs != null) {
            any |= theirs.sisters.remove(from.colonyId()) | theirs.asked.remove(from.colonyId());
        }
        store.setDirty(); // the next cycle of each colony closes its lane and brings the cargo home
        return any ? UNLINKED : NOT_LINKED;
    }

    // --- lanes --------------------------------------------------------------------

    public static String openLane(ServerPlayer player, Colony from, UUID to) {
        if (!manages(player, from)) {
            return NOT_ALLOWED;
        }
        if (!NeroColoniesConfig.TRADE_LANES.get()) {
            return OFF;
        }
        ColonyTrade store = ColonyTrade.get(server(player));
        ColonyTrade.Account mine = store.account(from.colonyId());
        if (!mine.sisters.contains(to)) {
            return NOT_LINKED;
        }
        if (mine.dock == null) {
            return NO_DOCK;
        }
        if (mine.lanes.stream().anyMatch(lane -> lane.to().equals(to))) {
            return LANE_EXISTS;
        }
        if (mine.lanes.size() >= TradeRules.lanes(mine.dock.level(),
                NeroColoniesConfig.TRADE_LANES_PER_COLONY.get())) {
            return TOO_MANY_LANES;
        }
        mine.lanes.add(new TradeLane(store.nextId(), to, java.util.List.of(), TradeLane.DEFAULT_RESERVE, false, 0L,
                0L, java.util.List.of(), 0L));
        return LANE_OPEN;
    }

    /** Closes a lane. What lies on the dock for it becomes a parcel of the colony's own. */
    public static String closeLane(ServerPlayer player, Colony from, long id) {
        if (!manages(player, from)) {
            return NOT_ALLOWED;
        }
        MinecraftServer server = server(player);
        ColonyTrade store = ColonyTrade.get(server);
        ColonyTrade.Account mine = store.account(from.colonyId());
        TradeLane lane = mine.lane(id);
        if (lane == null) {
            return NO_LANE;
        }
        if (!lane.cargo().isEmpty()) {
            mine.parcels.add(new Parcel(java.util.Optional.empty(), lane.cargo(), 0L, ColonyTrade.now(server)));
        }
        mine.lanes.remove(lane);
        TradeCycle.forgetLane(id);
        store.setDirty();
        return LANE_CLOSED;
    }

    /** Sets how many of an item a lane keeps at the other colony; 0 takes the order off. */
    public static String order(ServerPlayer player, Colony from, long id, Identifier item, int keep) {
        if (!BuiltInRegistries.ITEM.containsKey(item)
                || BuiltInRegistries.ITEM.getValue(item) == net.minecraft.world.item.Items.AIR) {
            return NO_ITEM;
        }
        return change(player, from, id, lane -> lane.order(item, keep) ? DONE : TOO_MANY_ORDERS);
    }

    public static String reserve(ServerPlayer player, Colony from, long id, int items) {
        return change(player, from, id, lane -> {
            lane.reserve(items);
            return DONE;
        });
    }

    public static String pause(ServerPlayer player, Colony from, long id, boolean paused) {
        return change(player, from, id, lane -> {
            lane.paused(paused);
            return DONE;
        });
    }

    /** The sender's price per item. */
    public static String ask(ServerPlayer player, Colony from, long id, long credits) {
        return change(player, from, id, lane -> {
            lane.ask(credits);
            return DONE;
        });
    }

    /** The most the receiving colony pays per item: only its own Owner or Chiefs may say. */
    public static String bid(ServerPlayer player, Colony receiver, long id, long credits) {
        if (!manages(player, receiver)) {
            return NOT_ALLOWED;
        }
        ColonyTrade store = ColonyTrade.get(server(player));
        for (ColonyTrade.Account account : store.accounts()) {
            TradeLane lane = account.lane(id);
            if (lane != null && lane.to().equals(receiver.colonyId())) {
                lane.bid(credits);
                store.setDirty();
                return DONE;
            }
        }
        return NO_LANE;
    }

    private static String change(ServerPlayer player, Colony from, long id,
            java.util.function.Function<TradeLane, String> edit) {
        if (!manages(player, from)) {
            return NOT_ALLOWED;
        }
        ColonyTrade store = ColonyTrade.get(server(player));
        ColonyTrade.Account mine = store.peek(from.colonyId());
        TradeLane lane = mine == null ? null : mine.lane(id);
        if (lane == null) {
            return NO_LANE;
        }
        String answer = edit.apply(lane);
        store.setDirty();
        return answer;
    }

    // --- expeditions ----------------------------------------------------------------

    /** Sends an expedition from a colony whose beacon is loaded. */
    public static String expedition(ServerPlayer player, Colony colony, ExpeditionKind kind, int party) {
        if (!manages(player, colony)) {
            return NOT_ALLOWED;
        }
        MinecraftServer server = server(player);
        ServerLevel level = server.getLevel(colony.dimension());
        if (level == null || !level.isLoaded(colony.beaconPos())) {
            return NO_COLONY;
        }
        ColonyTrade store = ColonyTrade.get(server);
        return Expeditions.send(level, store, store.account(colony.colonyId()), colony, kind, party);
    }

    /** The colony with this name that the player manages or, failing that, the only one of that name. */
    @Nullable
    public static Colony named(MinecraftServer server, ServerPlayer player, String name) {
        Colony found = null;
        int matches = 0;
        for (Colony colony : ColonyState.get(server).colonies()) {
            if (colony.name().equalsIgnoreCase(name.trim()) && !ColonyLife.isSandbox(server, colony.colonyId())) {
                if (manages(player, colony)) {
                    return colony;
                }
                found = colony;
                matches++;
            }
        }
        return matches == 1 ? found : null;
    }
}
