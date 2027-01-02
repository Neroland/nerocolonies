package za.co.neroland.nerocolonies.link;

import java.util.List;
import java.util.UUID;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import net.minecraft.server.MinecraftServer;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.streets.StreetDesk;
import za.co.neroland.nerocolonies.content.ItemTarget;

/**
 * The {@code streets} section (schema 5, 2.0.0): how much street, bridge and track each colony has, what the next
 * block lacks and how the tram does. Numbers only: never where anything is, and never who rides.
 */
final class ColonyLinkStreets {

    private ColonyLinkStreets() {
    }

    /** One row per colony. */
    static JsonObject streets(MinecraftServer server, UUID playerId, List<Colony> colonies) {
        JsonArray rows = new JsonArray();
        for (Colony colony : colonies) {
            JsonObject row = ColonyLinkSections.row(server, colony, playerId);
            fill(row, StreetDesk.view(server, colony));
            rows.add(row);
        }
        return ColonyLinkSections.wrap(server, playerId, rows);
    }

    static void fill(JsonObject row, @Nullable StreetDesk.View view) {
        row.addProperty("street", view == null ? 0 : view.street());
        row.addProperty("wide_path", view == null ? 0 : view.wide());
        row.addProperty("lamps", view == null ? 0 : view.lamps());
        row.addProperty("signs", view == null ? 0 : view.signs());
        row.addProperty("steps", view == null ? 0 : view.steps());
        row.addProperty("bridge", view == null ? 0 : view.bridges());
        row.addProperty("waiting", view == null ? 0 : view.waiting());
        if (view != null && view.lacks() != null) {
            ItemTarget lacks = view.lacks();
            lacks.item().ifPresent(id -> row.addProperty("lacks", id.toString()));
            lacks.tag().ifPresent(id -> row.addProperty("lacks", "#" + id));
        }
        JsonObject tram = new JsonObject();
        tram.addProperty("stops", view == null ? 0 : view.stops());
        tram.addProperty("track", view == null ? 0 : view.track());
        tram.addProperty("running", view != null && view.running());
        tram.addProperty("state", view == null ? "none" : view.tram().substring(view.tram().lastIndexOf('.') + 1));
        row.add("tram", tram);
    }
}
