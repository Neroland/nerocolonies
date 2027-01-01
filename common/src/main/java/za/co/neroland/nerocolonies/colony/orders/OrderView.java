package za.co.neroland.nerocolonies.colony.orders;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;

/**
 * A colony's orders as its members see them (since 1.13.0): the same picture for the Order Board's screen, the
 * commands and the companion app. Items and counts only; never a player and never a place.
 *
 * @param manage  whether the viewer may place and change orders
 * @param enabled whether orders are worked on
 * @param limit   most orders at once
 * @param largest most items in one order
 * @param counter whether the colony has a Pickup Counter
 * @param waiting items waiting there
 * @param filled  one-off orders finished so far
 */
public record OrderView(String name, boolean manage, boolean enabled, int limit, int largest, boolean counter,
        int waiting, int filled, List<Row> orders, List<Make> makes) {

    /** Most missing parts told for one order. */
    public static final int MAX_LACKS = 6;

    /** One order. {@code have} is how many are finished, or in stock for a "keep" order. */
    public record Row(long id, Identifier item, int count, boolean keep, int have, OrderCycle.State state,
            List<Lack> lacks) {
    }

    /** A missing part. {@code like} says that another item of its kind does as well. */
    public record Lack(Identifier item, boolean like, int count) {
    }

    /** Something this colony can make: how many are in stock, and whose work it is. */
    public record Make(Identifier item, int stock, Identifier trade) {
    }

    /** The language key of a state. */
    public static String key(OrderCycle.State state) {
        return "gui.nerocolonies.orders.state." + state.name().toLowerCase(java.util.Locale.ROOT);
    }

    public static OrderView of(MinecraftServer server, Colony colony, boolean manage) {
        ServerLevel level = OrderDesk.home(server, colony);
        ColonyOrders.Account account = ColonyOrders.get(server).account(colony.colonyId());
        List<Row> rows = new ArrayList<>();
        for (Order order : account.orders()) {
            List<Lack> lacks = OrderCycle.missing(level, colony, account, order).stream().limit(MAX_LACKS)
                    .map(part -> new Lack(part.what().options().get(0), part.what().options().size() > 1,
                            part.count())).toList();
            rows.add(new Row(order.id(), order.item(), order.count(), order.keep(),
                    order.keep() ? OrderCycle.owned(level, colony, account, order.item()) : order.made(),
                    OrderCycle.state(level, colony, account, order), lacks));
        }
        List<Make> makes = new ArrayList<>();
        for (Map.Entry<Identifier, List<MakingRecipe>> entry : OrderCycle.book(level, colony).entrySet()) {
            makes.add(new Make(entry.getKey(), OrderCycle.owned(level, colony, account, entry.getKey()),
                    entry.getValue().get(0).trade()));
        }
        return new OrderView(colony.name(), manage, OrderCycle.enabled(server, colony),
                NeroColoniesConfig.ORDERS_PER_COLONY.get(), NeroColoniesConfig.ORDER_MAX_COUNT.get(),
                account.hasCounter(), account.waiting(), account.filled(), List.copyOf(rows), List.copyOf(makes));
    }

    /** What the gallery's Order Board shows. Nothing is behind it. */
    public static OrderView exhibit(String name) {
        Identifier smith = mod("toolsmith");
        Identifier cook = mod("cook");
        Identifier mason = mod("mason");
        Identifier builder = mod("builder");
        return new OrderView(name, false, true, 16, 1024, true, 5, 12, List.of(
                new Row(1, vanilla("iron_pickaxe"), 4, false, 2, OrderCycle.State.MAKING, List.of()),
                new Row(2, vanilla("bread"), 64, true, 41, OrderCycle.State.WAITING, List.of()),
                new Row(3, vanilla("stone_bricks"), 128, true, 128, OrderCycle.State.STOCKED, List.of()),
                new Row(4, vanilla("shield"), 2, false, 0, OrderCycle.State.MISSING,
                        List.of(new Lack(vanilla("iron_ingot"), false, 2)))),
                List.of(new Make(vanilla("iron_pickaxe"), 1, smith), new Make(vanilla("iron_axe"), 0, smith),
                        new Make(vanilla("shield"), 0, smith), new Make(vanilla("bread"), 41, cook),
                        new Make(vanilla("stone_bricks"), 128, mason), new Make(vanilla("chest"), 3, builder)));
    }

    private static Identifier vanilla(String path) {
        return Identifier.withDefaultNamespace(path);
    }

    private static Identifier mod(String path) {
        return Identifier.fromNamespaceAndPath(za.co.neroland.nerocolonies.NeroColoniesCommon.MOD_ID, path);
    }
}
