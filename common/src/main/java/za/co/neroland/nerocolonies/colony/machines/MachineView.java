package za.co.neroland.nerocolonies.colony.machines;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyPower;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.colony.MachineTending;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.content.ItemAmount;
import za.co.neroland.nerocolonies.content.TendingDefinition;

/**
 * A tagged machine as its screen, the commands and the companion app show it (since 1.14.0). No player and no
 * position.
 *
 * @param block     the machine's block
 * @param status    a {@link MachineRules.Status} key
 * @param waiting   what it waits for, as an item id or a {@code #tag}, or empty
 * @param container whether it holds items at all
 * @param energy    whether it takes energy
 * @param preset    whether a preset names it, so its settings can be put back
 * @param manage    whether the viewer may change it
 * @param count     how many machines the colony has tagged
 */
public record MachineView(Identifier block, String status, String waiting, List<Line> lines, String inputFace,
        String fuelFace, String outputFace, boolean output, boolean power, boolean container, boolean energy,
        boolean preset, boolean manage, int count, int cap) {

    /**
     * One kind of item it is kept stocked with.
     *
     * @param target  an item id, or a {@code #tag}
     * @param inside  how many it holds now
     * @param stored  how many colony storage holds
     */
    public record Line(String target, boolean fuel, int keep, int reserve, int inside, int stored) {
    }

    /** How a machine is doing, and what it waits for. */
    public record Reading(MachineRules.Status status, String waiting) {
    }

    public MachineView {
        lines = List.copyOf(lines);
    }

    /** The machine's own inventory, or null while it is not loaded, is not there any more or holds no items. */
    private static Container container(ServerLevel level, TaggedMachine machine) {
        return level.isLoaded(machine.pos()) && !TaggedMachines.gone(level, machine)
                && level.getBlockEntity(machine.pos()) instanceof Container container ? container : null;
    }

    /** Only the status, for the light on the tag. */
    public static Reading read(ServerLevel level, Colony colony, TaggedMachine machine) {
        boolean loaded = level.isLoaded(machine.pos());
        Container container = container(level, machine);
        boolean setUp = machine.tended() || machine.power() && loaded && ColonyPower.hasEnergy(level, machine.pos());
        String waiting = "";
        boolean stuck = false;
        if (container != null) {
            MinecraftServer server = level.getServer();
            UUID id = colony.colonyId();
            TendingDefinition.Machine rule = machine.rule();
            for (TaggedMachine.Line line : machine.lines()) {
                String face = line.fuel() ? machine.fuelFace() : machine.inputFace();
                if (MachineTending.countIn(container, line.target(), face) < line.keep()
                        && ColonyStorage.count(server, id, line.target()) <= line.reserve()) {
                    waiting = line.target().label();
                    break;
                }
            }
            ItemStack out = MachineTending.firstOutput(container,
                    new MachineTending.Machine(machine.pos(), rule, true, machine.output()));
            stuck = !out.isEmpty() && !ColonyStorage.fits(server, id, new ItemAmount(
                    BuiltInRegistries.ITEM.getKey(out.getItem()), 1),
                    ColonyStorage.usableSlots(level, colony));
        }
        return new Reading(MachineRules.status(NeroColoniesConfig.PLAYER_MACHINES.get(), loaded, setUp,
                !waiting.isEmpty(), stuck), waiting);
    }

    public static MachineView of(ServerLevel level, Colony colony, TaggedMachine machine, boolean manage) {
        MinecraftServer server = level.getServer();
        Reading reading = read(level, colony, machine);
        Container container = container(level, machine);
        List<Line> lines = new ArrayList<>();
        for (TaggedMachine.Line line : machine.lines()) {
            lines.add(new Line(line.target().label(), line.fuel(), line.keep(), line.reserve(),
                    container == null ? 0 : MachineTending.countIn(container, line.target(),
                            line.fuel() ? machine.fuelFace() : machine.inputFace()),
                    ColonyStorage.count(server, colony.colonyId(), line.target())));
        }
        boolean waiting = reading.status() == MachineRules.Status.WAITING;
        return new MachineView(machine.block(), reading.status().key(), waiting ? reading.waiting() : "", lines,
                machine.inputFace(), machine.fuelFace(), machine.outputFace(), machine.output(), machine.power(),
                container != null, level.isLoaded(machine.pos()) && ColonyPower.hasEnergy(level, machine.pos()),
                ColonyDefinitions.machinePreset(server, machine.block()) != null, manage,
                TaggedMachines.count(server, colony.colonyId()), NeroColoniesConfig.MAX_TAGGED_MACHINES.get());
    }
}
