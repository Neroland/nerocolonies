package za.co.neroland.nerocolonies.content;

import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

/**
 * One <b>machine preset</b> file (since 1.14.0), loaded from
 * {@code data/<ns>/nerocolonies/machine_presets/<path>.json}: the settings a machine gets when a player puts a
 * Machine Tag on it, so one click is usually enough. The player can change every setting afterwards.
 *
 * <pre>{@code
 * {
 *   "machines": [
 *     {
 *       "block": "examplemod:grinder",
 *       "inputs": [ { "tag": "c:raw_materials/iron", "keep": 8, "reserve": 16 } ],
 *       "fuel":   [ { "tag": "minecraft:coals", "keep": 8, "reserve": 16 } ],
 *       "input_face": "any", "fuel_face": "any", "output_face": "any",
 *       "output": true,
 *       "power": true
 *     }
 *   ]
 * }
 * }</pre>
 *
 * <p>Any mod may ship one for its own machines; a preset in the machine's own namespace wins over the one
 * NeroColonies ships. The rules are in {@link MachinePresetRules}.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> content, nothing player-shaped.
 *
 * @param id       the file-derived id
 * @param machines one preset per machine block
 */
public record MachinePreset(Identifier id, List<Machine> machines) {

    public static final Identifier UNNAMED = Identifier.fromNamespaceAndPath("nerocolonies", "unnamed_preset");

    public MachinePreset {
        id = id == null ? UNNAMED : id;
        machines = machines == null ? List.of() : List.copyOf(machines);
    }

    /**
     * The settings for one machine block.
     *
     * @param block      the machine's block id
     * @param inputs     what it works on, each with how many to keep in it and how many storage keeps back
     * @param fuel       what it burns
     * @param inputFace  the side inputs go in through
     * @param fuelFace   the side fuel goes in through
     * @param outputFace the side its products come out through
     * @param output     whether products are taken out
     * @param power      whether the colony's shared power feeds it
     * @param budget     the most items moved in and out of it in one colony cycle
     */
    public record Machine(Identifier block, List<TendingDefinition.Stock> inputs, List<TendingDefinition.Stock> fuel,
            String inputFace, String fuelFace, String outputFace, boolean output, boolean power, int budget) {

        public static final Codec<Machine> CODEC = RecordCodecBuilder.<Machine>mapCodec(inst -> inst.group(
                Identifier.CODEC.fieldOf("block").forGetter(Machine::block),
                TendingDefinition.Stock.CODEC.listOf().optionalFieldOf("inputs", List.of()).forGetter(Machine::inputs),
                TendingDefinition.Stock.CODEC.listOf().optionalFieldOf("fuel", List.of()).forGetter(Machine::fuel),
                Codec.STRING.optionalFieldOf("input_face", TendingRules.DEFAULT_INPUT_FACE)
                        .forGetter(Machine::inputFace),
                Codec.STRING.optionalFieldOf("fuel_face", TendingRules.DEFAULT_FUEL_FACE)
                        .forGetter(Machine::fuelFace),
                Codec.STRING.optionalFieldOf("output_face", TendingRules.DEFAULT_OUTPUT_FACE)
                        .forGetter(Machine::outputFace),
                Codec.BOOL.optionalFieldOf("output", true).forGetter(Machine::output),
                Codec.BOOL.optionalFieldOf("power", true).forGetter(Machine::power),
                Codec.INT.optionalFieldOf("budget", MachinePresetRules.DEFAULT_BUDGET).forGetter(Machine::budget)
        ).apply(inst, Machine::new)).codec();

        public Machine {
            inputs = inputs == null ? List.of() : List.copyOf(inputs);
            fuel = fuel == null ? List.of() : List.copyOf(fuel);
        }
    }

    public static final Codec<MachinePreset> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Identifier.CODEC.optionalFieldOf("id", UNNAMED).forGetter(MachinePreset::id),
            Machine.CODEC.listOf().fieldOf("machines").forGetter(MachinePreset::machines)
    ).apply(inst, MachinePreset::new));

    public MachinePreset withId(Identifier newId) {
        return new MachinePreset(newId, this.machines);
    }
}
