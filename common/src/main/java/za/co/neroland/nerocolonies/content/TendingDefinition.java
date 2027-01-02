package za.co.neroland.nerocolonies.content;

import java.util.List;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

/**
 * One <b>tending</b> file (since 1.0.0), loaded from {@code data/<ns>/nerocolonies/tending/<path>.json}: which
 * mod buildings have machines a colony keeps running, and how. Engineers walk inputs and fuel from colony storage
 * to each machine and walk what it made back to a box; when no Engineer has tended a machine lately, the colony
 * cycle moves the same items directly.
 *
 * <pre>{@code
 * {
 *   "buildings": ["examplemod:workshop_1", "examplemod:workshop_2"],
 *   "machines": [
 *     {
 *       "block": "examplemod:grinder",
 *       "inputs": [ { "item": "minecraft:raw_iron", "keep": 16, "reserve": 8 } ],
 *       "fuel":   [ { "tag": "minecraft:coals", "keep": 8, "reserve": 4 } ],
 *       "outputs": [ { "tag": "c:dusts" } ],
 *       "budget": 32
 *     },
 *     { "block": "examplemod:battery", "power": { "share": 4000 } }
 *   ]
 * }
 * }</pre>
 *
 * <p>A rule may also mark its block as a <b>power source</b> ({@code "power": {"share": N}}): each
 * colony cycle the colony draws up to {@code N} energy from it, through Neroland Core's shared energy
 * capability, and shares it with the energy-taking blocks of its other buildings and its oxygen generators
 * ({@code colony/ColonyPower}). A rule may be a power source only, with no item lines; such a rule is never
 * tended for items. A file without the field is unchanged.
 *
 * <p>A tending file is not a field on {@link Blueprint}, and it adds nothing to the colony record: which cells
 * are machines comes from the building's own blueprint (every cell whose block is the rule's {@code block}).
 * Tending only moves items into and out of the machine's inventory through the faces the machine itself
 * offers; it never opens a menu, never breaks, replaces or rotates the machine and never touches a block a
 * player placed. The rules a file must keep are in {@link TendingRules}; a file that breaks them is dropped by
 * the content load with a reason.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> content, nothing player-shaped.
 *
 * @param id        the file-derived id
 * @param buildings the blueprints whose machines are tended, in the file's own namespace
 * @param machines  one rule per machine block
 */
public record TendingDefinition(Identifier id, List<Identifier> buildings, List<Machine> machines) {

    public static final Identifier UNNAMED = Identifier.fromNamespaceAndPath("nerocolonies", "unnamed_tending");

    public TendingDefinition {
        id = id == null ? UNNAMED : id;
        buildings = buildings == null ? List.of() : List.copyOf(buildings);
        machines = machines == null ? List.of() : List.copyOf(machines);
    }

    /**
     * One input or fuel line: what to keep stocked in the machine, and what colony storage keeps back.
     *
     * @param target  the item or tag (its {@code count} is ignored)
     * @param keep    how many to keep stocked in the machine
     * @param reserve how many colony storage always keeps for itself; tending takes only what is above it
     * @param face    the face the items go in through ({@code up}, {@code down}, {@code side} or {@code any}); absent: the
     *                role's default
     */
    public record Stock(ItemTarget target, int keep, int reserve, Optional<String> face) {

        public static final Codec<Stock> CODEC = RecordCodecBuilder.<Stock>mapCodec(inst -> inst.group(
                ItemTarget.MAP_CODEC.forGetter(Stock::target),
                Codec.INT.fieldOf("keep").forGetter(Stock::keep),
                Codec.INT.optionalFieldOf("reserve", 0).forGetter(Stock::reserve),
                Codec.STRING.optionalFieldOf("face").forGetter(Stock::face)
        ).apply(inst, Stock::new)).codec();

        public Stock {
            face = face == null ? Optional.empty() : face;
        }

        /** The face this line goes in through, or {@code fallback} when the file names none. */
        public String faceOr(String fallback) {
            return this.face.orElse(fallback);
        }
    }

    /**
     * A power source (since 1.0.0): energy the colony may draw from the block and share.
     *
     * @param share the most energy drawn from one such block in one colony cycle
     */
    public record Power(long share) {

        public static final Codec<Power> CODEC = RecordCodecBuilder.<Power>mapCodec(inst -> inst.group(
                Codec.LONG.fieldOf("share").forGetter(Power::share)
        ).apply(inst, Power::new)).codec();
    }

    /**
     * The rule for one machine block.
     *
     * @param block      the machine's block id (the file's own namespace, or {@code nerolandcore})
     * @param inputs     what the machine works on
     * @param fuel       what the machine burns
     * @param outputs    what is taken out; empty means anything that is not an input or fuel
     * @param outputFace the face outputs come out through; absent: {@value TendingRules#DEFAULT_OUTPUT_FACE}
     * @param budget     the most items moved in and out of one machine in one colony cycle
     * @param power      present when the block is a power source the colony shares (since 1.0.0)
     */
    public record Machine(Identifier block, List<Stock> inputs, List<Stock> fuel, List<ItemTarget> outputs,
            Optional<String> outputFace, int budget, Optional<Power> power) {

        private static final MapCodec<Machine> MAP_CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
                Identifier.CODEC.fieldOf("block").forGetter(Machine::block),
                Stock.CODEC.listOf().optionalFieldOf("inputs", List.of()).forGetter(Machine::inputs),
                Stock.CODEC.listOf().optionalFieldOf("fuel", List.of()).forGetter(Machine::fuel),
                ItemTarget.CODEC.listOf().optionalFieldOf("outputs", List.of()).forGetter(Machine::outputs),
                Codec.STRING.optionalFieldOf("output_face").forGetter(Machine::outputFace),
                Codec.INT.optionalFieldOf("budget", TendingRules.DEFAULT_BUDGET).forGetter(Machine::budget),
                Power.CODEC.optionalFieldOf("power").forGetter(Machine::power)
        ).apply(inst, Machine::new));

        public static final Codec<Machine> CODEC = MAP_CODEC.codec();

        public Machine {
            inputs = inputs == null ? List.of() : List.copyOf(inputs);
            fuel = fuel == null ? List.of() : List.copyOf(fuel);
            outputs = outputs == null ? List.of() : List.copyOf(outputs);
            outputFace = outputFace == null ? Optional.empty() : outputFace;
            power = power == null ? Optional.empty() : power;
        }

        /** A rule with no power source (the shape of a file without the field). */
        public Machine(Identifier block, List<Stock> inputs, List<Stock> fuel, List<ItemTarget> outputs,
                Optional<String> outputFace, int budget) {
            this(block, inputs, fuel, outputs, outputFace, budget, Optional.empty());
        }

        /** Whether items are tended at this block: it has at least one input, fuel or output line. */
        public boolean tended() {
            return !this.inputs.isEmpty() || !this.fuel.isEmpty() || !this.outputs.isEmpty();
        }

        /** Whether the colony may draw energy from this block (since 1.0.0). */
        public boolean powerSource() {
            return this.power.isPresent();
        }

        /** The power share per colony cycle, or 0 when the block is not a power source. */
        public long share() {
            return this.power.map(Power::share).orElse(0L);
        }

        /** Inputs first, then fuel: every line that is stocked. */
        public List<Stock> stocked() {
            if (this.fuel.isEmpty()) {
                return this.inputs;
            }
            java.util.ArrayList<Stock> all = new java.util.ArrayList<>(this.inputs.size() + this.fuel.size());
            all.addAll(this.inputs);
            all.addAll(this.fuel);
            return List.copyOf(all);
        }

        /** The face a stocked line goes in through. */
        public String faceOf(Stock stock) {
            return stock.faceOr(this.fuel.contains(stock) && !this.inputs.contains(stock)
                    ? TendingRules.DEFAULT_FUEL_FACE : TendingRules.DEFAULT_INPUT_FACE);
        }

        /** The face outputs come out through. */
        public String outputFaceOrDefault() {
            return this.outputFace.orElse(TendingRules.DEFAULT_OUTPUT_FACE);
        }

        /** The budget, clamped to {@code 1..}{@value TendingRules#MAX_BUDGET}. */
        public int clampedBudget() {
            return TendingRules.clampBudget(this.budget);
        }
    }

    public static final Codec<TendingDefinition> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Identifier.CODEC.optionalFieldOf("id", UNNAMED).forGetter(TendingDefinition::id),
            Identifier.CODEC.listOf().fieldOf("buildings").forGetter(TendingDefinition::buildings),
            Machine.CODEC.listOf().fieldOf("machines").forGetter(TendingDefinition::machines)
    ).apply(inst, TendingDefinition::new));

    public TendingDefinition withId(Identifier newId) {
        return new TendingDefinition(newId, this.buildings, this.machines);
    }

    /** The rule for a machine block, if this file has one. */
    public Optional<Machine> machine(Identifier block) {
        for (Machine machine : this.machines) {
            if (machine.block().equals(block)) {
                return Optional.of(machine);
            }
        }
        return Optional.empty();
    }
}
