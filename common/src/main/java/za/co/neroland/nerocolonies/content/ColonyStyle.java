package za.co.neroland.nerocolonies.content;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

/**
 * A building style, loaded from {@code data/<ns>/nerocolonies/styles/<path>.json}.
 *
 * <h2>The format</h2>
 *
 * <pre>{@code
 * {
 *   "name": "style.mypack.frontier",
 *   "description": "style.mypack.frontier.desc",
 *   "icon": "minecraft:spruce_log",
 *   "buildings": {
 *     "nerocolonies:neran_cottage": { "structure": "mypack:frontier/cottage" },
 *     "nerocolonies:farm_plot": {
 *       "palette": { "#": "minecraft:spruce_planks" },
 *       "layers": [ [ "###" ] ],
 *       "materials": [ { "tag": "minecraft:planks", "count": 3 } ]
 *     }
 *   }
 * }
 * }</pre>
 *
 * <p>A style changes how buildings <em>look</em>, never what they do. Each entry in {@code buildings}
 * names a loaded blueprint and gives it a new layout (a {@code palette} + {@code layers} grid or a
 * {@code structure} file, exactly as a blueprint does) and, optionally, new {@code materials}. Everything
 * else (stage, roles, unlocks, research, upgrades, limits) comes from the blueprint it replaces. A look
 * must keep that blueprint's width and depth, so sites, streets and upgrades work unchanged; height
 * may differ. A blueprint a style does not mention keeps its standard look.
 *
 * <p>{@code name} and {@code description} are translation keys; plain text works too, because a
 * server-only datapack cannot ship a lang file and the client shows the text itself when it has no
 * translation.
 *
 * <p>{@link #variants()} holds the resolved blueprints (the base blueprint with the look applied,
 * still under the base blueprint's id). It is empty until {@link ColonyDefinitions} has validated the
 * style against the loaded blueprints.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> nothing here is player-shaped. A style is content.
 */
public record ColonyStyle(
        Identifier id,
        String name,
        String description,
        Optional<Identifier> icon,
        Map<Identifier, Look> looks,
        Map<Identifier, Blueprint> variants) {

    /** The built-in standard look: the blueprints as shipped. Never a file. */
    public static final Identifier STANDARD = Identifier.fromNamespaceAndPath("nerocolonies", "standard");

    /** Translation key for {@link #STANDARD}'s name. */
    public static final String STANDARD_NAME_KEY = "style.nerocolonies.standard";

    private static final Identifier UNNAMED = Identifier.fromNamespaceAndPath("nerocolonies", "unnamed_style");

    /** One building's new look inside a style. */
    public record Look(Map<Character, String> palette, List<List<String>> layers,
            Optional<Identifier> structure, Optional<List<ItemTarget>> materials) {

        private static final Codec<Character> CHARACTER_CODEC = Codec.STRING.comapFlatMap(
                text -> text.length() == 1
                        ? DataResult.success(text.charAt(0))
                        : DataResult.error(() -> "a palette key must be exactly one character: '" + text + "'"),
                String::valueOf);

        public static final Codec<Look> CODEC = RecordCodecBuilder.<Look>create(inst -> inst.group(
                Codec.unboundedMap(CHARACTER_CODEC, Codec.STRING).optionalFieldOf("palette", Map.of())
                        .forGetter(Look::palette),
                Codec.STRING.listOf().listOf().optionalFieldOf("layers", List.of()).forGetter(Look::layers),
                Identifier.CODEC.optionalFieldOf("structure").forGetter(Look::structure),
                ItemTarget.CODEC.listOf().optionalFieldOf("materials").forGetter(Look::materials)
        ).apply(inst, Look::new)).flatXmap(Look::check, DataResult::success);

        private static DataResult<Look> check(Look look) {
            return look.layers().isEmpty() && look.structure().isEmpty()
                    ? DataResult.error(() -> "a style building needs layers or a structure")
                    : DataResult.success(look);
        }

        public Look {
            palette = palette == null ? Map.of() : Map.copyOf(palette);
            layers = layers == null ? List.of() : List.copyOf(layers);
            structure = structure == null ? Optional.empty() : structure;
            materials = materials == null ? Optional.empty() : materials.map(List::copyOf);
        }

        /** Whether the grid comes from a structure file (layers win when both are given). */
        public boolean usesStructure() {
            return this.layers.isEmpty() && this.structure.isPresent();
        }
    }

    private record Raw(String name, String description, Optional<Identifier> icon,
            Map<Identifier, Look> buildings) {
    }

    private static final Codec<Raw> RAW_CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.STRING.optionalFieldOf("name", "").forGetter(Raw::name),
            Codec.STRING.optionalFieldOf("description", "").forGetter(Raw::description),
            Identifier.CODEC.optionalFieldOf("icon").forGetter(Raw::icon),
            Codec.unboundedMap(Identifier.CODEC, Look.CODEC).optionalFieldOf("buildings", Map.of())
                    .forGetter(Raw::buildings)
    ).apply(inst, Raw::new));

    public static final Codec<ColonyStyle> CODEC = RAW_CODEC.xmap(
            raw -> new ColonyStyle(UNNAMED, raw.name(), raw.description(), raw.icon(), raw.buildings(), Map.of()),
            style -> new Raw(style.name(), style.description(), style.icon(), style.looks()));

    public ColonyStyle {
        name = name == null ? "" : name;
        description = description == null ? "" : description;
        icon = icon == null ? Optional.empty() : icon;
        looks = looks == null ? Map.of() : java.util.Collections.unmodifiableMap(new LinkedHashMap<>(looks));
        variants = variants == null ? Map.of()
                : java.util.Collections.unmodifiableMap(new LinkedHashMap<>(variants));
    }

    public ColonyStyle withId(Identifier newId) {
        return new ColonyStyle(newId, name, description, icon, looks, variants);
    }

    /** The same style with its resolved buildings. */
    public ColonyStyle withVariants(Map<Identifier, Blueprint> resolved) {
        return new ColonyStyle(id, name, description, icon, looks, resolved);
    }

    /** The display name: a translation key, or text shown as written. */
    public String nameKey() {
        return this.name.isBlank()
                ? "style." + this.id.getNamespace() + "." + this.id.getPath().replace('/', '.')
                : this.name;
    }

    /**
     * Applies one look to its base blueprint: the base keeps its id and every gameplay field, and takes
     * the look's grid and, when given, its materials. Fails when the footprint differs. Pure.
     */
    public static DataResult<Blueprint> apply(Blueprint base, Blueprint.Grid grid,
            Optional<List<ItemTarget>> materials) {
        if (grid.width() != base.width() || grid.depth() != base.depth()) {
            return DataResult.error(() -> "is " + grid.width() + " x " + grid.depth() + " but "
                    + base.id() + " is " + base.width() + " x " + base.depth()
                    + "; a style must keep the building's width and depth");
        }
        Blueprint styled = base.withGrid(grid);
        if (materials.isPresent()) {
            styled = styled.withMaterials(materials.get());
        }
        return DataResult.success(styled);
    }
}
