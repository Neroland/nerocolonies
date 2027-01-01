package za.co.neroland.nerocolonies.colony.walls;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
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
import za.co.neroland.nerocolonies.data.LenientCodecs;

/**
 * A colony's walls and alarm bells (since 2.0.0): a side store keyed by colony id, so the {@link Colony} record does
 * not grow. Forgotten with its colony by {@link Walls#forget}.
 *
 * <p>Only how a wall was drawn and which of its blocks stand is saved. What is still to be laid or taken down is
 * worked out from the two, so nothing can be planned twice or lost.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> no player data. Who drew a wall, placed a bell or rang it is never kept.
 */
public final class ColonyWalls extends SavedData {

    public static final String NAME = NeroColoniesCommon.MOD_ID + ":walls";

    public static final Identifier ID = Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "walls");

    public static final int MAX_WALLS = 16;
    static final int MAX_BELLS = 16;

    /** One colony's walls. */
    public static final class Account {

        static final Codec<Account> CODEC = RecordCodecBuilder.create(in -> in.group(
                Colony.UUID_CODEC.fieldOf("colony").forGetter(Account::colony),
                LenientCodecs.list(Wall.CODEC, "wall").optionalFieldOf("walls", List.of())
                        .forGetter(a -> List.copyOf(a.walls.values())),
                WallPiece.MAP_CODEC.optionalFieldOf("built", Map.of()).forGetter(a -> a.built),
                LenientCodecs.list(Codec.LONG, "alarm bell").optionalFieldOf("bells", List.of())
                        .forGetter(a -> List.copyOf(a.bells))
        ).apply(in, Account::new));

        private final UUID colony;
        final Map<Integer, Wall> walls = new LinkedHashMap<>();
        final Map<Long, WallPiece> built;
        final Set<Long> bells;

        // --- worked out from the walls, never saved ---
        private final Map<Integer, WallLayout> layouts = new LinkedHashMap<>();
        private final Map<Long, WallPiece> wanted = new HashMap<>();
        private final Map<Long, Long> gateOf = new HashMap<>();
        private final Map<Long, WallLayout.Gate> gates = new HashMap<>();
        private final Set<Long> blocked = new HashSet<>();
        private final Map<Long, Integer> under = new HashMap<>();
        private final List<Long> standing = new ArrayList<>();
        /** Blocks to lay, in order. */
        final Map<Long, WallPiece> queue = new LinkedHashMap<>();
        /** Standing blocks no wall wants any more, in the order they go. */
        final Map<Long, WallPiece> down = new LinkedHashMap<>();
        /** Places that did not pass the rules; looked at again when the wall is checked. */
        final Set<Long> refused = new HashSet<>();
        private int revision;

        Account(UUID colony) {
            this(colony, List.of(), Map.of(), List.of());
        }

        private Account(UUID colony, List<Wall> walls, Map<Long, WallPiece> built, List<Long> bells) {
            this.colony = colony;
            for (Wall wall : walls) {
                this.walls.put(wall.id(), wall);
            }
            this.built = new LinkedHashMap<>(built);
            this.bells = new LinkedHashSet<>(bells);
            replan();
        }

        public UUID colony() {
            return this.colony;
        }

        /** Works everything out again after a wall was drawn, changed or given up. */
        void replan() {
            this.revision++;
            this.layouts.clear();
            this.wanted.clear();
            this.gateOf.clear();
            this.gates.clear();
            this.blocked.clear();
            this.under.clear();
            this.standing.clear();
            this.refused.clear();
            for (Wall wall : this.walls.values()) {
                WallLayout layout = WallLayout.of(wall);
                this.layouts.put(wall.id(), layout);
                layout.pieces.forEach(this.wanted::putIfAbsent);
                this.blocked.addAll(layout.blocked);
                this.under.putAll(layout.under);
                this.standing.addAll(layout.standing);
                for (WallLayout.Gate gate : layout.gates) {
                    long key = gate.blocks().get(0);
                    this.gates.put(key, gate);
                    for (long block : gate.blocks()) {
                        this.gateOf.put(block, key);
                    }
                }
            }
            this.under.keySet().removeAll(this.blocked);
            requeue();
        }

        /** Works out what is to be laid and taken down. */
        void requeue() {
            this.queue.clear();
            this.down.clear();
            for (WallLayout layout : this.layouts.values()) {
                for (WallPiece piece : layout.pieces.values()) {
                    if (piece.equals(this.wanted.get(piece.pos())) && !piece.equals(this.built.get(piece.pos()))
                            && !this.refused.contains(piece.pos())) {
                        this.queue.put(piece.pos(), piece);
                    }
                }
            }
            List<WallPiece> leave = new ArrayList<>();
            for (WallPiece piece : this.built.values()) {
                if (!this.wanted.containsKey(piece.pos())) {
                    leave.add(piece);
                }
            }
            leave.sort(java.util.Comparator.<WallPiece>comparingInt(piece -> piece.part().hangs() ? 0 : 1)
                    .thenComparingInt(piece -> -BlockPos.getY(piece.pos())));
            for (WallPiece piece : leave) {
                this.down.put(piece.pos(), piece);
            }
        }

        void stands(WallPiece piece) {
            this.queue.remove(piece.pos());
            this.built.put(piece.pos(), piece);
        }

        /** A standing block is gone: it is laid again, or left alone when a player put something else there. */
        void lost(long pos, boolean again) {
            this.built.remove(pos);
            WallPiece piece = this.wanted.get(pos);
            if (piece == null) {
                this.down.remove(pos);
            } else if (again) {
                this.queue.put(pos, piece);
            } else {
                this.queue.remove(pos);
                this.refused.add(pos);
            }
        }

        int revision() {
            return this.revision;
        }

        public List<Wall> walls() {
            return List.copyOf(this.walls.values());
        }

        public int standingBlocks() {
            return this.built.size();
        }

        /** Blocks still to be laid. */
        public int waiting() {
            return this.queue.size();
        }

        /** Blocks still to be taken down. */
        public int leaving() {
            return this.down.size();
        }

        public int gates() {
            return this.gates.size();
        }

        public int towers() {
            int out = 0;
            for (WallLayout layout : this.layouts.values()) {
                out += layout.towers.size();
            }
            return out;
        }

        int gaps() {
            int out = 0;
            for (WallLayout layout : this.layouts.values()) {
                out += layout.gaps;
            }
            return out;
        }

        /** The middle of every gate at the ground, for the checks that watch them. */
        public List<BlockPos> gatePlaces() {
            List<BlockPos> out = new ArrayList<>();
            for (WallLayout.Gate gate : this.gates.values()) {
                out.add(new BlockPos(gate.middleX(), gate.middleY(), gate.middleZ()));
            }
            return out;
        }

        /** Where the towers' floors are, for the same checks. */
        public List<BlockPos> towerPlaces() {
            List<BlockPos> out = new ArrayList<>();
            for (WallLayout layout : this.layouts.values()) {
                out.addAll(layout.towers);
            }
            return out;
        }

        /** The gate a block belongs to, or null. */
        @Nullable
        WallLayout.Gate gateAt(long pos) {
            Long key = this.gateOf.get(pos);
            return key == null ? null : this.gates.get(key);
        }

        /** Columns no path may use. */
        public Set<Long> blocked() {
            return this.blocked;
        }

        /** Columns under a wall walk or in a gate: free to walk, at this height. */
        public Map<Long, Integer> under() {
            return this.under;
        }

        /** Places on the wall where somebody can stand now, because the walk under them is laid. */
        List<Long> posts() {
            List<Long> out = new ArrayList<>();
            for (long pos : this.standing) {
                WallPiece floor = this.built.get(BlockPos.asLong(BlockPos.getX(pos), BlockPos.getY(pos) - 1,
                        BlockPos.getZ(pos)));
                if (floor != null && floor.part() == WallPart.WALK) {
                    out.add(pos);
                }
            }
            return out;
        }

        /** The wall a column belongs to, or null. */
        @Nullable
        Wall wallAt(long column) {
            for (Map.Entry<Integer, WallLayout> entry : this.layouts.entrySet()) {
                if (entry.getValue().blocked.contains(column) || entry.getValue().under.containsKey(column)) {
                    return this.walls.get(entry.getKey());
                }
            }
            return null;
        }

        /** Whether any wall uses this column. */
        boolean uses(long column) {
            return this.blocked.contains(column) || this.under.containsKey(column);
        }

        WallGrade grade() {
            WallGrade least = null;
            for (Wall wall : this.walls.values()) {
                least = least == null || wall.grade().ordinal() < least.ordinal() ? wall.grade() : least;
            }
            return least == null ? WallGrade.WOOD : least;
        }

        public List<BlockPos> bells() {
            return this.bells.stream().map(BlockPos::of).toList();
        }
    }

    private final Map<UUID, Account> accounts = new LinkedHashMap<>();

    public ColonyWalls() {
        this(List.of());
    }

    private ColonyWalls(List<Account> accounts) {
        for (Account account : accounts) {
            this.accounts.put(account.colony(), account);
        }
    }

    public static ColonyWalls get(MinecraftServer server) {
        return SavedDataRecovery.get(server.overworld(), Types.TYPE, ColonyWalls::new, NAME);
    }

    Account account(UUID colony) {
        return this.accounts.computeIfAbsent(colony, Account::new);
    }

    /** A colony's walls, or null when it never had one. */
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
        static final Codec<ColonyWalls> CODEC = RecordCodecBuilder.create(in -> in.group(
                LenientCodecs.list(Account.CODEC, "wall account").optionalFieldOf("colonies", List.of())
                        .forGetter(store -> List.copyOf(store.accounts.values()))
        ).apply(in, ColonyWalls::new));

        static final SavedDataType<ColonyWalls> TYPE = SavedDataCompat.type(ID, ColonyWalls::new, CODEC);
    }
}
