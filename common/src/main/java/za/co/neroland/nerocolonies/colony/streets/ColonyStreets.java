package za.co.neroland.nerocolonies.colony.streets;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.data.SavedDataCompat;
import za.co.neroland.nerolandcore.data.SavedDataRecovery;
import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.Paths;
import za.co.neroland.nerocolonies.data.LenientCodecs;

/**
 * A colony's streets, bridges and tram line (since 2.0.0): a side store keyed by colony id, so the
 * {@link Colony} record does not grow. Forgotten with its colony by {@link Streets#forget}.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> no player data. Block positions inside the claim and what stands there. Who drew
 * a street, placed a stop or rode the tram is never kept.
 */
public final class ColonyStreets extends SavedData {

    public static final String NAME = NeroColoniesCommon.MOD_ID + ":streets";

    public static final Identifier ID = Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "streets");

    static final int MAX_MIDDLES = 2048;
    static final int MAX_QUEUE = 4096;
    static final int MAX_BUILT = 12288;
    public static final int MAX_STOPS = 12;
    static final int MAX_LINE = 1024;

    /** One cell in the middle of a street: the level it should have, and the level it has. */
    static final class Middle {
        static final Codec<Middle> CODEC = RecordCodecBuilder.create(in -> in.group(
                Codec.LONG.fieldOf("pos").forGetter(m -> m.pos),
                Codec.INT.optionalFieldOf("want", 0).forGetter(m -> m.want),
                Codec.INT.optionalFieldOf("done", 0).forGetter(m -> m.done),
                Codec.BOOL.optionalFieldOf("drawn", false).forGetter(m -> m.drawn)
        ).apply(in, Middle::new));

        final long pos;
        int want;
        int done;
        boolean drawn;

        Middle(long pos, int want, int done, boolean drawn) {
            this.pos = pos;
            this.want = want;
            this.done = done;
            this.drawn = drawn;
        }

        long column() {
            return Paths.pack(BlockPos.getX(this.pos), BlockPos.getZ(this.pos));
        }
    }

    /** One colony's streets. */
    public static final class Account {

        static final Codec<Account> CODEC = RecordCodecBuilder.create(in -> in.group(
                Colony.UUID_CODEC.fieldOf("colony").forGetter(Account::colony),
                LenientCodecs.list(Middle.CODEC, "street cell").optionalFieldOf("middles", List.of())
                        .forGetter(a -> List.copyOf(a.middles.values())),
                LenientCodecs.list(Piece.CODEC, "street block").optionalFieldOf("queue", List.of())
                        .forGetter(a -> a.queue),
                LenientCodecs.list(Piece.CODEC, "street block").optionalFieldOf("built", List.of())
                        .forGetter(a -> List.copyOf(a.built.values())),
                LenientCodecs.list(Codec.LONG, "tram stop").optionalFieldOf("stops", List.of())
                        .forGetter(a -> a.stops),
                LenientCodecs.list(Piece.CODEC, "tram track").optionalFieldOf("line", List.of())
                        .forGetter(a -> a.line),
                Codec.BOOL.optionalFieldOf("own_line", false).forGetter(a -> a.ownLine),
                LenientCodecs.list(Codec.LONG, "street lane").optionalFieldOf("lanes", List.of())
                        .forGetter(a -> List.copyOf(a.lanes))
        ).apply(in, Account::new));

        private final UUID colony;
        final Map<Long, Middle> middles = new LinkedHashMap<>();
        final List<Piece> queue;
        final Map<Long, Piece> built = new LinkedHashMap<>();
        /** Tram stops in the order of the line, as packed block positions. */
        final List<Long> stops;
        /** The line's track in order, each a {@link StreetPart#TRACK} piece. */
        List<Piece> line;
        /** Whether a player has had a hand in the stops, so that the colony leaves them alone. */
        boolean ownLine;
        /** Packed columns laid only to widen a path: they never become the middle of a street themselves. */
        final Set<Long> lanes = new java.util.LinkedHashSet<>();

        // --- worked out again when something changes ---
        private int revision;
        private int seen = -1;
        private Map<Long, Integer> walk = Map.of();
        private Set<Long> ways = Set.of();
        private Set<Long> stairs = Set.of();
        private Set<Long> middleColumns = Set.of();
        private Set<Long> taken = Set.of();

        Account(UUID colony) {
            this(colony, List.of(), List.of(), List.of(), List.of(), List.of(), false, List.of());
        }

        private Account(UUID colony, List<Middle> middles, List<Piece> queue, List<Piece> built, List<Long> stops,
                List<Piece> line, boolean ownLine, List<Long> lanes) {
            this.colony = colony;
            for (Middle middle : middles) {
                this.middles.put(middle.column(), middle);
            }
            this.queue = new ArrayList<>(queue);
            for (Piece piece : built) {
                this.built.put(piece.pos(), piece);
            }
            this.stops = new ArrayList<>(stops);
            this.line = List.copyOf(line);
            this.ownLine = ownLine;
            this.lanes.addAll(lanes);
        }

        public UUID colony() {
            return this.colony;
        }

        /** Blocks waiting to be laid. */
        public int waiting() {
            return this.queue.size();
        }

        /** Blocks that stand. */
        public int standing() {
            return this.built.size();
        }

        /** Street cells of at least this level. */
        public int streets(int level) {
            int count = 0;
            for (Middle middle : this.middles.values()) {
                if (middle.done >= level) {
                    count++;
                }
            }
            return count;
        }

        /** Standing blocks of one kind. */
        public int count(StreetPart part) {
            int count = 0;
            for (Piece piece : this.built.values()) {
                if (piece.part() == part) {
                    count++;
                }
            }
            return count;
        }

        /** Where the standing blocks of one kind are, for the checks that watch them. */
        public List<BlockPos> places(StreetPart part) {
            List<BlockPos> out = new ArrayList<>();
            for (Piece piece : this.built.values()) {
                if (piece.part() == part) {
                    out.add(piece.at());
                }
            }
            return out;
        }

        /** The blocks still to be laid, for the same checks. */
        public List<Piece> waitingPieces() {
            return List.copyOf(this.queue);
        }

        public List<Long> stops() {
            return List.copyOf(this.stops);
        }

        /** Blocks of tram line, laid or waiting. */
        public int lineLength() {
            return this.line.size();
        }

        void touch() {
            this.revision++;
        }

        int revision() {
            return this.revision;
        }

        private void refresh() {
            if (this.seen == this.revision) {
                return;
            }
            Map<Long, Integer> heights = new HashMap<>();
            Set<Long> own = new HashSet<>();
            Set<Long> climbs = new HashSet<>();
            for (Piece piece : this.built.values()) {
                note(piece, heights, own, climbs);
            }
            for (Piece piece : this.queue) {
                note(piece, heights, own, climbs);
            }
            Set<Long> columns = new HashSet<>(this.middles.keySet());
            Set<Long> all = new HashSet<>();
            for (Collection<Piece> pieces : List.of(this.built.values(), this.queue)) {
                for (Piece piece : pieces) {
                    long column = piece.column();
                    all.add(column);
                    if (piece.part().blocks()) { // nobody walks through a lamp post or a railing
                        heights.remove(column);
                        own.remove(column);
                    }
                }
            }
            this.taken = all;
            this.walk = heights;
            this.ways = own;
            this.stairs = climbs;
            this.middleColumns = columns;
            this.seen = this.revision;
        }

        private static void note(Piece piece, Map<Long, Integer> heights, Set<Long> own, Set<Long> climbs) {
            if (!piece.part().walked()) {
                return;
            }
            long column = piece.column();
            int walk = BlockPos.getY(piece.pos()) + 1;
            Integer known = heights.get(column);
            if (known != null && known > walk) {
                return;
            }
            heights.put(column, walk);
            if (piece.part().way()) {
                own.add(column);
            }
            if (piece.climbs()) {
                climbs.add(column);
            } else {
                climbs.remove(column);
            }
        }

        /** The height of the walking surface per packed column, where a street block makes it. */
        public Map<Long, Integer> walk() {
            refresh();
            return this.walk;
        }

        /** The packed columns that are a stair, a bridge or a track. */
        public Set<Long> ways() {
            refresh();
            return this.ways;
        }

        /** The packed columns whose walked block is a stair or a ramp. */
        Set<Long> stairs() {
            refresh();
            return this.stairs;
        }

        /** Every packed column a street block stands in or waits for. */
        Set<Long> taken() {
            refresh();
            return this.taken;
        }

        /** The piece standing or waiting at a place, or null. */
        @Nullable
        Piece at(long pos) {
            Piece piece = this.built.get(pos);
            if (piece != null) {
                return piece;
            }
            for (Piece waiting : this.queue) {
                if (waiting.pos() == pos) {
                    return waiting;
                }
            }
            return null;
        }

        Set<Long> middleColumns() {
            refresh();
            return this.middleColumns;
        }

        /** Queues a block unless it is there or waiting already. */
        boolean add(Piece piece) {
            if (this.queue.size() >= MAX_QUEUE || piece.equals(this.built.get(piece.pos()))) {
                return false;
            }
            for (Piece waiting : this.queue) {
                if (waiting.pos() == piece.pos()) {
                    return false;
                }
            }
            this.queue.add(piece);
            touch();
            return true;
        }

        /** Queues many blocks; those of other kinds waiting at the same places give way to them. */
        void addAll(List<Piece> pieces) {
            Set<Long> places = new HashSet<>();
            for (Piece piece : pieces) {
                places.add(piece.pos());
            }
            this.queue.removeIf(waiting -> places.contains(waiting.pos()));
            for (Piece piece : pieces) {
                if (this.queue.size() < MAX_QUEUE && !piece.equals(this.built.get(piece.pos()))) {
                    this.queue.add(piece);
                }
            }
            touch();
        }

        void stands(Piece piece) {
            if (this.built.size() < MAX_BUILT || this.built.containsKey(piece.pos())) {
                this.built.put(piece.pos(), piece);
            }
            touch();
        }
    }

    private final Map<UUID, Account> accounts = new LinkedHashMap<>();

    public ColonyStreets() {
        this(List.of());
    }

    private ColonyStreets(List<Account> accounts) {
        for (Account account : accounts) {
            this.accounts.put(account.colony(), account);
        }
    }

    public static ColonyStreets get(MinecraftServer server) {
        return SavedDataRecovery.get(server.overworld(), Types.TYPE, ColonyStreets::new, NAME);
    }

    /** A colony's streets, made on first use. Call {@code setDirty} after a change. */
    Account account(UUID colony) {
        return this.accounts.computeIfAbsent(colony, Account::new);
    }

    /** A colony's streets, or null when it has none. */
    @Nullable
    public Account peek(UUID colony) {
        return this.accounts.get(colony);
    }

    void remove(UUID colony) {
        if (this.accounts.remove(colony) != null) {
            setDirty();
        }
    }

    void retainOnly(Set<UUID> alive) {
        if (this.accounts.keySet().retainAll(alive)) {
            setDirty();
        }
    }

    /** Rewrites Core's backup of this store, so an erased colony does not survive in the backup file. */
    public static void backupNow(MinecraftServer server) {
        SavedDataRecovery.backupNow(server.overworld(), Types.TYPE, get(server), NAME);
    }

    /** Nested, so an account can be used in tests without the store itself. */
    private static final class Types {
        static final Codec<ColonyStreets> CODEC = RecordCodecBuilder.create(in -> in.group(
                LenientCodecs.list(Account.CODEC, "street account").optionalFieldOf("colonies", List.of())
                        .forGetter(store -> List.copyOf(store.accounts.values()))
        ).apply(in, ColonyStreets::new));

        static final SavedDataType<ColonyStreets> TYPE = SavedDataCompat.type(ID, ColonyStreets::new, CODEC);
    }
}
