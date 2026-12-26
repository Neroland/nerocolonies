package za.co.neroland.nerocolonies.colony;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The shipped {@code nerocolonies:linked_crates} tag: only optional entries, so it loads without the other
 * mod, and never one of NeroColonies' own blocks, which are windows onto the stock the tag adds to.
 */
class LinkedCratesTagTest {

    @Test
    @DisplayName("Every linked crate is optional and from another mod")
    void entriesAreOptionalAndForeign() throws IOException {
        Path dir = Path.of("").toAbsolutePath();
        while (dir != null && !Files.isDirectory(dir.resolve("common/src/main"))) {
            dir = dir.getParent();
        }
        assertNotNull(dir, "repository root not found");
        JsonObject json = JsonParser.parseString(Files.readString(dir.resolve(
                "common/src/main/resources/data/nerocolonies/tags/block/linked_crates.json"), StandardCharsets.UTF_8))
                .getAsJsonObject();
        assertFalse(json.get("replace").getAsBoolean());
        assertFalse(json.getAsJsonArray("values").isEmpty());
        for (JsonElement value : json.getAsJsonArray("values")) {
            JsonObject entry = value.getAsJsonObject();
            assertFalse(entry.get("required").getAsBoolean(), entry.toString());
            String id = entry.get("id").getAsString();
            assertTrue(id.indexOf(':') > 0 && !id.startsWith(NAMESPACE), id);
        }
    }

    private static final String NAMESPACE = "nerocolonies:";
}
