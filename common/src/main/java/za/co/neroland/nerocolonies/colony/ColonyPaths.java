package za.co.neroland.nerocolonies.colony;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.data.SavedDataCompat;
import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.data.LenientCodecs;
import za.co.neroland.nerolandcore.data.SavedDataRecovery;

/**
 * The colony's path network as a side store (the {@link Colony} record takes no more fields): which
 * finished buildings already have a route planned to the beacon, the ground cells still waiting to be
 * laid, and the trodden cells that will be paved once the colony is Thriving. See {@link PathWork}. Since
 * 1.0.0 it also keeps the path cells already laid and the lights the Lamplighter has set beside them
 * ({@link PathLighting}); both lists are capped and load empty from an older save.
 *
 * <p>Positions are stored as packed {@code BlockPos} longs of the ground block a path replaces.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> nothing player-shaped. Every position here is ground inside the colony's
 * own claim that the colony itself plans to change; nobody's movements are recorded.
 */
public final class ColonyPaths extends SavedData {

    public static final String NAME = NeroColoniesCommon.MOD_ID + ":paths";

    public static final Identifier ID = Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "paths");

    public static final SavedDataType<ColonyPaths> TYPE =
            SavedDataCompat.type(ID, ColonyPaths::new, codec());

    /** Most cells a colony may have waiting to be laid. */
    public static final int MAX_PENDING = 4096;

    /** Most laid trodden cells remembered for paving. */
    public static final int MAX_TRODDEN = 4096;

    /** Most laid path cells remembered for the Lamplighter. */
    public static final int MAX_LAID = 4096;

    /** Most path lights remembered. */
    public static final int MAX_LIT = 1024;

    /** Most routed (or unreachable) building corners remembered. */
    public static final int MAX_ROUTED = ColonyConstruction.MAX_STRUCTURES;

    private final Map<UUID, Network> byColony = new LinkedHashMap<>();

    public ColonyPaths() {
    }

    public static ColonyPaths get(MinecraftServer server) {
        return SavedDataRecovery.get(server.overworld(), TYPE, ColonyPaths::new, NAME);
    }

    /** The colony's network, created on first use. */
    public Network network(UUID colonyId) {
        return this.byColony.computeIfAbsent(colonyId, key -> new Network());
    }

    /** The colony's network if any, without creating one. */
    @Nullable
    public Network peek(@Nullable UUID colonyId) {
        return colonyId == null ? null : this.byColony.get(colonyId);
    }

    public void forget(UUID colonyId) {
        if (this.byColony.remove(colonyId) != null) {
            setDirty();
        }
    }

    public int retainOnly(Set<UUID> liveColonies) {
        int before = this.byColony.size();
        this.byColony.keySet().removeIf(id -> !liveColonies.contains(id));
        int dropped = before - this.byColony.size();
        if (dropped > 0) {
            setDirty();
        }
        return dropped;
    }

    public void touch() {
        setDirty();
    }

    // --- one colony ------------------------------------------------------------

    public static final class Network {

        /** Corners of finished buildings that have their route planned. */
        private final Set<Long> routed = new LinkedHashSet<>();
        /** Corners of finished buildings no route could be found for, retried when the colony builds more. */
        private final Set<Long> unreachable = new LinkedHashSet<>();
        /** Ground cells waiting to be laid, in route order. */
        private final List<Long> pending = new ArrayList<>();
        /** Laid trodden cells, kept to be paved later. */
        private final List<Long> trodden = new ArrayList<>();
        /** Path cells the colony has laid (trodden or paved), for the Lamplighter (since 1.0.0). */
        private final List<Long> laid = new ArrayList<>();
        /** Ground cells beside the paths where a light stands (since 1.0.0). */
        private final List<Long> lit = new ArrayList<>();
        /** How many buildings the colony had when {@link #unreachable} was last cleared. */
        private int seenStructures;

        public boolean isRouted(long origin) {
            return this.routed.contains(origin) || this.unreachable.contains(origin);
        }

        public void markRouted(long origin) {
            if (this.routed.size() < MAX_ROUTED) {
                this.routed.add(origin);
            }
            this.unreachable.remove(origin);
        }

        public void markUnreachable(long origin) {
            if (this.unreachable.size() < MAX_ROUTED) {
                this.unreachable.add(origin);
            }
        }

        /**
         * Forgets marks for building corners that no longer stand (moved by an upgrade, or gone).
         *
         * @return whether anything changed
         */
        public boolean retainOrigins(Set<Long> standing) {
            boolean routedChanged = this.routed.retainAll(standing);
            boolean unreachableChanged = this.unreachable.retainAll(standing);
            return routedChanged || unreachableChanged;
        }

        /**
         * When the colony's building count has changed since the last call, unreachable buildings are
         * tried again (a new building can open a way, or a moved one free it).
         *
         * @return whether anything changed
         */
        public boolean noteStructureCount(int count) {
            if (count == this.seenStructures) {
                return false;
            }
            this.seenStructures = count;
            this.unreachable.clear();
            return true;
        }

        /** Tries every unreachable building again; returns whether there was one. */
        public boolean retryUnreachable() {
            boolean any = !this.unreachable.isEmpty();
            this.unreachable.clear();
            return any;
        }

        /** The cells waiting to be laid (live list; mutate through {@link PathWork} only). */
        public List<Long> pending() {
            return this.pending;
        }

        /** The laid trodden cells waiting to be paved (live list). */
        public List<Long> trodden() {
            return this.trodden;
        }

        /** Room left in the pending list. */
        public int pendingRoom() {
            return Math.max(0, MAX_PENDING - this.pending.size());
        }

        /** Appends a cell to the pending list if there is room and it is not already there. */
        public boolean addPending(long cell) {
            if (this.pending.size() >= MAX_PENDING || this.pending.contains(cell)) {
                return false;
            }
            this.pending.add(cell);
            return true;
        }

        /** Remembers a laid trodden cell for paving later, if there is room. */
        public void addTrodden(long cell) {
            if (this.trodden.size() < MAX_TRODDEN && !this.trodden.contains(cell)) {
                this.trodden.add(cell);
            }
        }

        /** The path cells the colony has laid (live list; the Lamplighter walks them). */
        public List<Long> laid() {
            return this.laid;
        }

        /** Remembers a laid path cell for the Lamplighter, if there is room. */
        public void addLaid(long cell) {
            if (this.laid.size() < MAX_LAID && !this.laid.contains(cell)) {
                this.laid.add(cell);
            }
        }

        /** The ground cells where a path light stands (live list). */
        public List<Long> lit() {
            return this.lit;
        }

        /** Remembers a path light, if there is room. */
        public boolean addLit(long cell) {
            if (this.lit.size() >= MAX_LIT || this.lit.contains(cell)) {
                return false;
            }
            this.lit.add(cell);
            return true;
        }

        /** Whether there is nothing worth saving. */
        public boolean isEmpty() {
            return this.routed.isEmpty() && this.unreachable.isEmpty() && this.pending.isEmpty()
                    && this.trodden.isEmpty() && this.laid.isEmpty() && this.lit.isEmpty()
                    && this.seenStructures == 0;
        }

        /** This network as a saved row. Package-private for the codec test. */
        Row toRow(UUID colonyId) {
            return new Row(colonyId, List.copyOf(this.routed), List.copyOf(this.unreachable),
                    List.copyOf(this.pending), List.copyOf(this.trodden), this.seenStructures,
                    List.copyOf(this.laid), List.copyOf(this.lit));
        }

        /** A network from a saved row, with every list capped and de-duplicated. Package-private for the test. */
        static Network fromRow(Row row) {
            Network network = new Network();
            for (Long origin : row.routed()) {
                if (origin != null && network.routed.size() < MAX_ROUTED) {
                    network.routed.add(origin);
                }
            }
            for (Long origin : row.unreachable()) {
                if (origin != null && network.unreachable.size() < MAX_ROUTED) {
                    network.unreachable.add(origin);
                }
            }
            Set<Long> seen = new HashSet<>();
            for (Long cell : row.pending()) {
                if (cell != null && network.pending.size() < MAX_PENDING && seen.add(cell)) {
                    network.pending.add(cell);
                }
            }
            seen.clear();
            for (Long cell : row.trodden()) {
                if (cell != null && network.trodden.size() < MAX_TRODDEN && seen.add(cell)) {
                    network.trodden.add(cell);
                }
            }
            seen.clear();
            for (Long cell : row.laid()) {
                if (cell != null && network.laid.size() < MAX_LAID && seen.add(cell)) {
                    network.laid.add(cell);
                }
            }
            seen.clear();
            for (Long cell : row.lit()) {
                if (cell != null && network.lit.size() < MAX_LIT && seen.add(cell)) {
                    network.lit.add(cell);
                }
            }
            network.seenStructures = Math.max(0, row.seenStructures());
            return network;
        }
    }

    // --- persistence -----------------------------------------------------------

    /** One colony's network as saved. Package-private for the codec test. */
    record Row(UUID colony, List<Long> routed, List<Long> unreachable, List<Long> pending, List<Long> trodden,
            int seenStructures, List<Long> laid, List<Long> lit) {

        /** A row without the 1.0.0 lists (the shape every older save has). */
        Row(UUID colony, List<Long> routed, List<Long> unreachable, List<Long> pending, List<Long> trodden,
                int seenStructures) {
            this(colony, routed, unreachable, pending, trodden, seenStructures, List.of(), List.of());
        }

        static final Codec<Row> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Colony.UUID_CODEC.fieldOf("colony").forGetter(Row::colony),
                Codec.LONG.listOf().optionalFieldOf("routed", List.of()).forGetter(Row::routed),
                Codec.LONG.listOf().optionalFieldOf("unreachable", List.of()).forGetter(Row::unreachable),
                Codec.LONG.listOf().optionalFieldOf("pending", List.of()).forGetter(Row::pending),
                Codec.LONG.listOf().optionalFieldOf("trodden", List.of()).forGetter(Row::trodden),
                Codec.INT.optionalFieldOf("seen_structures", 0).forGetter(Row::seenStructures),
                Codec.LONG.listOf().optionalFieldOf("laid", List.of()).forGetter(Row::laid),
                Codec.LONG.listOf().optionalFieldOf("lit", List.of()).forGetter(Row::lit)
        ).apply(instance, Row::new));
    }

    private static Codec<ColonyPaths> codec() {
        return RecordCodecBuilder.create(instance -> instance.group(
                LenientCodecs.list(Row.CODEC, "colony paths").optionalFieldOf("colonies", List.of())
                        .forGetter(ColonyPaths::rows)
        ).apply(instance, ColonyPaths::fromRows));
    }

    private List<Row> rows() {
        List<Row> out = new ArrayList<>(this.byColony.size());
        this.byColony.forEach((id, network) -> {
            if (!network.isEmpty()) {
                out.add(network.toRow(id));
            }
        });
        return out;
    }

    private static ColonyPaths fromRows(List<Row> rows) {
        ColonyPaths store = new ColonyPaths();
        for (Row row : rows) {
            store.byColony.put(row.colony(), Network.fromRow(row));
        }
        return store;
    }
}
