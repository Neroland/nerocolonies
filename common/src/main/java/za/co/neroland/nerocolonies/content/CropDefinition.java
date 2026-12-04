package za.co.neroland.nerocolonies.content;

import java.util.List;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

/**
 * One <b>colony crops</b> file (since 0.23.0), loaded from {@code data/<ns>/nerocolonies/crops/<path>.json}: which
 * crops a mod teaches the colony's Farmers, and which of that mod's buildings bring them. While a colony has at
 * least one finished building the file names, its Farmers sow the listed seeds from colony storage, one per cell,
 * in the resource cells of fields at least {@code min_field_level} big, harvest them when ripe and replant them.
 *
 * <pre>{@code
 * {
 *   "buildings": ["examplemod:seed_house_1", "examplemod:seed_house_2"],
 *   "crops": [
 *     { "seed": "examplemod:star_seed", "crop": "examplemod:star_crop", "min_field_level": 3, "keep": 16 }
 *   ]
 * }
 * }</pre>
 *
 * <p>A crops file is not a field on {@link Blueprint}, and it adds nothing to the colony record. Which cells of a
 * field take a resource crop, and when a cell is replanted with what, is {@link CropRules}; the world side is
 * {@code colony/ColonyCrops} and the Farmer's {@code FieldWork}. A file that breaks a rule is dropped by the content
 * load with a reason.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> content, nothing player-shaped.
 *
 * @param id        the file-derived id
 * @param buildings the mod buildings that bring these crops, in the file's own namespace
 * @param crops     one entry per crop
 */
public record CropDefinition(Identifier id, List<Identifier> buildings, List<Crop> crops) {

    public static final Identifier UNNAMED = Identifier.fromNamespaceAndPath("nerocolonies", "unnamed_crops");

    public CropDefinition {
        id = id == null ? UNNAMED : id;
        buildings = buildings == null ? List.of() : List.copyOf(buildings);
        crops = crops == null ? List.of() : List.copyOf(crops);
    }

    /**
     * One crop.
     *
     * @param seed          the seed item a Farmer plants (the file's own namespace)
     * @param crop          the crop block the seed grows into (the file's own namespace)
     * @param minFieldLevel the smallest field level whose resource cells take this crop, 1 to 3 (default 3)
     * @param keep          how many seeds the colony keeps in storage as its planting reserve: when it holds none
     *                      and nothing is growing, the needs list asks for this many
     */
    public record Crop(Identifier seed, Identifier crop, int minFieldLevel, int keep) {

        private static final MapCodec<Crop> MAP_CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
                Identifier.CODEC.fieldOf("seed").forGetter(Crop::seed),
                Identifier.CODEC.fieldOf("crop").forGetter(Crop::crop),
                Codec.INT.optionalFieldOf("min_field_level", CropRules.DEFAULT_MIN_FIELD_LEVEL)
                        .forGetter(Crop::minFieldLevel),
                Codec.INT.fieldOf("keep").forGetter(Crop::keep)
        ).apply(inst, Crop::new));

        public static final Codec<Crop> CODEC = MAP_CODEC.codec();
    }

    public static final Codec<CropDefinition> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Identifier.CODEC.optionalFieldOf("id", UNNAMED).forGetter(CropDefinition::id),
            Identifier.CODEC.listOf().fieldOf("buildings").forGetter(CropDefinition::buildings),
            Crop.CODEC.listOf().fieldOf("crops").forGetter(CropDefinition::crops)
    ).apply(inst, CropDefinition::new));

    public CropDefinition withId(Identifier newId) {
        return new CropDefinition(newId, this.buildings, this.crops);
    }

    /** The entry for a crop block, if this file lists one. */
    public Optional<Crop> byCrop(Identifier block) {
        for (Crop crop : this.crops) {
            if (crop.crop().equals(block)) {
                return Optional.of(crop);
            }
        }
        return Optional.empty();
    }
}
