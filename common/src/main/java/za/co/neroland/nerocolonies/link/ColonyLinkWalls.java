package za.co.neroland.nerocolonies.link;

import java.util.List;
import java.util.UUID;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import net.minecraft.server.MinecraftServer;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.walls.WallDesk;
import za.co.neroland.nerocolonies.content.ItemTarget;

/**
 * The {@code walls} section (schema 5, 2.0.0): how much wall each colony has, what the next block lacks and whether
 * the alarm bell rings. Numbers only: never where a wall stands, who rang or who is coming.
 */
final class ColonyLinkWalls {

    private ColonyLinkWalls() {
    }

    /** One row per colony. */
    static JsonObject walls(MinecraftServer server, UUID playerId, List<Colony> colonies) {
        JsonArray rows = new JsonArray();
        for (Colony colony : colonies) {
            JsonObject row = ColonyLinkSections.row(server, colony, playerId);
            fill(row, WallDesk.view(server, colony));
            rows.add(row);
        }
        return ColonyLinkSections.wrap(server, playerId, rows);
    }

    static void fill(JsonObject row, WallDesk.View view) {
        row.addProperty("walls", view.walls());
        row.addProperty("length", view.length());
        row.addProperty("grade", view.grade().isEmpty() ? "none" : view.grade());
        row.addProperty("standing", view.standing());
        row.addProperty("waiting", view.waiting());
        row.addProperty("leaving", view.leaving());
        row.addProperty("gates", view.gates());
        row.addProperty("towers", view.towers());
        row.addProperty("gaps", view.gaps());
        row.addProperty("gates_shut", view.shut());
        if (view.lacks() != null) {
            ItemTarget lacks = view.lacks();
            lacks.item().ifPresent(id -> row.addProperty("lacks", id.toString()));
            lacks.tag().ifPresent(id -> row.addProperty("lacks", "#" + id));
        }
        JsonObject bell = new JsonObject();
        bell.addProperty("bells", view.bells());
        bell.addProperty("ringing", !view.cause().isEmpty());
        if (!view.cause().isEmpty()) {
            bell.addProperty("cause", view.cause());
        }
        row.add("bell", bell);
    }
}
