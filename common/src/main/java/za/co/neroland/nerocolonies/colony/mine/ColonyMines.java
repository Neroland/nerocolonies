package za.co.neroland.nerocolonies.colony.mine;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import org.jetbrains.annotations.Nullable;

import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.data.LenientCodecs;
import za.co.neroland.nerolandcore.data.SavedDataRecovery;
import za.co.neroland.nerolandcore.data.SavedDataCompat;

/**
 * The Deep Mines of the colonies (since 2.0.0), at most one each: a side store keyed by colony id, so the
 * {@link za.co.neroland.nerocolonies.colony.Colony} record does not grow. Forgotten with its colony by
 * {@link MineCycle#forget}.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> no player data: colony ids, where the colony's own shaft is, how far it is dug,
 * and the caves it met. Who chose the depth or opened a cave is never kept.
 */
public final class ColonyMines extends SavedData {

    public static final String NAME = NeroColoniesCommon.MOD_ID + ":mines";

    public static final Identifier ID = Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "mines");

    private final Map<UUID, Mine> mines = new LinkedHashMap<>();

    public ColonyMines() {
    }

    private ColonyMines(List<Mine> mines) {
        for (Mine mine : mines) {
            this.mines.put(mine.colony(), mine);
        }
    }

    public static ColonyMines get(MinecraftServer server) {
        return SavedDataRecovery.get(server.overworld(), Types.TYPE, ColonyMines::new, NAME);
    }

    /** A colony's mine, or null when it has none. */
    @Nullable
    public Mine peek(@Nullable UUID colony) {
        return colony == null ? null : this.mines.get(colony);
    }

    public List<Mine> all() {
        return List.copyOf(this.mines.values());
    }

    void add(Mine mine) {
        this.mines.put(mine.colony(), mine);
        setDirty();
    }

    void remove(UUID colony) {
        if (this.mines.remove(colony) != null) {
            setDirty();
        }
    }

    /** Rewrites Core's backup of this store, so an erased colony does not survive in the backup file. */
    public static void backupNow(MinecraftServer server) {
        SavedDataRecovery.backupNow(server.overworld(), Types.TYPE, get(server), NAME);
    }

    /** Nested, so a mine can be read in tests without the store itself. */
    private static final class Types {
        static final Codec<ColonyMines> CODEC = RecordCodecBuilder.create(in -> in.group(
                LenientCodecs.list(Mine.CODEC, "deep mine").optionalFieldOf("mines", List.of())
                        .forGetter(ColonyMines::all)
        ).apply(in, ColonyMines::new));

        static final SavedDataType<ColonyMines> TYPE = SavedDataCompat.type(ID, ColonyMines::new, CODEC);
    }
}
