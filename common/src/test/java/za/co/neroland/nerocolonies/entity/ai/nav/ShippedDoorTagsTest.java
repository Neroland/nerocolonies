package za.co.neroland.nerocolonies.entity.ai.nav;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The door tags ship: {@code nerocolonies:neran_doors} (the doors Nerans plan through, filled by the mods that own
 * them) and NeroColonies' entry in NeroSecurity's {@code nerosecurity:door_residents} entity type tag, which lets
 * NeroSecurity's doors open for Nerans. Both merge with other mods' files ({@code "replace": false}); the second is
 * inert without NeroSecurity.
 */
class ShippedDoorTagsTest {

    private static Path data() {
        Path dir = Path.of("").toAbsolutePath();
        while (dir != null && !Files.isDirectory(dir.resolve("common").resolve("src").resolve("main"))) {
            dir = dir.getParent();
        }
        assertNotNull(dir, "repository root not found");
        return dir.resolve("common/src/main/resources/data");
    }

    private static JsonObject read(Path file) throws IOException {
        assertTrue(Files.isRegularFile(file), "missing " + file);
        return JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static Set<String> values(JsonObject json) {
        Set<String> out = new HashSet<>();
        for (JsonElement value : json.getAsJsonArray("values")) {
            out.add(value.isJsonObject() ? value.getAsJsonObject().get("id").getAsString() : value.getAsString());
        }
        return out;
    }

    @Test
    @DisplayName("nerocolonies:neran_doors ships, merging, for other mods to fill")
    void neranDoorsShips() throws IOException {
        JsonObject json = read(data().resolve("nerocolonies/tags/block/neran_doors.json"));
        assertTrue(json.has("replace") && !json.get("replace").getAsBoolean(), "neran_doors must merge");
        assertTrue(json.has("values"), "neran_doors has no values array");
    }

    @Test
    @DisplayName("Nerans and their visitors are residents of NeroSecurity's doors, and nobody else")
    void neransAreDoorResidents() throws IOException {
        JsonObject json = read(data().resolve("nerosecurity/tags/entity_type/door_residents.json"));
        assertFalse(json.has("replace") && json.get("replace").getAsBoolean(), "never replace another mod's tag");
        assertTrue(values(json).equals(Set.of("nerocolonies:colonist", "nerocolonies:visitor")), "door_residents lists " + values(json));
    }
}
