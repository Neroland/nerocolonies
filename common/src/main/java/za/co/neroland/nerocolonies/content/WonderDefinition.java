package za.co.neroland.nerocolonies.content;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

import za.co.neroland.nerocolonies.colony.ColonyStage;
import za.co.neroland.nerocolonies.colony.ColonyType;

/**
 * One colony <b>wonder</b> (since 0.20.0), loaded from {@code data/<ns>/nerocolonies/wonders/<path>.json}: a
 * great building raised in phases, each phase an ordinary blueprint that replaces the one before it on the same
 * plot.
 *
 * <pre>{@code
 * {
 *   "name": "wonder.nerospace.terraforming_spire",
 *   "phases": ["nerospace:terraforming_spire_1", "nerospace:terraforming_spire_2"],
 *   "min_stage": "thriving",
 *   "colony_types": ["lunar_outpost"],
 *   "effect": {
 *     "type": "terraform",
 *     "phases": [ { "radius": 24, "oxygen_relief": 0.5 }, { "radius": 48, "oxygen_relief": 1.0 } ]
 *   }
 * }
 * }</pre>
 *
 * <p>A wonder is not a field on {@link Blueprint}: its phases are blueprints chained by {@code upgrade_to}, so
 * the building itself goes through the same construction loop, plots and upgrades as every other building.
 * This record only says which chain is a wonder, from what stage, for which colony types, and what each
 * completed phase does. The rules a wonder must keep are in {@link WonderRules}; a file that breaks them is
 * dropped by the content load with a reason.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> content, nothing player-shaped.
 *
 * @param id          the file-derived id
 * @param name        the display-name translation key (blank: {@code wonder.<ns>.<path>})
 * @param phases      the phase blueprints, first to last
 * @param minStage    the colony stage the first phase needs
 * @param colonyTypes the optional {@code colony_types} filter (empty: every colony)
 * @param effect      what each completed phase does, if anything
 */
public record WonderDefinition(
        Identifier id,
        String name,
        List<Identifier> phases,
        ColonyStage minStage,
        List<String> colonyTypes,
        Optional<Effect> effect) {

    public static final Identifier UNNAMED = Identifier.fromNamespaceAndPath("nerocolonies", "unnamed_wonder");

    /** The effect type that pushes a Nerospace terraform overlay out from the wonder. */
    public static final String TERRAFORM = "terraform";

    private static final Codec<ColonyStage> STAGE_CODEC = Codec.STRING.xmap(ColonyStage::parse, ColonyStage::key);

    public WonderDefinition {
        id = id == null ? UNNAMED : id;
        name = name == null ? "" : name;
        phases = phases == null ? List.of() : List.copyOf(phases);
        minStage = minStage == null ? ColonyStage.SETTLED : minStage;
        colonyTypes = colonyTypes == null ? List.of() : List.copyOf(colonyTypes);
        effect = effect == null ? Optional.empty() : effect;
    }

    /**
     * What one completed phase does.
     *
     * @param radius       the terraform overlay's radius in blocks
     * @param oxygenRelief the share of the colony's oxygen demand it lifts, 0 to 1
     * @param stage        the terraform stage the overlay reports (absent: the phase number, at most 3)
     */
    public record Step(int radius, double oxygenRelief, Optional<Integer> stage) {

        public static final Codec<Step> CODEC = RecordCodecBuilder.create(inst -> inst.group(
                Codec.INT.optionalFieldOf("radius", 0).forGetter(Step::radius),
                Codec.DOUBLE.optionalFieldOf("oxygen_relief", 0.0D).forGetter(Step::oxygenRelief),
                Codec.INT.optionalFieldOf("stage").forGetter(Step::stage)
        ).apply(inst, Step::new));

        public Step {
            stage = stage == null ? Optional.empty() : stage;
        }
    }

    /**
     * A wonder's effect: a type and one {@link Step} per phase.
     *
     * @param type  the effect type ({@code terraform}, or {@code nerocolonies:terraform})
     * @param steps one per phase, in phase order
     */
    public record Effect(String type, List<Step> steps) {

        public static final Codec<Effect> CODEC = RecordCodecBuilder.create(inst -> inst.group(
                Codec.STRING.fieldOf("type").forGetter(Effect::type),
                Step.CODEC.listOf().optionalFieldOf("phases", List.of()).forGetter(Effect::steps)
        ).apply(inst, Effect::new));

        public Effect {
            type = type == null ? "" : type;
            steps = steps == null ? List.of() : List.copyOf(steps);
        }

        /** The type without its optional {@code nerocolonies:} prefix, lower case. */
        public String normalisedType() {
            String t = this.type.trim().toLowerCase(Locale.ROOT);
            return t.startsWith("nerocolonies:") ? t.substring("nerocolonies:".length()) : t;
        }

        /** Whether this is the terraform effect. */
        public boolean terraform() {
            return TERRAFORM.equals(normalisedType());
        }
    }

    public static final Codec<WonderDefinition> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Identifier.CODEC.optionalFieldOf("id", UNNAMED).forGetter(WonderDefinition::id),
            Codec.STRING.optionalFieldOf("name", "").forGetter(WonderDefinition::name),
            Identifier.CODEC.listOf().fieldOf("phases").forGetter(WonderDefinition::phases),
            STAGE_CODEC.optionalFieldOf("min_stage", ColonyStage.THRIVING).forGetter(WonderDefinition::minStage),
            Codec.STRING.listOf().optionalFieldOf("colony_types", List.of()).forGetter(WonderDefinition::colonyTypes),
            Effect.CODEC.optionalFieldOf("effect").forGetter(WonderDefinition::effect)
    ).apply(inst, WonderDefinition::new));

    public WonderDefinition withId(Identifier newId) {
        return new WonderDefinition(newId, this.name, this.phases, this.minStage, this.colonyTypes, this.effect);
    }

    /** The same wonder with a cleaned {@code colony_types} filter. */
    public WonderDefinition withColonyTypes(List<String> types) {
        return new WonderDefinition(this.id, this.name, this.phases, this.minStage, types, this.effect);
    }

    /** The same wonder with no effect (an effect type this build does not know is ignored, not fatal). */
    public WonderDefinition withoutEffect() {
        return new WonderDefinition(this.id, this.name, this.phases, this.minStage, this.colonyTypes,
                Optional.empty());
    }

    /** Whether a colony of this type may raise this wonder (the {@code colony_types} filter). */
    public boolean availableTo(ColonyType type) {
        return ColonyType.admits(this.colonyTypes, type);
    }

    /** The display-name translation key. */
    public String nameKey() {
        if (!this.name.isBlank()) {
            return this.name;
        }
        return "wonder." + this.id.getNamespace() + "." + this.id.getPath().replace('/', '.');
    }

    /** How many phases the wonder has. */
    public int phaseCount() {
        return this.phases.size();
    }

    /** The 1-based phase number of {@code blueprint}, or 0 when it is not one of this wonder's phases. */
    public int phaseOf(Identifier blueprint) {
        return this.phases.indexOf(blueprint) + 1;
    }

    /** The step for {@code completed} phases (1-based), or empty for none or no effect. */
    public Optional<Step> step(int completed) {
        if (completed < 1 || this.effect.isEmpty()) {
            return Optional.empty();
        }
        List<Step> steps = this.effect.get().steps();
        return completed > steps.size() ? Optional.empty() : Optional.of(steps.get(completed - 1));
    }

    /** Whether the wonder's effect is the terraform effect. */
    public boolean terraforms() {
        return this.effect.isPresent() && this.effect.get().terraform();
    }
}
