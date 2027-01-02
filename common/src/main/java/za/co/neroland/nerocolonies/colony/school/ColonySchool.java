package za.co.neroland.nerocolonies.colony.school;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.data.LenientCodecs;
import za.co.neroland.nerolandcore.data.SavedDataCompat;
import za.co.neroland.nerolandcore.data.SavedDataRecovery;

/**
 * What every colony's School knows of its Nerans (since 2.0.0): a side store keyed by colony id and then by the
 * Neran's entity id, so neither the {@link za.co.neroland.nerocolonies.colony.Colony} record nor the Neran grows.
 * A Neran on an expedition keeps its row, and takes it up again when it comes home. Forgotten with its colony by
 * {@link SchoolCycle#forget}.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> no player data. Who chose a trade for somebody is never kept, and a name a
 * player gave with a name tag is not copied here.
 */
public final class ColonySchool extends SavedData {

    public static final String NAME = NeroColoniesCommon.MOD_ID + ":school";

    public static final Identifier ID = Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "school");

    /** More rows than any colony has Nerans; the ones not seen for longest go first. */
    static final int MOST_ROWS = 512;

    /** One colony's rows. */
    public static final class Account {

        static final Codec<Account> CODEC = RecordCodecBuilder.create(in -> in.group(
                UUIDUtil.CODEC.fieldOf("colony").forGetter(a -> a.colony),
                LenientCodecs.list(Pupil.CODEC, "pupil").optionalFieldOf("pupils", List.of())
                        .forGetter(Account::pupils)
        ).apply(in, Account::new));

        final UUID colony;
        private final Map<UUID, Pupil> pupils = new LinkedHashMap<>();

        Account(UUID colony, List<Pupil> pupils) {
            this.colony = colony;
            pupils.forEach(pupil -> this.pupils.put(pupil.neran, pupil));
            trim();
        }

        public List<Pupil> pupils() {
            return List.copyOf(this.pupils.values());
        }

        @Nullable
        public Pupil peek(@Nullable UUID neran) {
            return neran == null ? null : this.pupils.get(neran);
        }

        Pupil row(UUID neran, long now) {
            Pupil row = this.pupils.get(neran);
            if (row == null) {
                row = new Pupil(neran, now);
                this.pupils.put(neran, row);
                trim();
            }
            return row;
        }

        boolean remove(UUID neran) {
            return this.pupils.remove(neran) != null;
        }

        /** The same Neran under a new entity id. */
        void move(UUID from, UUID to, long now) {
            Pupil row = this.pupils.remove(from);
            if (row != null) {
                row.neran = to;
                row.seen = now;
                this.pupils.put(to, row);
            }
        }

        private void trim() {
            while (this.pupils.size() > MOST_ROWS) {
                this.pupils.values().stream().min(Comparator.comparingLong(p -> p.seen))
                        .ifPresent(oldest -> this.pupils.remove(oldest.neran));
            }
        }
    }

    private final Map<UUID, Account> accounts = new LinkedHashMap<>();

    public ColonySchool() {
    }

    private ColonySchool(List<Account> accounts) {
        accounts.forEach(account -> this.accounts.put(account.colony, account));
    }

    public static ColonySchool get(MinecraftServer server) {
        return SavedDataRecovery.get(server.overworld(), Types.TYPE, ColonySchool::new, NAME);
    }

    /** A colony's rows, or null when its School knows nobody yet. */
    @Nullable
    public Account peek(@Nullable UUID colony) {
        return colony == null ? null : this.accounts.get(colony);
    }

    @Nullable
    public Pupil peek(@Nullable UUID colony, @Nullable UUID neran) {
        Account account = peek(colony);
        return account == null ? null : account.peek(neran);
    }

    Account account(UUID colony) {
        return this.accounts.computeIfAbsent(colony, id -> new Account(id, List.of()));
    }

    void remove(UUID colony) {
        if (this.accounts.remove(colony) != null) {
            setDirty();
        }
    }

    private List<Account> all() {
        return this.accounts.values().stream().filter(account -> !account.pupils.isEmpty()).toList();
    }

    /** Rewrites Core's backup of this store, so an erased colony does not survive in the backup file. */
    public static void backupNow(MinecraftServer server) {
        SavedDataRecovery.backupNow(server.overworld(), Types.TYPE, get(server), NAME);
    }

    /** Nested, so a row can be read in tests without the store itself. */
    private static final class Types {
        static final Codec<ColonySchool> CODEC = RecordCodecBuilder.create(in -> in.group(
                LenientCodecs.list(Account.CODEC, "school").optionalFieldOf("schools", List.of())
                        .forGetter(ColonySchool::all)
        ).apply(in, ColonySchool::new));

        static final SavedDataType<ColonySchool> TYPE = SavedDataCompat.type(ID, ColonySchool::new, CODEC);
    }
}
