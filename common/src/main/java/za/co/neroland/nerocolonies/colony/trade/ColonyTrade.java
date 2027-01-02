package za.co.neroland.nerocolonies.colony.trade;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.data.SavedDataCompat;
import za.co.neroland.nerolandcore.data.SavedDataRecovery;
import za.co.neroland.nerolandcore.freight.FreightHold;
import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.data.LenientCodecs;

/**
 * Sister colonies, trade lanes, dock goods and expeditions (since 1.10.0): a side store keyed by colony id, so
 * the {@link Colony} record does not grow. Also holds what the caravans carry.
 *
 * <p>Forgotten with its colony by {@link TradeCycle#forget}, which first sees to the goods.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> no player data: colony ids, item ids and stacks, prices, times, a dock's
 * position and the trades and generated names of Nerans who are away. Who asked for a link is never kept.
 */
public final class ColonyTrade extends SavedData {

    public static final String NAME = NeroColoniesCommon.MOD_ID + ":trade";

    public static final Identifier ID = Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "trade");

    /** Most sister colonies, and most open requests, of one colony. */
    public static final int MAX_LINKS = 16;

    private static final Codec<ResourceKey<Level>> DIMENSION = ResourceKey.codec(Registries.DIMENSION);

    /** Where a colony's dock stands, remembered while its chunk is not loaded. */
    public record Dock(ResourceKey<Level> dimension, BlockPos pos, Direction facing, int level) {
        static final Codec<Dock> CODEC = RecordCodecBuilder.create(in -> in.group(
                DIMENSION.fieldOf("dimension").forGetter(Dock::dimension),
                BlockPos.CODEC.fieldOf("pos").forGetter(Dock::pos),
                Direction.CODEC.fieldOf("facing").forGetter(Dock::facing),
                Codec.INT.optionalFieldOf("level", 1).forGetter(Dock::level)
        ).apply(in, Dock::new));
    }

    /** Everything about trade of one colony. */
    public static final class Account {

        static final Codec<Account> CODEC = RecordCodecBuilder.create(in -> in.group(
                Colony.UUID_CODEC.fieldOf("colony").forGetter(Account::colony),
                LenientCodecs.list(Colony.UUID_CODEC, "sister colony").optionalFieldOf("sisters", List.of())
                        .forGetter(a -> List.copyOf(a.sisters)),
                LenientCodecs.list(Colony.UUID_CODEC, "link request").optionalFieldOf("asked", List.of())
                        .forGetter(a -> List.copyOf(a.asked)),
                LenientCodecs.list(TradeLane.CODEC, "trade lane").optionalFieldOf("lanes", List.of())
                        .forGetter(a -> a.lanes),
                LenientCodecs.list(Parcel.CODEC, "dock parcel").optionalFieldOf("parcels", List.of())
                        .forGetter(a -> a.parcels),
                LenientCodecs.list(Expedition.CODEC, "expedition").optionalFieldOf("expeditions", List.of())
                        .forGetter(a -> a.expeditions),
                Dock.CODEC.optionalFieldOf("dock").forGetter(a -> Optional.ofNullable(a.dock)),
                Codec.LONG.optionalFieldOf("sent", 0L).forGetter(a -> a.sent),
                Codec.LONG.optionalFieldOf("received", 0L).forGetter(a -> a.received),
                Codec.INT.optionalFieldOf("trips", 0).forGetter(a -> a.trips)
        ).apply(in, Account::new));

        private final UUID colony;
        final Set<UUID> sisters;
        /** Colonies this one has asked to become its sister. */
        final Set<UUID> asked;
        final List<TradeLane> lanes;
        final List<Parcel> parcels;
        final List<Expedition> expeditions;
        @Nullable
        Dock dock;
        long sent;
        long received;
        int trips;

        Account(UUID colony) {
            this(colony, List.of(), List.of(), List.of(), List.of(), List.of(), Optional.empty(), 0L, 0L, 0);
        }

        private Account(UUID colony, List<UUID> sisters, List<UUID> asked, List<TradeLane> lanes,
                List<Parcel> parcels, List<Expedition> expeditions, Optional<Dock> dock, long sent, long received,
                int trips) {
            this.colony = colony;
            this.sisters = new LinkedHashSet<>(sisters);
            this.asked = new LinkedHashSet<>(asked);
            this.lanes = new ArrayList<>(lanes);
            this.parcels = new ArrayList<>(parcels);
            this.expeditions = new ArrayList<>(expeditions);
            this.dock = dock.orElse(null);
            this.sent = sent;
            this.received = received;
            this.trips = trips;
        }

        public UUID colony() {
            return this.colony;
        }

        public Set<UUID> sisters() {
            return Set.copyOf(this.sisters);
        }

        public Set<UUID> asked() {
            return Set.copyOf(this.asked);
        }

        public List<TradeLane> lanes() {
            return List.copyOf(this.lanes);
        }

        public List<Expedition> expeditions() {
            return List.copyOf(this.expeditions);
        }

        @Nullable
        public Dock dock() {
            return this.dock;
        }

        /** Items sent and delivered since the colony began to trade. */
        public long sent() {
            return this.sent;
        }

        public long received() {
            return this.received;
        }

        /** Expeditions that came home. */
        public int trips() {
            return this.trips;
        }

        /** Items lying on the dock that arrived. */
        public int waiting() {
            return this.parcels.stream().mapToInt(Parcel::items).sum();
        }

        /** Credits owed for goods on the dock. */
        public long owed() {
            return this.parcels.stream().mapToLong(Parcel::price).sum();
        }

        @Nullable
        public TradeLane lane(long id) {
            for (TradeLane lane : this.lanes) {
                if (lane.id() == id) {
                    return lane;
                }
            }
            return null;
        }

        /** Nerans who are away on expeditions. */
        public int away() {
            return this.expeditions.stream().mapToInt(trip -> trip.party().size()).sum();
        }
    }

    private long next;
    private final Map<UUID, Account> accounts = new LinkedHashMap<>();
    final List<Load> loads;
    private final FreightHold caravans;

    public ColonyTrade() {
        this(1L, List.of(), List.of(), Optional.empty());
    }

    private ColonyTrade(long next, List<Account> accounts, List<Load> loads, Optional<FreightHold> caravans) {
        this.next = Math.max(1L, next);
        for (Account account : accounts) {
            this.accounts.put(account.colony(), account);
        }
        this.loads = new ArrayList<>(loads);
        this.caravans = caravans.orElseGet(FreightHold::new);
        this.caravans.onChange(this::setDirty);
    }

    public static ColonyTrade get(MinecraftServer server) {
        return SavedDataRecovery.get(server.overworld(), Types.TYPE, ColonyTrade::new, NAME);
    }

    /** The clock of everything here: the overworld's, so every dimension agrees. */
    public static long now(MinecraftServer server) {
        return server.overworld().getGameTime();
    }

    long nextId() {
        setDirty();
        return this.next++;
    }

    /** A colony's trade, made on first use. */
    public Account account(UUID colony) {
        return this.accounts.computeIfAbsent(colony, Account::new);
    }

    /** A colony's trade, or null when it has never traded. */
    @Nullable
    public Account peek(@Nullable UUID colony) {
        return colony == null ? null : this.accounts.get(colony);
    }

    /** Shipments between a carrier's hands, oldest first. */
    public List<Load> loads() {
        return List.copyOf(this.loads);
    }

    FreightHold caravans() {
        return this.caravans;
    }

    List<Account> accounts() {
        return List.copyOf(this.accounts.values());
    }

    /** Drops a colony's account. The goods in it are the caller's business. */
    @Nullable
    Account remove(UUID colony) {
        Account gone = this.accounts.remove(colony);
        for (Account account : this.accounts.values()) {
            account.sisters.remove(colony);
            account.asked.remove(colony);
        }
        setDirty();
        return gone;
    }

    /** Rewrites Core's backup of this store, so an erased colony does not survive in the backup file. */
    public static void backupNow(MinecraftServer server) {
        SavedDataRecovery.backupNow(server.overworld(), Types.TYPE, get(server), NAME);
    }

    /** Nested, so the parts of an account can be used before (and in tests without) the store itself. */
    private static final class Types {
        static final Codec<ColonyTrade> CODEC = RecordCodecBuilder.create(in -> in.group(
                Codec.LONG.optionalFieldOf("next", 1L).forGetter(store -> store.next),
                LenientCodecs.list(Account.CODEC, "trade account").optionalFieldOf("colonies", List.of())
                        .forGetter(store -> List.copyOf(store.accounts.values())),
                LenientCodecs.list(Load.CODEC, "trade load").optionalFieldOf("loads", List.of())
                        .forGetter(store -> store.loads),
                FreightHold.CODEC.optionalFieldOf("caravans").forGetter(store -> Optional.of(store.caravans))
        ).apply(in, ColonyTrade::new));

        static final SavedDataType<ColonyTrade> TYPE = SavedDataCompat.type(ID, ColonyTrade::new, CODEC);
    }
}
