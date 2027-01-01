package za.co.neroland.nerocolonies.colony.machines;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.MachineTending;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;

/**
 * The world side of tagged machines (since 1.14.0): which ones count right now, and the upkeep that takes a tag
 * off once its machine is gone. Moving the items is {@link MachineTending}'s work, the same as for the colony's
 * own machines.
 */
public final class TaggedMachines {

    private TaggedMachines() {
    }

    /**
     * The machines the colony looks after for its players, or none while the setting is off. The same list object
     * is returned until something changes.
     */
    public static List<TaggedMachine> active(@Nullable MinecraftServer server, UUID colonyId) {
        return server == null || !NeroColoniesConfig.PLAYER_MACHINES.get() ? List.of() : MachineTags.get(server).of(colonyId);
    }

    /** How many machines wear a tag, switched off or not. */
    public static int count(MinecraftServer server, UUID colonyId) {
        return MachineTags.get(server).of(colonyId).size();
    }

    /**
     * Once a colony cycle: drops the tag of a machine that left the claim, was broken or changed, or now belongs
     * to one of the colony's own buildings. A machine in an unloaded chunk keeps its tag, and no chunk is loaded.
     */
    public static void upkeep(ServerLevel level, Colony colony) {
        MachineTags tags = MachineTags.get(level.getServer());
        List<TaggedMachine> all = tags.of(colony.colonyId());
        if (all.isEmpty() || !level.dimension().equals(colony.dimension())) {
            return;
        }
        Set<BlockPos> own = new HashSet<>();
        for (MachineTending.Machine machine : MachineTending.machinesOf(level, colony)) {
            if (!machine.tagged()) {
                own.add(machine.pos());
            }
        }
        for (TaggedMachine machine : all) {
            if (!colony.contains(machine.pos()) || own.contains(machine.pos()) || gone(level, machine)) {
                tags.remove(colony.colonyId(), machine.pos());
            }
        }
    }

    /** Whether something else stands where the machine stood. Always false in an unloaded chunk. */
    static boolean gone(ServerLevel level, TaggedMachine machine) {
        return level.isLoaded(machine.pos()) && !machine.block().equals(
                BuiltInRegistries.BLOCK.getKey(level.getBlockState(machine.pos()).getBlock()));
    }
}
