package za.co.neroland.nerocolonies.colony.trade;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.data.LenientCodecs;

/**
 * One trade lane (since 1.10.0): standing orders from the colony that holds it to a linked colony. The goods
 * already lying on the dock for it are {@link #cargo}; they have left storage and are nowhere else.
 */
public final class TradeLane {

    /** "Keep {@code keep} of {@code item} at the other colony." */
    public record Order(Identifier item, int keep) {
        public static final Codec<Order> CODEC = RecordCodecBuilder.create(in -> in.group(
                Identifier.CODEC.fieldOf("item").forGetter(Order::item),
                Codec.INT.fieldOf("keep").forGetter(Order::keep)
        ).apply(in, Order::new));

        public Order {
            keep = Math.clamp(keep, 1, TradeRules.MAX_KEEP);
        }
    }

    /** What a lane is doing, for screens. Append only: the ordinal goes over the wire. */
    public enum Status {
        IDLE, LOADING, UNDER_WAY, PAUSED, NO_DOCK, NO_ROUTE, NO_SURPLUS, PRICE, UNPAID;

        public String key() {
            return "gui.nerocolonies.trade.status." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    static final Codec<TradeLane> CODEC = RecordCodecBuilder.create(in -> in.group(
            Codec.LONG.fieldOf("id").forGetter(TradeLane::id),
            Colony.UUID_CODEC.fieldOf("to").forGetter(TradeLane::to),
            LenientCodecs.list(Order.CODEC, "trade order").optionalFieldOf("orders", List.of())
                    .forGetter(TradeLane::orders),
            Codec.INT.optionalFieldOf("reserve", 0).forGetter(TradeLane::reserve),
            Codec.BOOL.optionalFieldOf("paused", false).forGetter(TradeLane::paused),
            Codec.LONG.optionalFieldOf("ask", 0L).forGetter(TradeLane::ask),
            Codec.LONG.optionalFieldOf("bid", 0L).forGetter(TradeLane::bid),
            LenientCodecs.list(() -> ItemStack.CODEC, "trade cargo").optionalFieldOf("cargo", List.of())
                    .forGetter(TradeLane::cargo),
            Codec.LONG.optionalFieldOf("since", 0L).forGetter(TradeLane::loadingSince)
    ).apply(in, TradeLane::new));

    /** What a new lane leaves in the sender's storage of each item. */
    public static final int DEFAULT_RESERVE = 64;

    private final long id;
    private final UUID to;
    private final List<Order> orders;
    private final List<ItemStack> cargo;
    private int reserve;
    private boolean paused;
    private long ask;
    private long bid;
    private long loadingSince;

    /** Session only: what the last cycle found, for the screens. */
    private Status status = Status.IDLE;

    TradeLane(long id, UUID to, List<Order> orders, int reserve, boolean paused, long ask, long bid,
            List<ItemStack> cargo, long loadingSince) {
        this.id = id;
        this.to = to;
        this.orders = new ArrayList<>(orders.subList(0, Math.min(orders.size(), TradeRules.MAX_ORDERS)));
        this.reserve = Math.clamp(reserve, 0, TradeRules.MAX_KEEP);
        this.paused = paused;
        this.ask = Math.max(0L, Math.min(TradeRules.MAX_PRICE, ask));
        this.bid = Math.max(0L, Math.min(TradeRules.MAX_PRICE, bid));
        this.cargo = new ArrayList<>(cargo);
        this.loadingSince = loadingSince;
    }

    public long id() {
        return this.id;
    }

    /** The colony the goods go to. */
    public UUID to() {
        return this.to;
    }

    public List<Order> orders() {
        return List.copyOf(this.orders);
    }

    public int reserve() {
        return this.reserve;
    }

    public boolean paused() {
        return this.paused;
    }

    /** The sender's price per item (0: free). */
    public long ask() {
        return this.ask;
    }

    /** The most the receiver pays per item. */
    public long bid() {
        return this.bid;
    }

    /** The goods on the dock for this lane, live. */
    List<ItemStack> cargo() {
        return this.cargo;
    }

    public int cargoItems() {
        return this.cargo.stream().mapToInt(ItemStack::getCount).sum();
    }

    public int cargoStacks() {
        return this.cargo.size();
    }

    long loadingSince() {
        return this.loadingSince;
    }

    void loadingSince(long tick) {
        this.loadingSince = tick;
    }

    public Status status() {
        return this.paused ? Status.PAUSED : this.status;
    }

    void status(Status now) {
        this.status = now;
    }

    void reserve(int items) {
        this.reserve = Math.clamp(items, 0, TradeRules.MAX_KEEP);
    }

    void paused(boolean stop) {
        this.paused = stop;
    }

    void ask(long credits) {
        this.ask = Math.max(0L, Math.min(TradeRules.MAX_PRICE, credits));
    }

    void bid(long credits) {
        this.bid = Math.max(0L, Math.min(TradeRules.MAX_PRICE, credits));
    }

    /** Adds or changes the order for one item; 0 or less removes it. False when the lane is full. */
    boolean order(Identifier item, int keep) {
        for (int i = 0; i < this.orders.size(); i++) {
            if (this.orders.get(i).item().equals(item)) {
                if (keep <= 0) {
                    this.orders.remove(i);
                } else {
                    this.orders.set(i, new Order(item, keep));
                }
                return true;
            }
        }
        if (keep <= 0) {
            return true;
        }
        if (this.orders.size() >= TradeRules.MAX_ORDERS) {
            return false;
        }
        this.orders.add(new Order(item, keep));
        return true;
    }

    /**
     * Puts goods on the dock, at most {@code maxStacks} stacks in all. The stack shrinks by what was taken.
     *
     * @return how many items were taken
     */
    int load(ItemStack stack, int maxStacks) {
        int before = stack.getCount();
        for (ItemStack there : this.cargo) {
            if (stack.isEmpty()) {
                break;
            }
            if (ItemStack.isSameItemSameComponents(there, stack)) {
                int move = Math.min(stack.getCount(), there.getMaxStackSize() - there.getCount());
                if (move > 0) {
                    there.grow(move);
                    stack.shrink(move);
                }
            }
        }
        while (!stack.isEmpty() && this.cargo.size() < maxStacks) {
            this.cargo.add(stack.split(Math.min(stack.getCount(), stack.getMaxStackSize())));
        }
        return before - stack.getCount();
    }
}
