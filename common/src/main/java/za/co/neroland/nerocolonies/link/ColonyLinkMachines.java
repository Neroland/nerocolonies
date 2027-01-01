package za.co.neroland.nerocolonies.link;

import java.util.List;
import java.util.UUID;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.machines.MachineTags;
import za.co.neroland.nerocolonies.colony.machines.MachineView;
import za.co.neroland.nerocolonies.colony.machines.TaggedMachine;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;

/**
 * The {@code machines} section (schema 5, 1.14.0): the machines a colony looks after because somebody tagged
 * them. Each is named by its block and never by its place, and nothing says who tagged it.
 */
final class ColonyLinkMachines {

    private ColonyLinkMachines() {
    }

    /** One row per colony. */
    static JsonObject machines(MinecraftServer server, UUID playerId, List<Colony> colonies) {
        JsonArray rows = new JsonArray();
        for (Colony colony : colonies) {
            JsonObject row = ColonyLinkSections.row(server, colony, playerId);
            row.addProperty("enabled", NeroColoniesConfig.PLAYER_MACHINES.get());
            row.addProperty("limit", NeroColoniesConfig.MAX_TAGGED_MACHINES.get());
            JsonArray machines = new JsonArray();
            ServerLevel level = server.getLevel(colony.dimension());
            if (level != null) {
                for (TaggedMachine machine : MachineTags.get(server).of(colony.colonyId())) {
                    machines.add(machine(MachineView.of(level, colony, machine, false)));
                }
            }
            row.add("machines", machines);
            rows.add(row);
        }
        return ColonyLinkSections.wrap(server, playerId, rows);
    }

    /** One machine. */
    static JsonObject machine(MachineView view) {
        JsonObject out = new JsonObject();
        out.addProperty("block", view.block().toString());
        out.addProperty("name_key", "block." + view.block().getNamespace() + "."
                + view.block().getPath().replace('/', '.'));
        out.addProperty("status", view.status());
        if (!view.waiting().isEmpty()) {
            out.addProperty("waiting_for", view.waiting());
        }
        out.addProperty("products_taken", view.output());
        out.addProperty("colony_power", view.power() && view.energy());
        JsonArray keeps = new JsonArray();
        for (MachineView.Line line : view.lines()) {
            JsonObject entry = new JsonObject();
            entry.addProperty("item", line.target());
            entry.addProperty("fuel", line.fuel());
            entry.addProperty("inside", line.inside());
            entry.addProperty("keep", line.keep());
            entry.addProperty("reserve", line.reserve());
            entry.addProperty("stored", line.stored());
            keeps.add(entry);
        }
        out.add("keeps", keeps);
        return out;
    }
}
