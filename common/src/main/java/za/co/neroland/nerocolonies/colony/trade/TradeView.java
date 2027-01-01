package za.co.neroland.nerocolonies.colony.trade;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.economy.CurrencyApi;
import za.co.neroland.nerolandcore.freight.Freight;
import za.co.neroland.nerolandcore.freight.FreightQuote;
import za.co.neroland.nerolandcore.freight.FreightState;
import za.co.neroland.nerolandcore.freight.FreightStatus;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.colony.FoodSupply;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;

/**
 * One colony's trade as people see it (since 1.10.0): what the dock's screen, the commands and the companion app
 * show. Holds colony names and counts, never an owner, a player or a place. Times are ticks from now.
 *
 * @param dockLevel   0 without a dock
 * @param laneLimit   lanes this dock may run
 * @param loadStacks  stacks one load may hold
 * @param money       whether credits exist on this server; without them prices mean nothing
 * @param onDock      items lying on the dock that did not fit into storage or are not paid for
 * @param owed        credits owed for them
 */
public record TradeView(UUID colony, String name, boolean manage, int dockLevel, int laneLimit, int loadStacks,
        boolean money, int onDock, long owed, long sent, long received, List<Sister> sisters, List<Lane> lanes,
        List<Lane> incoming, List<Moving> moving, Away away) {

    /** How another colony stands to this one. */
    public enum Tie {
        LINKED,
        /** This colony asked and waits for an answer. */
        ASKED,
        /** The other colony asked and waits for this one. */
        ASKS,
        /** Not linked, but the viewer manages both. */
        OWN;

        public String key() {
            return "gui.nerocolonies.trade.tie." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public record Sister(UUID id, String name, Tie tie, boolean dock) {
    }

    /**
     * A lane, from the sender's side in {@link #lanes} and from the receiver's in {@link #incoming}.
     *
     * @param other   the colony at the other end
     * @param carrier the language key of the carrier the next load would take, or empty
     */
    public record Lane(long id, UUID other, String name, TradeLane.Status status, boolean paused, int reserve,
            long ask, long bid, String carrier, List<Order> orders) {
    }

    /** One standing order: keep {@code keep}; {@code there} are there and {@code loaded} lie on the dock. */
    public record Order(Identifier item, int keep, int there, int loaded) {
    }

    /**
     * A load on its way.
     *
     * @param left  ticks until it arrives, or -1 when the carrier has no timetable
     * @param total the whole trip in ticks, or -1
     */
    public record Moving(boolean incoming, String name, String carrier, int items, long left, long total) {
    }

    /**
     * Expeditions.
     *
     * @param kind    the trip under way, or null
     * @param party   how many are away
     * @param left    ticks until they come home
     * @param largest the largest party that could leave now
     * @param food    food in storage
     * @param tools   whether the colony has the tool for each kind, in the order of {@link ExpeditionKind}
     */
    public record Away(boolean enabled, @Nullable ExpeditionKind kind, int party, long left, long total, int largest,
            int food, List<Boolean> tools, long trips) {
    }

    /**
     * Builds the view.
     *
     * @param manage  whether the viewer is an Owner or Chief here
     * @param managed which other colonies the viewer manages; those are offered for linking
     */
    public static TradeView of(MinecraftServer server, Colony colony, boolean manage, Predicate<Colony> managed) {
        ColonyTrade store = ColonyTrade.get(server);
        ColonyState state = ColonyState.get(server);
        UUID id = colony.colonyId();
        ColonyTrade.Account seen = store.peek(id);
        ColonyTrade.Account account = seen == null ? new ColonyTrade.Account(id) : seen;
        long now = ColonyTrade.now(server);

        List<Sister> sisters = new ArrayList<>();
        for (Colony other : state.colonies()) {
            UUID otherId = other.colonyId();
            if (otherId.equals(id) || za.co.neroland.nerocolonies.colony.ColonyLife.isSandbox(server, otherId)) {
                continue;
            }
            ColonyTrade.Account theirs = store.peek(otherId);
            Tie tie = account.sisters.contains(otherId) ? Tie.LINKED
                    : theirs != null && theirs.asked.contains(id) ? Tie.ASKS
                    : account.asked.contains(otherId) ? Tie.ASKED
                    : manage && managed.test(other) ? Tie.OWN : null;
            if (tie != null) {
                sisters.add(new Sister(otherId, other.name(), tie, theirs != null && theirs.dock != null));
            }
        }
        sisters.sort(java.util.Comparator.comparing(Sister::tie).thenComparing(Sister::name));

        List<Lane> lanes = new ArrayList<>();
        for (TradeLane lane : account.lanes) {
            Colony other = state.colony(lane.to());
            if (other != null) {
                lanes.add(lane(server, store, colony, other, lane, other));
            }
        }
        List<Lane> incoming = new ArrayList<>();
        for (Colony other : state.colonies()) {
            ColonyTrade.Account theirs = store.peek(other.colonyId());
            if (theirs == null) {
                continue;
            }
            for (TradeLane lane : theirs.lanes) {
                if (lane.to().equals(id)) {
                    incoming.add(lane(server, store, other, colony, lane, other));
                }
            }
        }

        List<Moving> moving = new ArrayList<>();
        for (Load load : store.loads) {
            boolean in = load.to().equals(id);
            if (!in && !load.from().equals(id)) {
                continue;
            }
            Colony other = state.colony(in ? load.from() : load.to());
            FreightStatus status = Freight.status(server, load.ticket());
            if (status.state() == FreightState.UNKNOWN) {
                continue;
            }
            boolean timed = status.state() == FreightState.MOVING && status.arrives() != FreightStatus.NO_TIME;
            moving.add(new Moving(in, other == null ? "" : other.name(),
                    Freight.nameKey(load.ticket().provider()).orElse(""), load.items(),
                    timed ? Math.max(0L, status.arrives() - now) : status.state().collectable() ? 0L : -1L,
                    timed ? Math.max(1L, status.arrives() - status.departed()) : -1L));
        }

        int onDock = 0;
        for (Parcel parcel : account.parcels) {
            onDock += parcel.items();
        }
        int dockLevel = account.dock == null ? 0 : account.dock.level();
        return new TradeView(id, colony.name(), manage, dockLevel,
                TradeRules.lanes(dockLevel, NeroColoniesConfig.TRADE_LANES_PER_COLONY.get()),
                TradeRules.stacks(dockLevel), CurrencyApi.hasRealProvider(), onDock, account.owed(), account.sent,
                account.received, List.copyOf(sisters), List.copyOf(lanes), List.copyOf(incoming),
                List.copyOf(moving), away(server, colony, account, now));
    }

    private static Lane lane(MinecraftServer server, ColonyTrade store, Colony from, Colony to, TradeLane lane,
            Colony other) {
        List<Order> orders = new ArrayList<>();
        for (TradeLane.Order order : lane.orders()) {
            int loaded = 0;
            for (ItemStack stack : lane.cargo()) {
                loaded += order.item().equals(TradeCycle.id(stack)) ? stack.getCount() : 0;
            }
            orders.add(new Order(order.item(), order.keep(),
                    ColonyStorage.count(server, to.colonyId(), TradeCycle.target(order.item())), loaded));
        }
        FreightQuote quote = TradeCycle.route(server, lane, TradeCycle.place(from), TradeCycle.place(to));
        return new Lane(lane.id(), other.colonyId(), other.name(), lane.status(), lane.paused(), lane.reserve(),
                lane.ask(), lane.bid(), quote == null ? "" : Freight.nameKey(quote.provider()).orElse(""),
                List.copyOf(orders));
    }

    private static Away away(MinecraftServer server, Colony colony, ColonyTrade.Account account, long now) {
        List<Boolean> tools = new ArrayList<>();
        for (ExpeditionKind kind : ExpeditionKind.dockKinds()) {
            tools.add(ColonyStorage.count(server, colony.colonyId(), Expeditions.toolTarget(kind)) > 0);
        }
        ServerLevel level = server.getLevel(colony.dimension());
        int largest = level == null || !level.isLoaded(colony.beaconPos()) ? 0
                : Expeditions.largestParty(level, colony, account);
        Expedition trip = Expeditions.current(account);
        return new Away(NeroColoniesConfig.EXPEDITIONS.get(), trip == null ? null : trip.kind(), account.away(),
                trip == null ? 0L : Math.max(0L, trip.returns() - now),
                trip == null ? 0L : Math.max(1L, trip.returns() - trip.departed()), largest,
                FoodSupply.storedFood(server, colony.colonyId()), List.copyOf(tools), account.trips);
    }
}
