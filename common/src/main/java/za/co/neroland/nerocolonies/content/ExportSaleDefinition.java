package za.co.neroland.nerocolonies.content;

import java.util.List;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

/**
 * One <b>export sales</b> file (since 0.24.0), loaded from {@code data/<ns>/nerocolonies/export_sales/<path>.json}:
 * which of a mod's buildings sell the colony's export buffer on their own, and how much of it each sale may take.
 * While a colony has at least one finished building the file names, the colony cycle sells up to that building's
 * {@code items_per_sale} export items every {@code exportAutoSaleIntervalCycles} colony cycles, through exactly the
 * same sale as the beacon's Sell button: the same prices, the same payee (the colony's owner), the same currency
 * path. It adds convenience, never income: there is no price field.
 *
 * <pre>{@code
 * {
 *   "buildings": [
 *     { "building": "examplemod:market_1", "items_per_sale": 32 },
 *     { "building": "examplemod:market_2", "items_per_sale": 64 }
 *   ]
 * }
 * }</pre>
 *
 * <p>An export sales file is not a field on {@link Blueprint}, and it adds nothing to the colony record. The rules
 * are {@link ExportSaleRules}; the world side is {@code colony/ExportAutoSale}. A file that breaks a rule is dropped
 * by the content load with a reason.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> content, nothing player-shaped.
 *
 * @param id        the file-derived id
 * @param buildings one entry per selling building
 */
public record ExportSaleDefinition(Identifier id, List<Post> buildings) {

    public static final Identifier UNNAMED = Identifier.fromNamespaceAndPath("nerocolonies", "unnamed_export_sales");

    public ExportSaleDefinition {
        id = id == null ? UNNAMED : id;
        buildings = buildings == null ? List.of() : List.copyOf(buildings);
    }

    /**
     * One selling building.
     *
     * @param building     a mod building of the file's own namespace
     * @param itemsPerSale the most export items one automatic sale takes from the buffer while this building is
     *                     the colony's best selling building, 1 to {@link ExportSaleRules#MAX_ITEMS_PER_SALE}
     */
    public record Post(Identifier building, int itemsPerSale) {

        private static final MapCodec<Post> MAP_CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
                Identifier.CODEC.fieldOf("building").forGetter(Post::building),
                Codec.INT.fieldOf("items_per_sale").forGetter(Post::itemsPerSale)
        ).apply(inst, Post::new));

        public static final Codec<Post> CODEC = MAP_CODEC.codec();
    }

    public static final Codec<ExportSaleDefinition> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Identifier.CODEC.optionalFieldOf("id", UNNAMED).forGetter(ExportSaleDefinition::id),
            Post.CODEC.listOf().fieldOf("buildings").forGetter(ExportSaleDefinition::buildings)
    ).apply(inst, ExportSaleDefinition::new));

    public ExportSaleDefinition withId(Identifier newId) {
        return new ExportSaleDefinition(newId, this.buildings);
    }

    /** The entry for a building, if this file names it. */
    public Optional<Post> post(Identifier building) {
        for (Post post : this.buildings) {
            if (post.building().equals(building)) {
                return Optional.of(post);
            }
        }
        return Optional.empty();
    }
}
