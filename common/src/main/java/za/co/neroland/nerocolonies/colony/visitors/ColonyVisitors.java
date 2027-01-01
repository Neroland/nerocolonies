package za.co.neroland.nerocolonies.colony.visitors;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.data.SavedDataCompat;
import za.co.neroland.nerolandcore.data.SavedDataRecovery;
import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.data.LenientCodecs;

/**
 * The visitors of every colony (since 2.0.0): a side store keyed by colony id, with the colony's fame, who stays at
 * the Inn and the takings as sums. No player is in it, and nobody's position.
 */
public final class ColonyVisitors extends SavedData {

    public static final String NAME = NeroColoniesCommon.MOD_ID + ":visitors";
    public static final Identifier ID = Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "visitors");

    /** What one colony has to do with visitors. */
    public static final class Account {

        static final Codec<Account> CODEC = RecordCodecBuilder.create(in -> in.group(
                Colony.UUID_CODEC.fieldOf("colony").forGetter(a -> a.colony),
                Codec.INT.optionalFieldOf("fame", 0).forGetter(a -> a.fame),
                Codec.STRING.optionalFieldOf("policy", "").forGetter(a -> a.policy.id()),
                Codec.LONG.optionalFieldOf("next", 0L).forGetter(a -> a.nextArrival),
                Codec.INT.optionalFieldOf("till", 0).forGetter(a -> a.till),
                Codec.LONG.optionalFieldOf("day", -1L).forGetter(a -> a.day),
                Codec.INT.optionalFieldOf("today", 0).forGetter(a -> a.today),
                Codec.LONG.optionalFieldOf("payments", 0L).forGetter(a -> a.payments),
                Codec.LONG.optionalFieldOf("coins", 0L).forGetter(a -> a.coins),
                Codec.LONG.optionalFieldOf("parcels", 0L).forGetter(a -> a.parcels),
                Codec.INT.optionalFieldOf("came", 0).forGetter(a -> a.came),
                Codec.INT.optionalFieldOf("stayed", 0).forGetter(a -> a.stayed),
                LenientCodecs.list(Guest.CODEC, "guest").optionalFieldOf("guests", List.of())
                        .forGetter(a -> a.guests)
        ).apply(in, Account::new));

        final UUID colony;
        int fame;
        InnPolicy policy;
        long nextArrival;
        /** Coins visitors left that nobody has been paid yet. */
        int till;
        /** The day the budget is for, and what has been taken on it. */
        long day;
        int today;
        /** Counts payouts, so that each has a key of its own. */
        long payments;
        long coins;
        long parcels;
        int came;
        int stayed;
        final List<Guest> guests;

        Account(UUID colony) {
            this(colony, 0, "", 0L, 0, -1L, 0, 0L, 0L, 0L, 0, 0, List.of());
        }

        private Account(UUID colony, int fame, String policy, long nextArrival, int till, long day, int today,
                long payments, long coins, long parcels, int came, int stayed, List<Guest> guests) {
            this.colony = colony;
            this.fame = Math.clamp(fame, 0, VisitorRules.MAX_FAME);
            InnPolicy known = InnPolicy.byId(policy);
            this.policy = known == null ? InnPolicy.ASK : known;
            this.nextArrival = nextArrival;
            this.till = Math.clamp(till, 0, VisitorRules.MAX_TILL);
            this.day = day;
            this.today = today;
            this.payments = payments;
            this.coins = coins;
            this.parcels = parcels;
            this.came = came;
            this.stayed = stayed;
            this.guests = new ArrayList<>(guests);
        }

        public int fame() {
            return this.fame;
        }

        public InnPolicy policy() {
            return this.policy;
        }

        public int till() {
            return this.till;
        }

        /** Coins visitors have paid so far. */
        public long coins() {
            return this.coins;
        }

        /** Parcels of goods visitors have left so far. */
        public long parcels() {
            return this.parcels;
        }

        /** How many visitors have come so far. */
        public int came() {
            return this.came;
        }

        /** How many of them stayed for good. */
        public int stayed() {
            return this.stayed;
        }

        public List<Guest> guests() {
            return List.copyOf(this.guests);
        }

        @Nullable
        Guest guest(UUID id) {
            for (Guest guest : this.guests) {
                if (guest.id.equals(id)) {
                    return guest;
                }
            }
            return null;
        }

        /** What visitors may still leave on this day. */
        int left(long now, int budget) {
            return now / VisitorRules.DAY == this.day ? Math.max(0, budget - this.today) : budget;
        }

        /** Puts coins in the till, within the day's budget. */
        void earn(int coins, long now) {
            long when = now / VisitorRules.DAY;
            if (when != this.day) {
                this.day = when;
                this.today = 0;
            }
            this.today += coins;
            this.till = Math.min(VisitorRules.MAX_TILL, this.till + coins);
        }
    }

    private final Map<UUID, Account> accounts = new LinkedHashMap<>();

    public ColonyVisitors() {
    }

    private ColonyVisitors(List<Account> accounts) {
        accounts.forEach(account -> this.accounts.put(account.colony, account));
    }

    public static ColonyVisitors get(MinecraftServer server) {
        return SavedDataRecovery.get(server.overworld(), Types.TYPE, ColonyVisitors::new, NAME);
    }

    /** A colony's account, or null when no visitor ever came. */
    @Nullable
    public Account peek(@Nullable UUID colony) {
        return colony == null ? null : this.accounts.get(colony);
    }

    Account account(UUID colony) {
        return this.accounts.computeIfAbsent(colony, Account::new);
    }

    void remove(UUID colony) {
        if (this.accounts.remove(colony) != null) {
            setDirty();
        }
    }

    /** Rewrites Core's backup of this store, so an erased colony does not survive in the backup file. */
    public static void backupNow(MinecraftServer server) {
        SavedDataRecovery.backupNow(server.overworld(), Types.TYPE, get(server), NAME);
    }

    /** Nested, so the parts can be used in tests without the store itself. */
    private static final class Types {
        static final Codec<ColonyVisitors> CODEC = RecordCodecBuilder.create(in -> in.group(
                LenientCodecs.list(Account.CODEC, "inn").optionalFieldOf("colonies", List.of())
                        .forGetter(store -> List.copyOf(store.accounts.values()))
        ).apply(in, ColonyVisitors::new));

        static final SavedDataType<ColonyVisitors> TYPE = SavedDataCompat.type(ID, ColonyVisitors::new, CODEC);
    }
}
