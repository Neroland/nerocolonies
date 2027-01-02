package za.co.neroland.nerocolonies.link;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import com.google.gson.JsonObject;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.colony.school.SchoolView;

/** The {@code school} section (2.0.0) is counts: nobody is named in it. */
class ColonyLinkSchoolTest {

    @Test
    @DisplayName("a School is counts and two switches, never a name")
    void counts() {
        JsonObject row = new JsonObject();
        ColonyLinkSchool.fill(row, SchoolView.exhibit("Home"));
        assertEquals(Set.of("enabled", "level", "teacher", "seats", "children", "learning", "apprentices", "talents",
                "masters"), row.keySet());
        row.entrySet().forEach(entry -> assertTrue(entry.getValue().isJsonPrimitive()
                && !entry.getValue().getAsJsonPrimitive().isString(), entry.getKey()));
        assertEquals(2, row.get("children").getAsInt());
        assertEquals(1, row.get("masters").getAsInt());
        assertEquals(1, row.get("apprentices").getAsInt());
    }
}
