package za.co.neroland.nerocolonies.colony.trade;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.economy.CoreCurrencies;
import za.co.neroland.nerolandcore.economy.CurrencyApi;
import za.co.neroland.nerolandcore.freight.Freight;
import za.co.neroland.nerolandcore.freight.FreightPlace;
import za.co.neroland.nerolandcore.freight.FreightQuote;
import za.co.neroland.nerolandcore.freight.FreightState;
import za.co.neroland.nerolandcore.freight.FreightTicket;
import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyCrossings;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.ItemTarget;
import za.co.neroland.nerocolonies.progression.ColonyGates;

/**
 * A colony's trade, once per colony cycle (since 1.10.0): take in what arrived, load what the lanes order, and
 * hand full loads to the best carrier both ends share.
 *
 * <p>Goods are always in exactly one place: colony storage, a Porter's hands, a lane's dock cargo, a carrier's
 * care or a parcel on the dock. Every step moves them in one tick. A colony whose beacon is not loaded does not
 * run; what is on its way keeps its time and is taken in when it does.
 */
public final class TradeCycle {

    /** How long Porters have to load before the colony tick lends a hand. */
    private static final long PORTER_TICKS = 600L;

    /** How long a part load waits for more. */
    private static final long PATIENCE_TICKS = 1_200L;

    /** How long a lane leaves a carrier alone that brought its goods back. */
    private static final long AVOID_TICKS = 12_000L;

    /** How long a load in a Porter's hands is counted. */
    private static final long HAND_TICKS = 1_200L;

    private record Hand(long lane, Identifier item, int count, long since) {
    }

    private record Avoid(long lane, Identifier provider) {
    }

    /** Goods a Porter should bring to the dock. */
    public record Job(long lane, Identifier item, int count, BlockPos dock) {
    }

    /** Lanes open for loading, with the stacks they take. Session memory. */
    private static final Map<Long, Integer> OPEN = new HashMap<>();
    /** When a lane last got something, or first wanted it. Session memory. */
    private static final Map<Long, Long> STIR = new HashMap<>();
    /** What Porters carry to docks, by Neran. Session memory. */
    private static final Map<UUID, List<Hand>> HANDS = new HashMap<>();
    private static final Map<Avoid, Long> AVOIDED = new HashMap<>();

    private TradeCycle() {
    }

    public static void tick(ServerLevel level, Colony colony) {
        MinecraftServer server = level.getServer();
        if (ColonyLife.isSandbox(server, colony.colonyId())) {
            return;
        }
        ColonyTrade store = ColonyTrade.get(server);
        ColonyTrade.Account account = store.peek(colony.colonyId());
        if (account == null) {
            return; // begins when a player first opens the dock or links the colony
        }
        ColonyTrade.Dock dock = TradeDocks.refresh(level, colony, store, account);
        collect(server, store, account, colony);
        settle(level, store, account, colony);
        Expeditions.tick(level, store, account, colony);
        for (TradeLane lane : account.lanes()) {
            run(level, store, account, colony, lane);
        }
        if (dock != null) {
            int stacks = account.lanes.stream().mapToInt(TradeLane::cargoStacks).sum()
                    + account.parcels.stream().mapToInt(parcel -> parcel.goods().size()).sum();
            TradeDocks.show(level, dock, TradeRules.pile(stacks, TradeRules.stacks(dock.level())));
        }
    }

    // --- arrivals -------------------------------------------------------------

    /** Takes over every shipment that is this colony's to take. */
    private static void collect(MinecraftServer server, ColonyTrade store, ColonyTrade.Account account,
            Colony colony) {
        ColonyState state = ColonyState.get(server);
        UUID id = colony.colonyId();
        long now = ColonyTrade.now(server);
        for (Load load : store.loads()) {
            boolean mine = load.to().equals(id);
            if (!mine && !load.from().equals(id)) {
                continue;
            }
            boolean otherGone = state.colony(mine ? load.from() : load.to()) == null;
            FreightState where = Freight.status(server, load.ticket()).state();
            if (where == FreightState.UNKNOWN) {
                if (Freight.nameKey(load.ticket().provider()).isPresent()) {
                    store.loads.remove(load); // the carrier is here and has nothing under this number
                    store.setDirty();
                }
                continue;
            }
            boolean delivered = where == FreightState.ARRIVED && mine;
            boolean cameBack = where == FreightState.RETURNED && !mine;
            boolean orphaned = otherGone && where.collectable();
            if (!delivered && !cameBack && !orphaned) {
                continue;
            }
            List<ItemStack> goods = Freight.collect(server, load.ticket());
            store.loads.remove(load);
            store.setDirty();
            if (goods.isEmpty()) {
                continue;
            }
            if (delivered) {
                account.parcels.add(new Parcel(Optional.of(load.from()), goods, load.price(), now));
                if (load.lane() != 0L) {
                    delivered(server, store, account, colony, state.colony(load.from()), load.items());
                }
            } else {
                account.parcels.add(new Parcel(Optional.empty(), goods, 0L, now));
                AVOIDED.put(new Avoid(load.lane(), load.ticket().provider()), now + AVOID_TICKS);
            }
        }
    }

    private static void delivered(MinecraftServer server, ColonyTrade store, ColonyTrade.Account account,
            Colony colony, @Nullable Colony sender, int items) {
        account.received += items;
        ColonyCrossings.count(server, colony, ColonyCrossings.GOODS_TRADED, account.received + account.sent);
        ColonyGates.recordForOwner(server, colony, ColonyGates.FIRST_TRADE);
        za.co.neroland.nerocolonies.link.ColonyLinkEvents.loadArrived(colony, items);
        if (sender != null) {
            ColonyTrade.Account theirs = store.account(sender.colonyId());
            theirs.sent += items;
            ColonyCrossings.count(server, sender, ColonyCrossings.GOODS_TRADED, theirs.received + theirs.sent);
            ColonyGates.recordForOwner(server, sender, ColonyGates.FIRST_TRADE);
        }
    }

    /** Pays for what lies on the dock and moves it into storage; what does not fit stays on the dock. */
    private static void settle(ServerLevel level, ColonyTrade store, ColonyTrade.Account account, Colony colony) {
        if (account.parcels.isEmpty()) {
            return;
        }
        MinecraftServer server = level.getServer();
        int slots = ColonyStorage.usableSlots(level, colony);
        List<Parcel> kept = new ArrayList<>();
        for (Parcel parcel : List.copyOf(account.parcels)) {
            if (parcel.price() > 0L) {
                Colony sender = parcel.from().map(ColonyState.get(server)::colony).orElse(null);
                if (sender == null || sameOwner(sender, colony) || !sender.hasOwner()
                        || !CurrencyApi.hasRealProvider()
                        || (colony.hasOwner() && CurrencyApi.transfer(colony.ownerId(), sender.ownerId(),
                                CoreCurrencies.CREDITS, parcel.price(), NeroColoniesCommon.MOD_ID, "trade_lane"))) {
                    parcel = parcel.paid();
                } else {
                    if (ColonyTrade.now(server) - parcel.since() < Parcel.PAY_WITHIN
                            || !sendBack(server, store, colony, sender, parcel)) {
                        kept.add(parcel);
                    }
                    continue;
                }
            }
            storeAll(server, colony, parcel.goods(), slots);
            if (!parcel.goods().isEmpty()) {
                kept.add(parcel);
            }
        }
        account.parcels.clear();
        account.parcels.addAll(kept);
        store.setDirty();
    }

    /** Puts stacks into storage and leaves in the list only what did not fit. */
    private static void storeAll(MinecraftServer server, Colony colony, List<ItemStack> goods, int slots) {
        for (int i = goods.size() - 1; i >= 0; i--) {
            int left = ColonyStorage.insert(server, colony.colonyId(), goods.get(i), slots);
            if (left <= 0) {
                goods.remove(i);
            } else {
                goods.set(i, goods.get(i).copyWithCount(left));
            }
        }
    }

    private static boolean sendBack(MinecraftServer server, ColonyTrade store, Colony from, Colony to,
            Parcel parcel) {
        for (FreightQuote quote : Freight.quotes(server, place(from), place(to))) {
            if (quote.maxStacks() >= parcel.goods().size()) {
                Optional<FreightTicket> ticket = Freight.ship(server, quote.provider(), place(from), place(to),
                        parcel.goods());
                if (ticket.isPresent()) {
                    store.loads.add(new Load(0L, from.colonyId(), to.colonyId(), ticket.get(), 0L,
                            Load.count(parcel.goods())));
                    return true;
                }
            }
        }
        return false;
    }

    // --- departures -----------------------------------------------------------

    private static void run(ServerLevel level, ColonyTrade store, ColonyTrade.Account account, Colony colony,
            TradeLane lane) {
        MinecraftServer server = level.getServer();
        OPEN.remove(lane.id());
        Colony to = ColonyState.get(server).colony(lane.to());
        TradeLane.Status blocked = null;
        FreightQuote quote = null;
        ColonyTrade.Account theirs = store.peek(lane.to());
        int index = account.lanes.indexOf(lane);
        if (to == null || !account.sisters.contains(lane.to())) {
            unload(level, store, colony, lane);
            if (lane.cargo().isEmpty()) {
                account.lanes.remove(lane);
                store.setDirty();
            }
            return;
        }
        if (lane.paused() || !NeroColoniesConfig.TRADE_LANES.get()) {
            blocked = TradeLane.Status.PAUSED;
        } else if (account.dock == null || theirs == null || theirs.dock == null
                || index >= TradeRules.lanes(account.dock.level(), NeroColoniesConfig.TRADE_LANES_PER_COLONY.get())) {
            blocked = TradeLane.Status.NO_DOCK;
        } else if (price(colony, to, lane, 1) < 0L) {
            blocked = TradeLane.Status.PRICE;
        } else {
            quote = route(server, lane, place(colony), place(to));
            if (quote == null) {
                blocked = TradeLane.Status.NO_ROUTE;
            }
        }
        if (blocked != null || quote == null) {
            unload(level, store, colony, lane);
            lane.status(blocked == null ? TradeLane.Status.NO_ROUTE : blocked);
            STIR.remove(lane.id());
            return;
        }
        int underWay = 0;
        for (Load load : store.loads) {
            if (load.lane() == lane.id() && Freight.nameKey(load.ticket().provider()).isPresent()) {
                underWay++;
            }
        }
        long now = ColonyTrade.now(server);
        int cap = Math.min(TradeRules.stacks(account.dock.level()), quote.maxStacks());
        Wants wants = wants(server, store, colony, lane);
        if (underWay < TradeRules.MAX_UNDER_WAY && lane.cargoStacks() < cap && wants.next() != null) {
            OPEN.put(lane.id(), cap);
            long stir = STIR.computeIfAbsent(lane.id(), key -> now);
            if (now - stir >= PORTER_TICKS) {
                // No Porter has touched this lane for a while: the colony tick loads a stack itself.
                TradeLane.Order order = wants.next();
                ItemStack stack = ColonyStorage.take(server, colony.colonyId(), target(order.item()), wants.count());
                load(level, store, colony, lane, stack, cap);
                wants = wants(server, store, colony, lane);
            }
        }
        boolean ready = !lane.cargo().isEmpty() && underWay < TradeRules.MAX_UNDER_WAY
                && ((wants.next() == null && !inHands(lane.id(), now)) || lane.cargoStacks() >= cap
                        || now - lane.loadingSince() >= PATIENCE_TICKS);
        if (ready && ship(server, store, colony, to, lane, quote)) {
            underWay++;
            OPEN.remove(lane.id());
        }
        lane.status(!lane.cargo().isEmpty() || OPEN.containsKey(lane.id()) ? TradeLane.Status.LOADING
                : underWay > 0 ? TradeLane.Status.UNDER_WAY
                : wants.short_() ? TradeLane.Status.NO_SURPLUS
                : theirs.owed() > 0L ? TradeLane.Status.UNPAID : TradeLane.Status.IDLE);
    }

    private static boolean ship(MinecraftServer server, ColonyTrade store, Colony from, Colony to, TradeLane lane,
            FreightQuote quote) {
        List<ItemStack> goods = List.copyOf(lane.cargo());
        if (goods.size() > quote.maxStacks()) {
            goods = goods.subList(0, quote.maxStacks()); // a smaller carrier than the one it was loaded for
        }
        int items = goods.stream().mapToInt(ItemStack::getCount).sum();
        long price = Math.max(0L, price(from, to, lane, items));
        Optional<FreightTicket> ticket = Freight.ship(server, quote.provider(), place(from), place(to), goods);
        if (ticket.isEmpty()) {
            AVOIDED.put(new Avoid(lane.id(), quote.provider()), ColonyTrade.now(server) + PATIENCE_TICKS);
            return false;
        }
        store.loads.add(new Load(lane.id(), from.colonyId(), to.colonyId(), ticket.get(), price,
                Load.count(goods)));
        lane.cargo().subList(0, goods.size()).clear();
        lane.loadingSince(ColonyTrade.now(server));
        STIR.remove(lane.id());
        store.setDirty();
        return true;
    }

    /** The next order to load, and whether anything is missing at the other end that cannot be spared. */
    private record Wants(@Nullable TradeLane.Order next, int count, boolean short_) {
    }

    private static Wants wants(MinecraftServer server, ColonyTrade store, Colony colony, TradeLane lane) {
        long now = ColonyTrade.now(server);
        ColonyTrade.Account theirs = store.peek(lane.to());
        boolean missing = false;
        for (TradeLane.Order order : lane.orders()) {
            int coming = 0;
            for (ItemStack stack : lane.cargo()) {
                coming += order.item().equals(id(stack)) ? stack.getCount() : 0;
            }
            for (Load load : store.loads) {
                if (load.to().equals(lane.to()) && Freight.nameKey(load.ticket().provider()).isPresent()) {
                    coming += load.counts().getOrDefault(order.item(), 0);
                }
            }
            for (Hand hand : hands()) {
                if (hand.lane() == lane.id() && hand.item().equals(order.item()) && now - hand.since() < HAND_TICKS) {
                    coming += hand.count();
                }
            }
            if (theirs != null) {
                for (Parcel parcel : theirs.parcels) {
                    for (ItemStack stack : parcel.goods()) {
                        coming += order.item().equals(id(stack)) ? stack.getCount() : 0;
                    }
                }
            }
            ItemTarget target = target(order.item());
            int there = ColonyStorage.count(server, lane.to(), target);
            int here = ColonyStorage.count(server, colony.colonyId(), target);
            int amount = TradeRules.amount(order.keep(), there, coming, here, lane.reserve());
            if (amount > 0) {
                return new Wants(order, amount, false);
            }
            missing |= there + coming < order.keep();
        }
        return new Wants(null, 0, missing);
    }

    private static void load(ServerLevel level, ColonyTrade store, Colony colony, TradeLane lane, ItemStack stack,
            int cap) {
        if (stack.isEmpty()) {
            return;
        }
        long now = ColonyTrade.now(level.getServer());
        if (lane.cargo().isEmpty()) {
            lane.loadingSince(now);
        }
        lane.load(stack, cap);
        if (!stack.isEmpty()) {
            ColonyStorage.insertAnywhere(level.getServer(), colony.colonyId(), stack);
        }
        store.setDirty();
    }

    /** Puts a lane's dock cargo back into storage; what does not fit stays on the dock. */
    static void unload(ServerLevel level, ColonyTrade store, Colony colony, TradeLane lane) {
        if (!lane.cargo().isEmpty()) {
            storeAll(level.getServer(), colony, lane.cargo(), ColonyStorage.usableSlots(level, colony));
            store.setDirty();
        }
    }

    /** The best carrier for a lane: a line of its own first, then a ship that calls, then the caravan. */
    @Nullable
    static FreightQuote route(MinecraftServer server, @Nullable TradeLane lane, FreightPlace from,
            FreightPlace to) {
        long now = ColonyTrade.now(server);
        AVOIDED.values().removeIf(until -> until <= now);
        FreightQuote onFoot = null;
        for (FreightQuote quote : Freight.quotes(server, from, to)) {
            if (lane != null && AVOIDED.containsKey(new Avoid(lane.id(), quote.provider()))) {
                continue;
            }
            if (!quote.provider().equals(CaravanFreight.ID)) {
                return quote;
            }
            onFoot = quote;
        }
        return onFoot;
    }

    /** Whether a carrier other than the caravan serves one of a colony's lanes (since 2.0.0). */
    public static boolean carrierCalls(ServerLevel level, Colony colony) {
        ColonyTrade.Account account = ColonyTrade.get(level.getServer()).peek(colony.colonyId());
        if (account == null || account.dock == null) {
            return false;
        }
        for (TradeLane lane : account.lanes) {
            Colony to = ColonyState.get(level.getServer()).colony(lane.to());
            FreightQuote quote = to == null ? null : route(level.getServer(), lane, place(colony), place(to));
            if (quote != null && !quote.provider().equals(CaravanFreight.ID)) {
                return true;
            }
        }
        return false;
    }

    // --- Porters --------------------------------------------------------------

    /** What a Porter of this colony should fetch for the dock now, or null. */
    @Nullable
    public static Job nextJob(ServerLevel level, Colony colony) {
        MinecraftServer server = level.getServer();
        ColonyTrade store = ColonyTrade.get(server);
        ColonyTrade.Account account = store.peek(colony.colonyId());
        if (account == null || account.dock == null || !account.dock.dimension().equals(level.dimension())) {
            return null;
        }
        for (TradeLane lane : account.lanes) {
            Integer cap = OPEN.get(lane.id());
            long now = ColonyTrade.now(server);
            long coming = hands().stream().filter(hand -> hand.lane() == lane.id() && now - hand.since() < HAND_TICKS)
                    .count();
            if (cap == null || lane.cargoStacks() + coming >= cap) {
                continue;
            }
            Wants wants = wants(server, store, colony, lane);
            if (wants.next() != null) {
                return new Job(lane.id(), wants.next().item(), wants.count(), account.dock.pos());
            }
        }
        return null;
    }

    /** Takes a stack out of storage for a Porter to carry. Empty when it has gone in the meantime. */
    public static ItemStack fetch(MinecraftServer server, Colony colony, Job job, UUID neran) {
        ItemStack stack = ColonyStorage.take(server, colony.colonyId(), target(job.item()), job.count());
        if (!stack.isEmpty()) {
            long now = ColonyTrade.now(server);
            // A Porter with a handcart fetches several stacks on one trip.
            HANDS.computeIfAbsent(neran, id -> new ArrayList<>())
                    .add(new Hand(job.lane(), job.item(), stack.getCount(), now));
            STIR.put(job.lane(), now);
        }
        return stack;
    }

    /** A Porter puts its stack on the dock. What the lane does not take any more goes to storage. */
    public static void deliver(ServerLevel level, Colony colony, long laneId, ItemStack stack, UUID neran) {
        HANDS.remove(neran);
        ColonyTrade store = ColonyTrade.get(level.getServer());
        ColonyTrade.Account account = store.peek(colony.colonyId());
        TradeLane lane = account == null ? null : account.lane(laneId);
        if (lane == null || account.dock == null) {
            ColonyStorage.insertAnywhere(level.getServer(), colony.colonyId(), stack);
            return;
        }
        STIR.put(laneId, ColonyTrade.now(level.getServer()));
        load(level, store, colony, lane, stack, OPEN.getOrDefault(laneId, TradeRules.stacks(account.dock.level())));
        int stacks = account.lanes.stream().mapToInt(TradeLane::cargoStacks).sum();
        TradeDocks.show(level, account.dock, TradeRules.pile(stacks, TradeRules.stacks(account.dock.level())));
    }

    /** A Porter gave up its walk; its goods are the caller's. */
    public static void dropped(UUID neran) {
        HANDS.remove(neran);
    }

    private static List<Hand> hands() {
        return HANDS.values().stream().flatMap(List::stream).toList();
    }

    private static boolean inHands(long lane, long now) {
        return hands().stream().anyMatch(hand -> hand.lane() == lane && now - hand.since() < HAND_TICKS);
    }

    // --- the end of a colony ----------------------------------------------------

    /**
     * Brings a colony's goods home before it goes: lane cargo, dock parcels and expedition tools move into its
     * storage. Goods it never paid for go back to the dock of the colony that sent them.
     */
    public static void goodsHome(@Nullable MinecraftServer server, UUID colonyId) {
        ColonyTrade store = server == null ? null : ColonyTrade.get(server);
        ColonyTrade.Account account = store == null ? null : store.peek(colonyId);
        if (account == null) {
            return;
        }
        for (TradeLane lane : account.lanes) {
            lane.cargo().forEach(stack -> ColonyStorage.insertAnywhere(server, colonyId, stack));
            lane.cargo().clear();
        }
        for (Parcel parcel : account.parcels) {
            UUID sender = parcel.from().orElse(null);
            if (parcel.price() > 0L && sender != null && ColonyState.get(server).colony(sender) != null) {
                store.account(sender).parcels.add(new Parcel(Optional.empty(), parcel.goods(), 0L,
                        ColonyTrade.now(server)));
            } else {
                parcel.goods().forEach(stack -> ColonyStorage.insertAnywhere(server, colonyId, stack));
            }
        }
        account.parcels.clear();
        for (Expedition trip : account.expeditions) {
            trip.tool().forEach(stack -> ColonyStorage.insertAnywhere(server, colonyId, stack));
        }
        account.expeditions.clear();
        store.setDirty();
    }

    /** Forgets a colony that is gone. Goods of other colonies on their way to it turn round. */
    public static void forget(@Nullable MinecraftServer server, UUID colonyId) {
        if (server == null) {
            return;
        }
        ColonyTrade store = ColonyTrade.get(server);
        ColonyTrade.Account gone = store.remove(colonyId);
        long now = ColonyTrade.now(server);
        for (ColonyTrade.Account account : store.accounts()) {
            for (TradeLane lane : account.lanes()) {
                if (lane.to().equals(colonyId)) {
                    if (!lane.cargo().isEmpty()) {
                        account.parcels.add(new Parcel(Optional.empty(), lane.cargo(), 0L, now));
                    }
                    account.lanes.remove(lane);
                }
            }
        }
        for (Load load : store.loads()) {
            if (load.to().equals(colonyId)) {
                Freight.recall(server, load.ticket()); // only what has not left yet; the rest arrives and is fetched
                if (store.peek(load.from()) == null) {
                    store.loads.remove(load); // nobody is left at either end
                }
            } else if (load.from().equals(colonyId) && store.peek(load.to()) == null) {
                store.loads.remove(load);
            }
        }
        if (gone != null) {
            gone.lanes.forEach(lane -> forgetLane(lane.id()));
            for (Parcel parcel : gone.parcels) {
                UUID sender = parcel.from().orElse(null);
                // Goods nobody paid for still belong to the colony that sent them.
                if (parcel.price() > 0L && sender != null && ColonyState.get(server).colony(sender) != null) {
                    store.account(sender).parcels.add(new Parcel(Optional.empty(), parcel.goods(), 0L, now));
                }
            }
            store.setDirty();
        }
    }

    static void forgetLane(long id) {
        OPEN.remove(id);
        STIR.remove(id);
        AVOIDED.keySet().removeIf(avoid -> avoid.lane() == id);
    }

    /** Clears session memory. Called when the server stops. */
    public static void clearCaches() {
        OPEN.clear();
        STIR.clear();
        HANDS.clear();
        AVOIDED.clear();
    }

    // --- small things -----------------------------------------------------------

    /** What a colony is to a carrier: its claim. */
    static FreightPlace place(Colony colony) {
        return new FreightPlace(colony.dimension(), colony.beaconPos(), colony.claimRadius());
    }

    static boolean sameOwner(Colony a, Colony b) {
        return a.hasOwner() && b.hasOwner() && a.ownerId().equals(b.ownerId());
    }

    /** What {@code items} cost on this lane: 0 for free, -1 when the buyer will not pay it. */
    static long price(Colony from, Colony to, TradeLane lane, int items) {
        return TradeRules.price(lane.ask(), lane.bid(), items, sameOwner(from, to) || !from.hasOwner(),
                CurrencyApi.hasRealProvider());
    }

    static ItemTarget target(Identifier item) {
        return new ItemTarget(Optional.of(item), Optional.empty(), 1);
    }

    static Identifier id(ItemStack stack) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
    }
}
