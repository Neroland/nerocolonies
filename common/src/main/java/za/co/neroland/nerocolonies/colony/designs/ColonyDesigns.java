package za.co.neroland.nerocolonies.colony.designs;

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
import za.co.neroland.nerocolonies.data.LenientCodecs;

/**
 * Every building the colonies of this server designed themselves (since 1.16.0), by its number. A side store, so the
 * {@link za.co.neroland.nerocolonies.colony.Colony} record does not grow. {@link DesignBlueprints} turns it into
 * ordinary blueprints; {@link DesignDesk} is the one place a player changes it.
 *
 * <p>Forgotten with its colony by {@link DesignDesk#forget}.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> no player data: see {@link Design}.
 */
public final class ColonyDesigns extends SavedData {

    public static final String NAME = NeroColoniesCommon.MOD_ID + ":designs";

    public static final Identifier ID = Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "designs");

    private long next;
    private final Map<Long, Design> designs = new LinkedHashMap<>();

    public ColonyDesigns() {
        this(1L, List.of());
    }

    private ColonyDesigns(long next, List<Design> designs) {
        long first = Math.max(1L, next);
        for (Design design : designs) {
            this.designs.put(design.number(), design);
            first = Math.max(first, design.number() + 1);
        }
        this.next = first;
    }

    public static ColonyDesigns get(MinecraftServer server) {
        return SavedDataRecovery.get(server.overworld(), Types.TYPE, ColonyDesigns::new, NAME);
    }

    long nextNumber() {
        setDirty();
        return this.next++;
    }

    /** Every design, also retired ones. */
    public List<Design> all() {
        return List.copyOf(this.designs.values());
    }

    /** A colony's designs, without the deleted ones. */
    public List<Design> of(UUID colony) {
        return this.designs.values().stream().filter(design -> !design.retired() && design.colony().equals(colony))
                .toList();
    }

    /** A colony's own design; null when it has none of that number. */
    @Nullable
    public Design of(UUID colony, long number) {
        Design design = this.designs.get(number);
        return design == null || design.retired() || !design.colony().equals(colony) ? null : design;
    }

    void put(Design design) {
        this.designs.put(design.number(), design);
        setDirty();
    }

    void remove(long number) {
        if (this.designs.remove(number) != null) {
            setDirty();
        }
    }

    /** Drops a colony's designs. Returns whether it had any. */
    boolean forget(UUID colony) {
        boolean any = this.designs.values().removeIf(design -> design.colony().equals(colony));
        if (any) {
            setDirty();
        }
        return any;
    }

    /** Rewrites Core's backup of this store, so an erased colony does not survive in the backup file. */
    public static void backupNow(MinecraftServer server) {
        SavedDataRecovery.backupNow(server.overworld(), Types.TYPE, get(server), NAME);
    }

    /** Nested, so a design can be used before (and in tests without) the store itself. */
    private static final class Types {
        static final Codec<ColonyDesigns> CODEC = RecordCodecBuilder.create(in -> in.group(
                Codec.LONG.optionalFieldOf("next", 1L).forGetter(store -> store.next),
                LenientCodecs.list(Design.CODEC, "building design").optionalFieldOf("designs", List.of())
                        .forGetter(ColonyDesigns::all)
        ).apply(in, ColonyDesigns::new));

        static final SavedDataType<ColonyDesigns> TYPE = SavedDataCompat.type(ID, ColonyDesigns::new, CODEC);
    }
}
