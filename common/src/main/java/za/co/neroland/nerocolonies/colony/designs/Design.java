package za.co.neroland.nerocolonies.colony.designs;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.plan.Plan;
import za.co.neroland.nerolandcore.plan.PlanCode;
import za.co.neroland.nerolandcore.plan.PlanLimits;
import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.Colony;

/**
 * A building a colony designed itself (since 1.16.0): what it is for and one to three levels of blocks, each a packed
 * Neroland Core plan turned so that its front faces south. A level never changes once it is saved, because a colony
 * may be building it.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> blocks, a name for the building and the colony's id. Who drew it, and where the
 * original stands, are never kept.
 *
 * @param number  its number, one of a kind on this server
 * @param colony  the colony it belongs to
 * @param name    what the colony calls it, cleaned
 * @param trade   the trade that works in it; only for {@link Purpose#WORK}
 * @param levels  the packed plans, level I first
 * @param retired deleted while it still stood: gone from every list, kept for the buildings that use it
 */
public record Design(long number, UUID colony, String name, Purpose purpose, Optional<Identifier> trade,
        List<byte[]> levels, boolean retired) {

    /** Most levels of one building. */
    public static final int MAX_LEVELS = 3;

    /** What a design is for. */
    public enum Purpose {
        HOME, WORK, SOCIAL;

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** The purpose called {@code id}, or null. */
        @Nullable
        public static Purpose byId(@Nullable String id) {
            for (Purpose purpose : values()) {
                if (purpose.id().equals(id)) {
                    return purpose;
                }
            }
            return null;
        }

        static final Codec<Purpose> CODEC = Codec.STRING.comapFlatMap(id -> {
            Purpose purpose = byId(id);
            return purpose == null ? DataResult.error(() -> "unknown purpose") : DataResult.success(purpose);
        }, Purpose::id);
    }

    private static final Codec<byte[]> BYTES = Codec.BYTE_BUFFER.xmap(buffer -> {
        ByteBuffer from = buffer.duplicate();
        byte[] out = new byte[from.remaining()];
        from.get(out);
        return out;
    }, ByteBuffer::wrap);

    static final Codec<Design> CODEC = RecordCodecBuilder.<Design>create(in -> in.group(
            Codec.LONG.fieldOf("number").forGetter(Design::number),
            Colony.UUID_CODEC.fieldOf("colony").forGetter(Design::colony),
            Codec.STRING.fieldOf("name").forGetter(Design::name),
            Purpose.CODEC.fieldOf("purpose").forGetter(Design::purpose),
            Identifier.CODEC.optionalFieldOf("trade").forGetter(Design::trade),
            BYTES.listOf().fieldOf("levels").forGetter(Design::levels),
            Codec.BOOL.optionalFieldOf("retired", false).forGetter(Design::retired)
    ).apply(in, Design::new)).flatXmap(Design::checked, Design::checked);

    public Design {
        name = Plan.cleanName(name);
        levels = List.copyOf(levels);
    }

    private static DataResult<Design> checked(Design design) {
        return design.number <= 0 || design.levels.isEmpty() || design.levels.size() > MAX_LEVELS
                || design.trade.isPresent() != (design.purpose == Purpose.WORK)
                ? DataResult.error(() -> "not a design") : DataResult.success(design);
    }

    /** The blueprint id of a level, counted from 1. */
    public Identifier id(int level) {
        return Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID,
                DesignBlueprints.PATH + this.number + "/" + level);
    }

    /** The plan of a level, counted from 1; null when it cannot be read. */
    @Nullable
    public Plan plan(int level) {
        return level < 1 || level > this.levels.size() ? null
                : PlanCode.unpack(this.levels.get(level - 1), PlanLimits.LARGEST).plan();
    }

    Design withLevel(byte[] packed) {
        List<byte[]> more = new ArrayList<>(this.levels);
        more.add(packed);
        return new Design(this.number, this.colony, this.name, this.purpose, this.trade, more, this.retired);
    }

    Design withoutTopLevel() {
        return new Design(this.number, this.colony, this.name, this.purpose, this.trade,
                this.levels.subList(0, this.levels.size() - 1), this.retired);
    }

    Design withName(String newName) {
        return new Design(this.number, this.colony, newName, this.purpose, this.trade, this.levels, this.retired);
    }

    Design retire() {
        return new Design(this.number, this.colony, this.name, this.purpose, this.trade, this.levels, true);
    }
}
