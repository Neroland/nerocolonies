package za.co.neroland.nerocolonies.link;

import java.util.List;
import java.util.UUID;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.visitors.InnView;

/**
 * The Inn for the companion app (schema 5, since 2.0.0): the {@code visitors} section. Counts only: no guest is
 * named and nobody can be told apart by it. Who moves in is decided in the game.
 */
final class ColonyLinkVisitors {

    private ColonyLinkVisitors() {
    }

    /** One row per colony. */
    static JsonObject visitors(MinecraftServer server, UUID playerId, List<Colony> colonies) {
        JsonArray rows = new JsonArray();
        for (Colony colony : colonies) {
            JsonObject row = ColonyLinkSections.row(server, colony, playerId);
            ServerLevel level = server.getLevel(colony.dimension());
            if (level != null) {
                fill(row, InnView.of(level, colony, false));
            }
            rows.add(row);
        }
        return ColonyLinkSections.wrap(server, playerId, rows);
    }

    /** What one Inn says. */
    static void fill(JsonObject row, InnView view) {
        row.addProperty("enabled", view.enabled());
        row.addProperty("level", view.level());
        row.addProperty("room", view.room());
        row.addProperty("innkeeper", view.host());
        row.addProperty("fame", view.fame());
        row.addProperty("guests", view.guests().size());
        row.addProperty("asking", view.guests().stream().filter(one -> !one.asks().isEmpty()).count());
        row.addProperty("came", view.came());
        row.addProperty("stayed", view.stayed());
        row.addProperty("coins", view.coins());
        row.addProperty("parcels", view.parcels());
    }
}
