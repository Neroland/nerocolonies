package za.co.neroland.nerocolonies.link;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import com.google.gson.JsonObject;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.colony.visitors.InnView;

/** The {@code visitors} section (2.0.0) is counts: nobody is named in it. */
class ColonyLinkVisitorsTest {

    @Test
    @DisplayName("an Inn is counts and two switches, never a name")
    void counts() {
        JsonObject row = new JsonObject();
        ColonyLinkVisitors.fill(row, InnView.exhibit("Home"));
        assertEquals(Set.of("enabled", "level", "room", "innkeeper", "fame", "guests", "asking", "came", "stayed",
                "coins", "parcels"), row.keySet());
        row.entrySet().forEach(entry -> assertTrue(entry.getValue().isJsonPrimitive()
                && !entry.getValue().getAsJsonPrimitive().isString(), entry.getKey()));
        assertEquals(4, row.get("guests").getAsInt());
        assertEquals(1, row.get("asking").getAsInt());
    }
}
