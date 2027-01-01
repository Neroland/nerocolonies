package za.co.neroland.nerocolonies.colony.machines;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
 * The machines players tagged, by colony (since 1.14.0): a side store, so the {@link Colony} record does not grow.
 * Forgotten with its colony.
 *
 * <p>Each colony's list is immutable and replaced on every change, so a caller may compare it by identity to see
 * whether anything changed.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> colony ids, block positions, block and item ids and numbers. No player: who
 * tagged a machine is never kept.
 */
public final class MachineTags extends SavedData {

    public static final String NAME = NeroColoniesCommon.MOD_ID + ":machines";

    public static final Identifier ID = Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "machines");

    /** One colony's tagged machines. */
    record Entry(UUID colony, List<TaggedMachine> machines) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(in -> in.group(
                Colony.UUID_CODEC.fieldOf("colony").forGetter(Entry::colony),
                LenientCodecs.list(TaggedMachine.CODEC, "tagged machine").optionalFieldOf("machines", List.of())
                        .forGetter(Entry::machines)
        ).apply(in, Entry::new));
    }

    private final Map<UUID, List<TaggedMachine>> machines = new LinkedHashMap<>();

    public MachineTags() {
    }

    private MachineTags(List<Entry> entries) {
        for (Entry entry : entries) {
            if (!entry.machines().isEmpty()) {
                this.machines.put(entry.colony(), List.copyOf(entry.machines()));
            }
        }
    }

    public static MachineTags get(MinecraftServer server) {
        return SavedDataRecovery.get(server.overworld(), Types.TYPE, MachineTags::new, NAME);
    }

    /** A colony's tagged machines, oldest first. */
    public List<TaggedMachine> of(@Nullable UUID colony) {
        return colony == null ? List.of() : this.machines.getOrDefault(colony, List.of());
    }

    /** The tagged machine at a position, or null. */
    @Nullable
    public TaggedMachine at(@Nullable UUID colony, BlockPos pos) {
        for (TaggedMachine machine : of(colony)) {
            if (machine.pos().equals(pos)) {
                return machine;
            }
        }
        return null;
    }

    /** Adds a machine, or replaces the one at the same position. */
    void put(UUID colony, TaggedMachine machine) {
        List<TaggedMachine> next = new ArrayList<>(of(colony));
        for (int i = 0; i < next.size(); i++) {
            if (next.get(i).pos().equals(machine.pos())) {
                next.set(i, machine);
                this.machines.put(colony, List.copyOf(next));
                setDirty();
                return;
            }
        }
        next.add(machine);
        this.machines.put(colony, List.copyOf(next));
        setDirty();
    }

    /** Takes the tag off a machine. Returns whether there was one. */
    boolean remove(UUID colony, BlockPos pos) {
        List<TaggedMachine> next = new ArrayList<>(of(colony));
        if (!next.removeIf(machine -> machine.pos().equals(pos))) {
            return false;
        }
        if (next.isEmpty()) {
            this.machines.remove(colony);
        } else {
            this.machines.put(colony, List.copyOf(next));
        }
        setDirty();
        return true;
    }

    /** Forgets a colony's tagged machines (it was dissolved). The machines themselves stay as they are. */
    public void forget(UUID colony) {
        if (this.machines.remove(colony) != null) {
            setDirty();
        }
    }

    /** Rewrites Core's backup of this store, so an erased colony does not survive in the backup file. */
    public static void backupNow(MinecraftServer server) {
        SavedDataRecovery.backupNow(server.overworld(), Types.TYPE, get(server), NAME);
    }

    private List<Entry> entries() {
        List<Entry> out = new ArrayList<>();
        this.machines.forEach((colony, list) -> out.add(new Entry(colony, list)));
        return out;
    }

    /** Nested, so the entries can be used in tests without the store itself. */
    private static final class Types {
        static final Codec<MachineTags> CODEC = RecordCodecBuilder.create(in -> in.group(
                LenientCodecs.list(Entry.CODEC, "tagged machines").optionalFieldOf("colonies", List.of())
                        .forGetter(MachineTags::entries)
        ).apply(in, MachineTags::new));

        static final SavedDataType<MachineTags> TYPE = SavedDataCompat.type(ID, MachineTags::new, CODEC);
    }
}
