package za.co.neroland.nerocolonies.colony.orders;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.GlobalPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.data.SavedDataCompat;
import za.co.neroland.nerolandcore.data.SavedDataRecovery;
import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.data.LenientCodecs;

/**
 * What colonies have been asked to make, and the goods waiting for pickup (since 2.0.0): a side store keyed by
 * colony id, so the {@link Colony} record does not grow. Steps under way are not here: their goods are in a
 * Neran's hands, which are saved with the Neran, and the plan is worked out again from what is there.
 *
 * <p>Forgotten with its colony by {@link OrderCycle#forget}.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> no player data: colony ids, item ids and stacks, counts and where the colony's
 * Pickup Counters stand. Who placed an order or collected it is never kept.
 */
public final class ColonyOrders extends SavedData {

    public static final String NAME = NeroColoniesCommon.MOD_ID + ":orders";

    public static final Identifier ID = Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "orders");

    /** Stacks the counters of a colony hold together. At this many, one-off orders wait. */
    public static final int COUNTER_STACKS = 27;

    /** Most counters a colony knows of. */
    public static final int MAX_COUNTERS = 8;

    /** Everything about the orders of one colony. */
    public static final class Account {

        static final Codec<Account> CODEC = RecordCodecBuilder.create(in -> in.group(
                Colony.UUID_CODEC.fieldOf("colony").forGetter(Account::colony),
                LenientCodecs.list(Order.CODEC, "order").optionalFieldOf("orders", List.of())
                        .forGetter(a -> a.orders),
                LenientCodecs.list(() -> ItemStack.CODEC, "goods at the counter").optionalFieldOf("goods", List.of())
                        .forGetter(a -> a.goods),
                LenientCodecs.list(GlobalPos.CODEC, "pickup counter").optionalFieldOf("counters", List.of())
                        .forGetter(a -> a.counters),
                Codec.INT.optionalFieldOf("filled", 0).forGetter(a -> a.filled)
        ).apply(in, Account::new));

        private final UUID colony;
        final List<Order> orders;
        final List<ItemStack> goods;
        final List<GlobalPos> counters;
        int filled;

        Account(UUID colony) {
            this(colony, List.of(), List.of(), List.of(), 0);
        }

        private Account(UUID colony, List<Order> orders, List<ItemStack> goods, List<GlobalPos> counters,
                int filled) {
            this.colony = colony;
            this.orders = new ArrayList<>(orders);
            this.goods = new ArrayList<>(goods);
            this.counters = new ArrayList<>(counters);
            this.filled = Math.max(0, filled);
        }

        public UUID colony() {
            return this.colony;
        }

        /** The orders, the one served first in front. */
        public List<Order> orders() {
            return List.copyOf(this.orders);
        }

        @Nullable
        public Order order(long id) {
            return this.orders.stream().filter(order -> order.id() == id).findFirst().orElse(null);
        }

        /** Copies of the goods waiting for pickup. */
        public List<ItemStack> goods() {
            return this.goods.stream().map(ItemStack::copy).toList();
        }

        public int waiting() {
            return this.goods.stream().mapToInt(ItemStack::getCount).sum();
        }

        /** Where the counters are. */
        public List<GlobalPos> counterPlaces() {
            return List.copyOf(this.counters);
        }

        public boolean hasCounter() {
            return !this.counters.isEmpty();
        }

        /** Whether the counters have no room for another order. */
        public boolean full() {
            return hasCounter() && this.goods.size() >= COUNTER_STACKS;
        }

        /** One-off orders finished since the colony began. */
        public int filled() {
            return this.filled;
        }

        void replace(Order order) {
            this.orders.replaceAll(old -> old.id() == order.id() ? order : old);
        }

        /** Puts goods on the counter, together with what is alike. Nothing is ever turned away here. */
        void lay(ItemStack stack) {
            for (ItemStack there : this.goods) {
                if (stack.isEmpty()) {
                    return;
                }
                if (ItemStack.isSameItemSameComponents(there, stack)) {
                    int move = Math.min(stack.getCount(), there.getMaxStackSize() - there.getCount());
                    if (move > 0) {
                        there.grow(move);
                        stack.shrink(move);
                    }
                }
            }
            if (!stack.isEmpty()) {
                this.goods.add(stack.copy());
                stack.setCount(0);
            }
        }
    }

    private long next;
    private final Map<UUID, Account> accounts = new LinkedHashMap<>();

    public ColonyOrders() {
        this(1L, List.of());
    }

    private ColonyOrders(long next, List<Account> accounts) {
        this.next = Math.max(1L, next);
        for (Account account : accounts) {
            this.accounts.put(account.colony(), account);
        }
    }

    public static ColonyOrders get(MinecraftServer server) {
        return SavedDataRecovery.get(server.overworld(), Types.TYPE, ColonyOrders::new, NAME);
    }

    long nextId() {
        setDirty();
        return this.next++;
    }

    /** A colony's orders, made on first use. */
    Account account(UUID colony) {
        return this.accounts.computeIfAbsent(colony, Account::new);
    }

    /** A colony's orders, or null when it never had any. */
    @Nullable
    public Account peek(@Nullable UUID colony) {
        return colony == null ? null : this.accounts.get(colony);
    }

    /** Drops a colony's account. The goods in it are the caller's business. */
    void remove(UUID colony) {
        if (this.accounts.remove(colony) != null) {
            setDirty();
        }
    }

    /** Rewrites Core's backup of this store, so an erased colony does not survive in the backup file. */
    public static void backupNow(MinecraftServer server) {
        SavedDataRecovery.backupNow(server.overworld(), Types.TYPE, get(server), NAME);
    }

    /** Nested, so the parts of an account can be used before (and in tests without) the store itself. */
    private static final class Types {
        static final Codec<ColonyOrders> CODEC = RecordCodecBuilder.create(in -> in.group(
                Codec.LONG.optionalFieldOf("next", 1L).forGetter(store -> store.next),
                LenientCodecs.list(Account.CODEC, "order account").optionalFieldOf("colonies", List.of())
                        .forGetter(store -> List.copyOf(store.accounts.values()))
        ).apply(in, ColonyOrders::new));

        static final SavedDataType<ColonyOrders> TYPE = SavedDataCompat.type(ID, ColonyOrders::new, CODEC);
    }
}
