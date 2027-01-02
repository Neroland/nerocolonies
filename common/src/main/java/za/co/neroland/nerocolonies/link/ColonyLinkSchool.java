package za.co.neroland.nerocolonies.link;

import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.school.SchoolView;

/**
 * The School for the companion app (schema 5, since 2.0.0): the {@code school} section. Counts only: nobody is
 * named and nobody can be told apart by it. What a Neran learns is chosen in the game.
 */
final class ColonyLinkSchool {

    private ColonyLinkSchool() {
    }

    /** One row per colony. */
    static JsonObject school(MinecraftServer server, UUID playerId, List<Colony> colonies) {
        JsonArray rows = new JsonArray();
        for (Colony colony : colonies) {
            JsonObject row = ColonyLinkSections.row(server, colony, playerId);
            ServerLevel level = server.getLevel(colony.dimension());
            if (level != null) {
                fill(row, SchoolView.of(level, colony, false));
            }
            rows.add(row);
        }
        return ColonyLinkSections.wrap(server, playerId, rows);
    }

    /** What one School says. */
    static void fill(JsonObject row, SchoolView view) {
        row.addProperty("enabled", view.enabled());
        row.addProperty("level", view.level());
        row.addProperty("teacher", view.teacher());
        row.addProperty("seats", view.seats());
        row.addProperty("children", count(view, SchoolView.Person::child));
        row.addProperty("learning", count(view, one -> !one.wish().isEmpty()));
        row.addProperty("apprentices", count(view, one -> !one.mentor().isEmpty()));
        row.addProperty("talents", count(view, one -> !one.child() && !one.talent().isEmpty()));
        row.addProperty("masters", count(view, SchoolView.Person::master));
    }

    private static int count(SchoolView view, Predicate<SchoolView.Person> which) {
        return (int) view.people().stream().filter(which).count();
    }
}
