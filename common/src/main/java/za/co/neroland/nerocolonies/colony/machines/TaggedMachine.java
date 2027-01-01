package za.co.neroland.nerocolonies.colony.machines;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.content.ItemTarget;
import za.co.neroland.nerocolonies.content.MachinePreset;
import za.co.neroland.nerocolonies.content.MachinePresetRules;
import za.co.neroland.nerocolonies.content.TendingDefinition;
import za.co.neroland.nerocolonies.content.TendingRules;

/**
 * A machine a player built inside the claim and put a Machine Tag on (since 1.14.0), with the settings that say
 * how the colony looks after it. Immutable: every change makes a new one.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> a block in the world and item ids. Who tagged it is never kept.
 *
 * @param pos        where it stands
 * @param block      the block that stood there when it was tagged; anything else there drops the tag
 * @param lines      what to keep in it
 * @param inputFace  the side inputs go in through
 * @param fuelFace   the side fuel goes in through
 * @param outputFace the side products come out through
 * @param output     whether products are taken out
 * @param power      whether the colony's shared power feeds it
 * @param budget     the most items moved in and out of it in one colony cycle
 */
public record TaggedMachine(BlockPos pos, Identifier block, List<Line> lines, String inputFace, String fuelFace,
        String outputFace, boolean output, boolean power, int budget) {

    /**
     * One thing to keep in the machine.
     *
     * @param target  the item or tag
     * @param fuel    whether it goes in as fuel (through the fuel side)
     * @param keep    how many to keep in the machine
     * @param reserve how many colony storage keeps back
     */
    public record Line(ItemTarget target, boolean fuel, int keep, int reserve) {

        static final Codec<Line> CODEC = RecordCodecBuilder.create(in -> in.group(
                ItemTarget.CODEC.fieldOf("target").forGetter(Line::target),
                Codec.BOOL.optionalFieldOf("fuel", false).forGetter(Line::fuel),
                Codec.INT.optionalFieldOf("keep", 1).forGetter(Line::keep),
                Codec.INT.optionalFieldOf("reserve", 0).forGetter(Line::reserve)
        ).apply(in, Line::new));

        public Line {
            target = new ItemTarget(target.item(), target.tag(), 1);
            keep = Math.clamp(keep, 1, TendingRules.MAX_KEEP);
            reserve = Math.clamp(reserve, 0, TendingRules.MAX_RESERVE);
        }
    }

    public static final Codec<TaggedMachine> CODEC = RecordCodecBuilder.create(in -> in.group(
            BlockPos.CODEC.fieldOf("pos").forGetter(TaggedMachine::pos),
            Identifier.CODEC.fieldOf("block").forGetter(TaggedMachine::block),
            Line.CODEC.listOf().optionalFieldOf("lines", List.of()).forGetter(TaggedMachine::lines),
            Codec.STRING.optionalFieldOf("input_face", TendingRules.ANY).forGetter(TaggedMachine::inputFace),
            Codec.STRING.optionalFieldOf("fuel_face", TendingRules.ANY).forGetter(TaggedMachine::fuelFace),
            Codec.STRING.optionalFieldOf("output_face", TendingRules.ANY).forGetter(TaggedMachine::outputFace),
            Codec.BOOL.optionalFieldOf("output", false).forGetter(TaggedMachine::output),
            Codec.BOOL.optionalFieldOf("power", false).forGetter(TaggedMachine::power),
            Codec.INT.optionalFieldOf("budget", MachinePresetRules.DEFAULT_BUDGET).forGetter(TaggedMachine::budget)
    ).apply(in, TaggedMachine::new));

    public TaggedMachine {
        pos = pos.immutable();
        lines = lines.size() > MachinePresetRules.MAX_LINES
                ? List.copyOf(lines.subList(0, MachinePresetRules.MAX_LINES)) : List.copyOf(lines);
        inputFace = side(inputFace);
        fuelFace = side(fuelFace);
        outputFace = side(outputFace);
        budget = TendingRules.clampBudget(budget);
    }

    private static String side(@Nullable String text) {
        String face = TendingRules.face(text);
        return face == null ? TendingRules.ANY : face;
    }

    /** A machine as it is just after tagging: its preset's settings, or nothing set up when it has none. */
    public static TaggedMachine fresh(BlockPos pos, Identifier block, @Nullable MachinePreset.Machine preset) {
        if (preset == null) {
            return new TaggedMachine(pos, block, List.of(), TendingRules.ANY, TendingRules.ANY, TendingRules.ANY,
                    false, true, MachinePresetRules.DEFAULT_BUDGET);
        }
        List<Line> lines = new ArrayList<>();
        preset.inputs().forEach(stock -> lines.add(new Line(stock.target(), false, stock.keep(), stock.reserve())));
        preset.fuel().forEach(stock -> lines.add(new Line(stock.target(), true, stock.keep(), stock.reserve())));
        return new TaggedMachine(pos, block, lines, preset.inputFace(), preset.fuelFace(), preset.outputFace(),
                preset.output(), preset.power(), preset.budget());
    }

    /** Whether items move in or out of it at all. */
    public boolean tended() {
        return this.output || !this.lines.isEmpty();
    }

    /** The same settings in the shape the colony's own machines use, so both are looked after by one code. */
    public TendingDefinition.Machine rule() {
        List<TendingDefinition.Stock> inputs = new ArrayList<>();
        List<TendingDefinition.Stock> fuel = new ArrayList<>();
        for (Line line : this.lines) {
            (line.fuel() ? fuel : inputs).add(new TendingDefinition.Stock(line.target(), line.keep(), line.reserve(),
                    Optional.of(line.fuel() ? this.fuelFace : this.inputFace)));
        }
        return new TendingDefinition.Machine(this.block, inputs, fuel, List.of(), Optional.of(this.outputFace),
                this.budget);
    }

    // --- changes ------------------------------------------------------------------------

    /**
     * Sets what to keep of one item. A line with the same item changes; {@code keep} 0 takes it off.
     *
     * @return the changed machine, or null when it has no room for another line
     */
    @Nullable
    public TaggedMachine line(ItemTarget target, boolean fuel, int keep, int reserve) {
        List<Line> next = new ArrayList<>(this.lines);
        int at = -1;
        for (int i = 0; i < next.size(); i++) {
            if (next.get(i).target().label().equals(target.label())) {
                at = i;
            }
        }
        if (keep <= 0) {
            if (at >= 0) {
                next.remove(at);
            }
        } else if (at >= 0) {
            next.set(at, new Line(target, fuel, keep, reserve));
        } else if (next.size() >= MachinePresetRules.MAX_LINES) {
            return null;
        } else {
            next.add(new Line(target, fuel, keep, reserve));
        }
        return new TaggedMachine(this.pos, this.block, next, this.inputFace, this.fuelFace, this.outputFace,
                this.output, this.power, this.budget);
    }

    /** The three things a side can be set for. */
    public enum Role {
        INPUT, FUEL, OUTPUT
    }

    public String face(Role role) {
        return switch (role) {
            case INPUT -> this.inputFace;
            case FUEL -> this.fuelFace;
            case OUTPUT -> this.outputFace;
        };
    }

    public TaggedMachine withFace(Role role, String face) {
        return new TaggedMachine(this.pos, this.block, this.lines, role == Role.INPUT ? face : this.inputFace,
                role == Role.FUEL ? face : this.fuelFace, role == Role.OUTPUT ? face : this.outputFace, this.output,
                this.power, this.budget);
    }

    public TaggedMachine withOutput(boolean on) {
        return new TaggedMachine(this.pos, this.block, this.lines, this.inputFace, this.fuelFace, this.outputFace, on,
                this.power, this.budget);
    }

    public TaggedMachine withPower(boolean on) {
        return new TaggedMachine(this.pos, this.block, this.lines, this.inputFace, this.fuelFace, this.outputFace,
                this.output, on, this.budget);
    }
}
