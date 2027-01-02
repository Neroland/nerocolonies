package za.co.neroland.nerocolonies.link;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import java.util.Set;

import com.google.gson.JsonObject;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.colony.streets.StreetDesk;
import za.co.neroland.nerocolonies.content.ItemTarget;

/** The {@code streets} section: its documented fields and nothing else. */
class ColonyLinkStreetsTest {

    private static final Set<String> FIELDS = Set.of("street", "wide_path", "lamps", "signs", "steps", "bridge",
            "waiting", "tram");

    @Test
    void aColonyWithoutStreetsHasZeroes() {
        JsonObject row = new JsonObject();
        ColonyLinkStreets.fill(row, null);
        assertEquals(FIELDS, row.keySet());
        assertEquals("none", row.getAsJsonObject("tram").get("state").getAsString());
        assertFalse(row.getAsJsonObject("tram").get("running").getAsBoolean());
    }

    @Test
    void theRowHasItsDocumentedFields() {
        JsonObject row = new JsonObject();
        ItemTarget planks = new ItemTarget(Optional.empty(), Optional.of(Identifier.parse("minecraft:planks")), 1);
        ColonyLinkStreets.fill(row, new StreetDesk.View(8, 3, 1, 2, 4, 21, 12, planks, 3, 62, true,
                "message.nerocolonies.tram.running"));
        assertEquals("#minecraft:planks", row.remove("lacks").getAsString());
        assertEquals(FIELDS, row.keySet());
        JsonObject tram = row.getAsJsonObject("tram");
        assertEquals(Set.of("stops", "track", "running", "state"), tram.keySet());
        assertEquals("running", tram.get("state").getAsString());
        assertTrue(tram.get("running").getAsBoolean());
    }
}
