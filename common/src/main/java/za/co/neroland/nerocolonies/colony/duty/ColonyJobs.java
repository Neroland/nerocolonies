package za.co.neroland.nerocolonies.colony.duty;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
 * What a colony's jobs must remember over a restart (since 1.15.0): a side store keyed by colony id, so the
 * {@link Colony} record does not grow. Forgotten with its colony by {@link Duties#forget}.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> no player data. It keeps a faction id, counts and numbers of the day, and which
 * jobs are switched off. Who chose, delivered or handed in anything is never kept.
 */
public final class ColonyJobs extends SavedData {

    public static final String NAME = NeroColoniesCommon.MOD_ID + ":jobs";

    public static final Identifier ID = Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "jobs");

    /** One colony's jobs. */
    public static final class Account {

        static final Codec<Account> CODEC = RecordCodecBuilder.create(in -> in.group(
                Colony.UUID_CODEC.fieldOf("colony").forGetter(Account::colony),
                Identifier.CODEC.optionalFieldOf("faction").forGetter(a -> Optional.ofNullable(a.faction)),
                Codec.LONG.optionalFieldOf("day", -1L).forGetter(a -> a.day),
                Codec.INT.optionalFieldOf("delivered", 0).forGetter(a -> a.delivered),
                LenientCodecs.list(Codec.INT, "notice").optionalFieldOf("notices", List.of()).forGetter(a -> a.done),
                LenientCodecs.list(Codec.STRING, "job").optionalFieldOf("off", List.of()).forGetter(a -> a.off),
                Codec.LONG.optionalFieldOf("next_trip", 0L).forGetter(a -> a.nextTrip)
        ).apply(in, Account::new));

        private final UUID colony;
        @Nullable
        Identifier faction;
        long day;
        int delivered;
        final List<Integer> done;
        final List<String> off;
        long nextTrip;

        Account(UUID colony) {
            this(colony, Optional.empty(), -1L, 0, List.of(), List.of(), 0L);
        }

        private Account(UUID colony, Optional<Identifier> faction, long day, int delivered, List<Integer> done,
                List<String> off, long nextTrip) {
            this.colony = colony;
            this.faction = faction.orElse(null);
            this.day = day;
            this.delivered = Math.max(0, delivered);
            this.done = new ArrayList<>(done);
            this.off = new ArrayList<>(off);
            this.nextTrip = nextTrip;
        }

        public UUID colony() {
            return this.colony;
        }

        /** The faction the deliveries go to, or null while the owner has chosen none. */
        @Nullable
        public Identifier faction() {
            return this.faction;
        }

        public int delivered() {
            return this.delivered;
        }

        public boolean isOff(Duty duty) {
            return this.off.contains(duty.id());
        }

        /** Starts a new day when {@code today} is one. */
        boolean turn(long today) {
            if (this.day == today) {
                return false;
            }
            this.day = today;
            this.delivered = 0;
            this.done.clear();
            return true;
        }
    }

    private final Map<UUID, Account> accounts = new LinkedHashMap<>();

    public ColonyJobs() {
        this(List.of());
    }

    private ColonyJobs(List<Account> accounts) {
        for (Account account : accounts) {
            this.accounts.put(account.colony(), account);
        }
    }

    public static ColonyJobs get(MinecraftServer server) {
        return SavedDataRecovery.get(server.overworld(), Types.TYPE, ColonyJobs::new, NAME);
    }

    /** A colony's jobs, made on first use. Call {@code setDirty} after a change. */
    Account account(UUID colony) {
        return this.accounts.computeIfAbsent(colony, Account::new);
    }

    /** A colony's jobs, or null when nothing was ever kept for it. */
    @Nullable
    public Account peek(UUID colony) {
        return this.accounts.get(colony);
    }

    /** The account with the counts of today. */
    Account today(MinecraftServer server, UUID colony) {
        Account account = account(colony);
        if (account.turn(day(server))) {
            setDirty();
        }
        return account;
    }

    /** The world's day number. It follows the age of the world, so sleeping or setting the clock changes nothing. */
    static long day(MinecraftServer server) {
        return server.overworld().getGameTime() / 24_000L;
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

    /** Nested, so an account can be used in tests without the store itself. */
    private static final class Types {
        static final Codec<ColonyJobs> CODEC = RecordCodecBuilder.create(in -> in.group(
                LenientCodecs.list(Account.CODEC, "job account").optionalFieldOf("colonies", List.of())
                        .forGetter(store -> List.copyOf(store.accounts.values()))
        ).apply(in, ColonyJobs::new));

        static final SavedDataType<ColonyJobs> TYPE = SavedDataCompat.type(ID, ColonyJobs::new, CODEC);
    }
}
