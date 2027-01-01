package za.co.neroland.nerocolonies.colony.trade;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import za.co.neroland.nerocolonies.data.LenientCodecs;

/**
 * An expedition that is away (since 1.10.0). Everybody in it comes home; how it goes only decides what they
 * bring.
 *
 * @param tool     the tool they took, which comes back worn
 * @param departed the overworld time they left
 * @param returns  the overworld time they are due
 */
public record Expedition(long id, ExpeditionKind kind, List<Traveller> party, List<ItemStack> tool, long departed,
        long returns) {

    static final Codec<Expedition> CODEC = RecordCodecBuilder.create(in -> in.group(
            Codec.LONG.fieldOf("id").forGetter(Expedition::id),
            Codec.STRING.xmap(id -> {
                ExpeditionKind kind = ExpeditionKind.byId(id);
                return kind == null ? ExpeditionKind.FORAGE : kind;
            }, ExpeditionKind::id).fieldOf("kind").forGetter(Expedition::kind),
            LenientCodecs.list(Traveller.CODEC, "traveller").fieldOf("party").forGetter(Expedition::party),
            LenientCodecs.list(() -> ItemStack.CODEC, "expedition tool").optionalFieldOf("tool", List.of())
                    .forGetter(Expedition::tool),
            Codec.LONG.fieldOf("departed").forGetter(Expedition::departed),
            Codec.LONG.fieldOf("returns").forGetter(Expedition::returns)
    ).apply(in, Expedition::new));

    /**
     * What a Neran is while away: the same things the entity saves, so the one who comes home is the one who
     * left.
     *
     * @param name a name from the language file's pool (its key), or the text on its name tag
     * @param before the entity it was before it left, so what the School knows of it finds it again (2.0.0)
     */
    public record Traveller(Optional<Identifier> profession, int xp, boolean founder, long arrivedAt, String name,
            Optional<UUID> before) {

        public Traveller(Optional<Identifier> profession, int xp, boolean founder, long arrivedAt, String name) {
            this(profession, xp, founder, arrivedAt, name, Optional.empty());
        }

        static final Codec<Traveller> CODEC = RecordCodecBuilder.create(in -> in.group(
                Identifier.CODEC.optionalFieldOf("profession").forGetter(Traveller::profession),
                Codec.INT.optionalFieldOf("xp", 0).forGetter(Traveller::xp),
                Codec.BOOL.optionalFieldOf("founder", false).forGetter(Traveller::founder),
                Codec.LONG.optionalFieldOf("arrived", 0L).forGetter(Traveller::arrivedAt),
                Codec.STRING.optionalFieldOf("name", "").forGetter(Traveller::name),
                UUIDUtil.STRING_CODEC.optionalFieldOf("before").forGetter(Traveller::before)
        ).apply(in, Traveller::new));
    }
}
