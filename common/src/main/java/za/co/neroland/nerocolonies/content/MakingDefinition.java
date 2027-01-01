package za.co.neroland.nerocolonies.content;

import java.util.List;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

/**
 * One <b>making</b> file (since 1.13.0), loaded from {@code data/<ns>/nerocolonies/making/<path>.json}: what the
 * Nerans of one trade can make in some buildings when a colony has an order for it.
 *
 * <pre>{@code
 * {
 *   "buildings": ["nerocolonies:toolsmiths_forge"],
 *   "trade": "nerocolonies:toolsmith",
 *   "crafts": ["minecraft:iron_pickaxe", "#minecraft:planks"],
 *   "smelts": ["minecraft:iron_ingot"],
 *   "makes": [
 *     {
 *       "inputs": [ { "item": "examplemod:plate", "count": 2 }, { "tag": "c:dusts/redstone" } ],
 *       "output": { "item": "examplemod:circuit", "count": 1 },
 *       "energy": 400
 *     }
 *   ]
 * }
 * }</pre>
 *
 * <p>{@code crafts} and {@code smelts} name results only: what they cost is read from the server's own crafting
 * and smelting recipes, so a changed recipe changes the colony's cost with it. {@code makes} is for machine-style
 * recipes, which the file spells out. An item that is not in the game is skipped without a word, so one file can
 * name things of several mods. The rules a file must keep are in {@link MakingRules}.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> content, nothing player-shaped.
 *
 * @param id        the file-derived id
 * @param buildings where the work is done: the file's own namespace, or {@code nerocolonies}
 * @param trade     the trade that does it; the buildings open places for it
 * @param crafts    results of crafting recipes, as {@code id} or {@code #tag}
 * @param smelts    results of furnace recipes, as {@code id} or {@code #tag}
 * @param makes     recipes the file spells out
 */
public record MakingDefinition(Identifier id, List<Identifier> buildings, Identifier trade, List<ItemTarget> crafts,
        List<ItemTarget> smelts, List<Make> makes) {

    public static final Identifier UNNAMED = Identifier.fromNamespaceAndPath("nerocolonies", "unnamed_making");

    /** An item id, or a tag with a leading {@code #}. */
    static final Codec<ItemTarget> NAME = Codec.STRING.comapFlatMap(MakingDefinition::parse, ItemTarget::label);

    /** One recipe the file spells out. */
    public record Make(List<ItemTarget> inputs, ItemAmount output, long energy) {

        static final Codec<Make> CODEC = RecordCodecBuilder.create(in -> in.group(
                ItemTarget.CODEC.listOf().fieldOf("inputs").forGetter(Make::inputs),
                ItemAmount.CODEC.fieldOf("output").forGetter(Make::output),
                Codec.LONG.optionalFieldOf("energy", 0L).forGetter(Make::energy)
        ).apply(in, Make::new));

        public Make {
            inputs = List.copyOf(inputs);
        }
    }

    /** Decodes everything but the id, which comes from the file path. */
    public static final Codec<MakingDefinition> CODEC = RecordCodecBuilder.create(in -> in.group(
            Identifier.CODEC.listOf().fieldOf("buildings").forGetter(MakingDefinition::buildings),
            Identifier.CODEC.fieldOf("trade").forGetter(MakingDefinition::trade),
            NAME.listOf().optionalFieldOf("crafts", List.of()).forGetter(MakingDefinition::crafts),
            NAME.listOf().optionalFieldOf("smelts", List.of()).forGetter(MakingDefinition::smelts),
            Make.CODEC.listOf().optionalFieldOf("makes", List.of()).forGetter(MakingDefinition::makes)
    ).apply(in, (buildings, trade, crafts, smelts, makes) ->
            new MakingDefinition(UNNAMED, buildings, trade, crafts, smelts, makes)));

    public MakingDefinition {
        buildings = List.copyOf(buildings);
        crafts = List.copyOf(crafts);
        smelts = List.copyOf(smelts);
        makes = List.copyOf(makes);
    }

    public MakingDefinition withId(Identifier newId) {
        return new MakingDefinition(newId, this.buildings, this.trade, this.crafts, this.smelts, this.makes);
    }

    private static DataResult<ItemTarget> parse(String text) {
        boolean tag = text.startsWith("#");
        Identifier id = Identifier.tryParse(tag ? text.substring(1) : text);
        if (id == null) {
            return DataResult.error(() -> "'" + text + "' is not an item id or #tag");
        }
        return DataResult.success(tag ? new ItemTarget(Optional.empty(), Optional.of(id), 1)
                : new ItemTarget(Optional.of(id), Optional.empty(), 1));
    }
}
