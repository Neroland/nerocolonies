package za.co.neroland.nerocolonies.colony;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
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
import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.data.LenientCodecs;

/**
 * Each colony's wonders (since 0.20.0): which wonder stands where, how many of its phases are complete, and how
 * far its terraform overlay has spread. A side store, so the {@link Colony} record does not grow; the building
 * itself is an ordinary structure in {@link ColonyConstruction}, and this store only remembers what the colony
 * made of it.
 *
 * <p>{@code ring} is the overlay radius already handed to Nerospace, so after a restart the overlay carries on
 * from where it was instead of being pushed out again from nothing. {@code phases} is how many phases have been
 * announced, so each completed phase fires its threshold event exactly once.
 *
 * <p>Forgotten with its colony on every dissolve path ({@link Construction#forget}) and by the retention sweep
 * for colonies that are gone. Entries per colony are capped at {@link #MAX_PER_COLONY}.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> no player data at all: a colony id, a wonder id, a dimension, a block position
 * of a building and two counts.
 */
public final class ColonyWonders extends SavedData {

    public static final String NAME = NeroColoniesCommon.MOD_ID + ":wonders";

    public static final Identifier ID = Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "wonders");

    public static final SavedDataType<ColonyWonders> TYPE = SavedDataCompat.type(ID, ColonyWonders::new, codec());

    /** Most wonders remembered per colony (a bound on stored data; one of each wonder id). */
    public static final int MAX_PER_COLONY = 32;

    private final Map<UUID, List<Progress>> byColony = new LinkedHashMap<>();

    public ColonyWonders() {
    }

    public static ColonyWonders get(MinecraftServer server) {
        return SavedDataRecovery.get(server.overworld(), TYPE, ColonyWonders::new, NAME);
    }

    /**
     * One wonder of one colony.
     *
     * @param wonder    the wonder id
     * @param dimension the dimension it stands in
     * @param centre    the centre of its footprint at its base
     * @param phases    the completed phases already announced
     * @param ring      the overlay radius already applied (0: none)
     */
    public record Progress(Identifier wonder, ResourceKey<Level> dimension, BlockPos centre, int phases, int ring) {

        static final Codec<Progress> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Identifier.CODEC.fieldOf("wonder").forGetter(Progress::wonder),
                ResourceKey.codec(Registries.DIMENSION).fieldOf("dimension").forGetter(Progress::dimension),
                BlockPos.CODEC.fieldOf("centre").forGetter(Progress::centre),
                Codec.INT.optionalFieldOf("phases", 0).forGetter(Progress::phases),
                Codec.INT.optionalFieldOf("ring", 0).forGetter(Progress::ring)
        ).apply(instance, Progress::new));

        public Progress {
            centre = centre.immutable();
            phases = Math.max(0, phases);
            ring = Math.max(0, ring);
        }

        public Progress withPhases(int newPhases) {
            return new Progress(this.wonder, this.dimension, this.centre, newPhases, this.ring);
        }

        public Progress withRing(int newRing) {
            return new Progress(this.wonder, this.dimension, this.centre, this.phases, newRing);
        }

        public Progress withCentre(ResourceKey<Level> newDimension, BlockPos newCentre) {
            return new Progress(this.wonder, newDimension, newCentre, this.phases, this.ring);
        }
    }

    /** The colony's wonders (a copy; empty when none). */
    public List<Progress> of(@Nullable UUID colonyId) {
        List<Progress> list = colonyId == null ? null : this.byColony.get(colonyId);
        return list == null ? List.of() : List.copyOf(list);
    }

    /** This colony's progress on one wonder, or null. */
    @Nullable
    public Progress find(UUID colonyId, Identifier wonder) {
        List<Progress> list = this.byColony.get(colonyId);
        if (list != null) {
            for (Progress progress : list) {
                if (progress.wonder().equals(wonder)) {
                    return progress;
                }
            }
        }
        return null;
    }

    /** Records (or replaces) a colony's progress on one wonder. Returns false when the colony's list is full. */
    public boolean put(UUID colonyId, Progress progress) {
        List<Progress> list = this.byColony.computeIfAbsent(colonyId, key -> new ArrayList<>());
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).wonder().equals(progress.wonder())) {
                if (!list.get(i).equals(progress)) {
                    list.set(i, progress);
                    setDirty();
                }
                return true;
            }
        }
        if (list.size() >= MAX_PER_COLONY) {
            return false;
        }
        list.add(progress);
        setDirty();
        return true;
    }

    /** Forgets a colony's progress on one wonder. */
    public void remove(UUID colonyId, Identifier wonder) {
        List<Progress> list = this.byColony.get(colonyId);
        if (list != null && list.removeIf(p -> p.wonder().equals(wonder))) {
            if (list.isEmpty()) {
                this.byColony.remove(colonyId);
            }
            setDirty();
        }
    }

    /** Forgets everything about a colony; returns what was held, so overlays can be rolled back. */
    public List<Progress> forget(UUID colonyId) {
        List<Progress> removed = this.byColony.remove(colonyId);
        if (removed == null) {
            return List.of();
        }
        setDirty();
        return removed;
    }

    /** The colonies with a wonder on record (a copy). */
    public Set<UUID> colonies() {
        return Set.copyOf(this.byColony.keySet());
    }

    public int size() {
        return this.byColony.size();
    }

    // --- persistence -----------------------------------------------------------

    /** One colony's row. Package-private for the codec test. */
    record Row(UUID colony, List<Progress> wonders) {
        static final Codec<Row> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Colony.UUID_CODEC.fieldOf("colony").forGetter(Row::colony),
                LenientCodecs.list(Progress.CODEC, "wonder").optionalFieldOf("wonders", List.of())
                        .forGetter(Row::wonders)
        ).apply(instance, Row::new));
    }

    private static Codec<ColonyWonders> codec() {
        return RecordCodecBuilder.create(instance -> instance.group(
                LenientCodecs.list(Row.CODEC, "colony wonders").optionalFieldOf("colonies", List.of())
                        .forGetter(ColonyWonders::rows)
        ).apply(instance, ColonyWonders::fromRows));
    }

    private List<Row> rows() {
        List<Row> out = new ArrayList<>();
        this.byColony.forEach((colony, list) -> {
            if (!list.isEmpty()) {
                out.add(new Row(colony, List.copyOf(list)));
            }
        });
        return out;
    }

    private static ColonyWonders fromRows(List<Row> rows) {
        ColonyWonders store = new ColonyWonders();
        for (Row row : rows) {
            for (Progress progress : row.wonders()) {
                store.put(row.colony(), progress);
            }
        }
        store.byColony.values().removeIf(List::isEmpty);
        return store;
    }
}
