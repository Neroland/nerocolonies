package za.co.neroland.nerocolonies.colony.orders;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyPermissions;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.platform.VersionCompat;

/**
 * Everything a person can do about colony orders (since 1.13.0), in one place for the Order Board's screen, the
 * commands and the link actions. Each call checks the permission itself and answers with the language key of what
 * happened. Orders are changed by the owner and Chiefs; goods are collected by every member.
 */
public final class OrderDesk {

    private static final String KEY = "message.nerocolonies.orders.";

    public static final String PLACED = KEY + "placed";
    public static final String CHANGED = KEY + "changed";
    public static final String CANCELLED = KEY + "cancelled";
    public static final String MOVED = KEY + "moved";
    public static final String COLLECTED = KEY + "collected";
    public static final String NOT_ALLOWED = KEY + "not_allowed";
    public static final String OFF = KEY + "off";
    public static final String CANNOT_MAKE = KEY + "cannot_make";
    public static final String BAD_COUNT = KEY + "bad_count";
    public static final String TOO_MANY = KEY + "too_many";
    public static final String NO_ORDER = KEY + "no_order";
    public static final String NOTHING = KEY + "nothing";
    public static final String NO_ROOM = KEY + "no_room";

    private OrderDesk() {
    }

    /** Whether the answer is a success, for its colour. */
    public static boolean good(String key) {
        return key.equals(PLACED) || key.equals(CHANGED) || key.equals(CANCELLED) || key.equals(MOVED)
                || key.equals(COLLECTED);
    }

    private static boolean manages(ServerPlayer player, Colony colony) {
        return ColonyPermissions.can(player, colony, ColonyPermissions.Action.PLAN)
                && !ColonyLife.isSandbox(server(player), colony.colonyId());
    }

    private static MinecraftServer server(ServerPlayer player) {
        return VersionCompat.level(player).getServer();
    }

    /** The world a colony stands in, for its buildings and recipes. */
    public static ServerLevel home(MinecraftServer server, Colony colony) {
        ServerLevel level = server.getLevel(colony.dimension());
        return level == null ? server.overworld() : level;
    }

    /**
     * Orders {@code count} of an item, once or to be kept in stock. A second "keep" order for the same item changes
     * the first one.
     */
    public static String place(ServerPlayer player, Colony colony, Identifier item, int count, boolean keep) {
        if (!manages(player, colony)) {
            return NOT_ALLOWED;
        }
        if (!NeroColoniesConfig.COLONY_ORDERS.get()) {
            return OFF;
        }
        if (count < 1 || count > NeroColoniesConfig.ORDER_MAX_COUNT.get()) {
            return BAD_COUNT;
        }
        MinecraftServer server = server(player);
        if (!OrderCycle.book(home(server, colony), colony).containsKey(item)) {
            return CANNOT_MAKE;
        }
        ColonyOrders store = ColonyOrders.get(server);
        ColonyOrders.Account account = store.account(colony.colonyId());
        Order same = keep ? account.orders.stream().filter(order -> order.keep() && order.item().equals(item))
                .findFirst().orElse(null) : null;
        if (same != null) {
            account.replace(same.withCount(count));
        } else if (account.orders.size() >= NeroColoniesConfig.ORDERS_PER_COLONY.get()) {
            return TOO_MANY;
        } else {
            account.orders.add(new Order(store.nextId(), item, count, keep, 0));
        }
        store.setDirty();
        OrderCycle.changed(colony.colonyId());
        return same == null ? PLACED : CHANGED;
    }

    /** Changes how many an order asks for. */
    public static String count(ServerPlayer player, Colony colony, long id, int count) {
        if (!manages(player, colony)) {
            return NOT_ALLOWED;
        }
        ColonyOrders store = ColonyOrders.get(server(player));
        ColonyOrders.Account account = store.account(colony.colonyId());
        Order order = account.order(id);
        if (order == null) {
            return NO_ORDER;
        }
        if (count < 1 || count > NeroColoniesConfig.ORDER_MAX_COUNT.get()
                || !order.keep() && count <= order.made()) {
            return BAD_COUNT;
        }
        account.replace(order.withCount(count));
        store.setDirty();
        OrderCycle.changed(colony.colonyId());
        return CHANGED;
    }

    /** Ends an order. What is finished stays at the counter; parts under way go back to storage. */
    public static String cancel(ServerPlayer player, Colony colony, long id) {
        if (!manages(player, colony)) {
            return NOT_ALLOWED;
        }
        ColonyOrders store = ColonyOrders.get(server(player));
        if (!store.account(colony.colonyId()).orders.removeIf(order -> order.id() == id)) {
            return NO_ORDER;
        }
        store.setDirty();
        OrderCycle.changed(colony.colonyId());
        return CANCELLED;
    }

    /** Moves an order one place up or down. The one on top is served first. */
    public static String move(ServerPlayer player, Colony colony, long id, boolean up) {
        if (!manages(player, colony)) {
            return NOT_ALLOWED;
        }
        ColonyOrders store = ColonyOrders.get(server(player));
        List<Order> orders = store.account(colony.colonyId()).orders;
        for (int at = 0; at < orders.size(); at++) {
            if (orders.get(at).id() == id) {
                int to = Math.max(0, Math.min(orders.size() - 1, at + (up ? -1 : 1)));
                orders.add(to, orders.remove(at));
                store.setDirty();
                OrderCycle.changed(colony.colonyId());
                return MOVED;
            }
        }
        return NO_ORDER;
    }

    /** What a member took from the counter, or why not. */
    public record Handed(String key, @Nullable Component goods) {
    }

    /** Hands a member everything that waits, as far as their inventory has room. The rest stays. */
    public static Handed collect(ServerPlayer player, Colony colony) {
        if (!ColonyPermissions.can(player, colony, ColonyPermissions.Action.INTERACT)) {
            return new Handed(NOT_ALLOWED, null);
        }
        MinecraftServer server = server(player);
        ColonyOrders store = ColonyOrders.get(server);
        ColonyOrders.Account account = store.peek(colony.colonyId());
        if (account == null || account.goods.isEmpty()) {
            return new Handed(NOTHING, null);
        }
        Map<Item, Integer> taken = new LinkedHashMap<>();
        for (Iterator<ItemStack> each = account.goods.iterator(); each.hasNext();) {
            ItemStack stack = each.next();
            Item item = stack.getItem();
            int got = give(player.getInventory(), stack);
            if (got > 0) {
                taken.merge(item, got, Integer::sum);
            }
            if (stack.isEmpty()) {
                each.remove();
            }
        }
        if (taken.isEmpty()) {
            return new Handed(NO_ROOM, null);
        }
        store.setDirty();
        OrderCycle.changed(colony.colonyId());
        OrderCycle.show(server, account);
        return new Handed(COLLECTED, names(taken));
    }

    /** Moves as much of a stack as fits into an inventory. Vanilla's own add would void the rest in Creative. */
    private static int give(Inventory inventory, ItemStack stack) {
        int before = stack.getCount();
        while (!stack.isEmpty() && (inventory.getFreeSlot() >= 0 || inventory.getSlotWithRemainingSpace(stack) >= 0)) {
            int had = stack.getCount();
            inventory.add(stack);
            if (stack.getCount() == had) {
                break;
            }
        }
        return before - stack.getCount();
    }

    private static Component names(Map<Item, Integer> taken) {
        List<Component> parts = new ArrayList<>();
        taken.forEach((item, count) -> parts.add(Component.translatable("gui.nerocolonies.orders.amount", count,
                new ItemStack(item).getHoverName())));
        MutableComponent out = Component.empty();
        for (int i = 0; i < Math.min(4, parts.size()); i++) {
            out.append(i == 0 ? "" : ", ").append(parts.get(i));
        }
        return parts.size() > 4 ? out.append(", ...") : out;
    }
}
