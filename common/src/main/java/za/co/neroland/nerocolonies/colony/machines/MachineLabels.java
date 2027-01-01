package za.co.neroland.nerocolonies.colony.machines;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.entity.MachineTagEntity;
import za.co.neroland.nerocolonies.registry.NeroColoniesItems;

/**
 * Shows the tags over the tagged machines near a player who holds a Machine Tag (since 1.14.0). Nothing of it is
 * saved: the pictures go by themselves once nobody near holds the tag.
 */
public final class MachineLabels {

    private static final int EVERY_TICKS = 10;
    private static final double RANGE = 32.0D;

    private record Spot(ResourceKey<Level> dimension, BlockPos pos) {
    }

    private static final Map<Spot, MachineTagEntity> SHOWN = new HashMap<>();

    private MachineLabels() {
    }

    /** Called every game tick by the colony's beacon; looks around only now and then. */
    public static void tick(ServerLevel level, Colony colony) {
        if (level.getGameTime() % EVERY_TICKS != 0) {
            return;
        }
        List<ServerPlayer> holders = null;
        for (ServerPlayer player : level.players()) {
            if (player.getMainHandItem().is(NeroColoniesItems.MACHINE_TAG.get())
                    || player.getOffhandItem().is(NeroColoniesItems.MACHINE_TAG.get())) {
                holders = holders == null ? new ArrayList<>() : holders;
                holders.add(player);
            }
        }
        if (holders == null) {
            return;
        }
        SHOWN.values().removeIf(Entity::isRemoved);
        for (TaggedMachine machine : MachineTags.get(level.getServer()).of(colony.colonyId())) {
            BlockPos pos = machine.pos();
            if (holders.stream().anyMatch(player -> pos.closerToCenterThan(player.position(), RANGE))
                    && level.isLoaded(pos) && !TaggedMachines.gone(level, machine)) {
                show(level, new Spot(level.dimension(), pos),
                        MachineView.read(level, colony, machine).status().light());
            }
        }
    }

    private static void show(ServerLevel level, Spot spot, MachineRules.Light light) {
        MachineTagEntity shown = SHOWN.get(spot);
        if (shown != null) {
            shown.show(light);
            return;
        }
        MachineTagEntity fresh = MachineTagEntity.create(level, spot.pos(), light);
        if (level.addFreshEntity(fresh)) {
            SHOWN.put(spot, fresh);
        }
    }

    /** A tag was taken off: its picture goes at once. */
    static void hide(ServerLevel level, BlockPos pos) {
        MachineTagEntity shown = SHOWN.remove(new Spot(level.dimension(), pos));
        if (shown != null) {
            shown.discard();
        }
    }

    /** The server stopped. */
    public static void clear() {
        SHOWN.clear();
    }
}
