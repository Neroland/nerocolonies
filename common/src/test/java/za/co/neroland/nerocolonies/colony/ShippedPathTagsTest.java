package za.co.neroland.nerocolonies.colony;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The path tags ship, and every block a shipped style paves its roads with (its swap for
 * {@code minecraft:cobblestone}) counts as a path, so Nerans walk faster on every grade the colony lays.
 */
class ShippedPathTagsTest {

    private static Path resources() {
        Path dir = Path.of("").toAbsolutePath();
        while (dir != null && !Files.isDirectory(dir.resolve("common").resolve("src").resolve("main"))) {
            dir = dir.getParent();
        }
        assertNotNull(dir, "repository root not found");
        return dir.resolve("common/src/main/resources/data/nerocolonies");
    }

    private static Set<String> tag(String name) throws IOException {
        Path file = resources().resolve("tags/block/" + name + ".json");
        assertTrue(Files.isRegularFile(file), "missing tag nerocolonies:" + name);
        JsonObject json = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
        Set<String> values = new HashSet<>();
        for (JsonElement value : json.getAsJsonArray("values")) {
            values.add(value.isJsonObject() ? value.getAsJsonObject().get("id").getAsString() : value.getAsString());
        }
        return values;
    }

    @Test
    @DisplayName("The path tags exist and the laid blocks are in them")
    void tagsExist() throws IOException {
        Set<String> paths = tag("paths");
        Set<String> ground = tag("path_ground");
        Set<String> trodden = tag("trodden_ground");
        assertTrue(paths.contains("minecraft:dirt_path"));
        assertTrue(paths.contains("minecraft:cobblestone"));
        assertFalse(ground.isEmpty());
        assertTrue(ground.containsAll(trodden), "trodden ground is path ground");
    }

    @Test
    @DisplayName("Every block a shipped style paves with is a path")
    void styledPavingIsAPath() throws IOException {
        Set<String> paths = tag("paths");
        List<Path> styles;
        try (Stream<Path> walk = Files.walk(resources().resolve("nerocolonies/styles"))) {
            styles = walk.filter(p -> p.toString().endsWith(".json")).sorted().toList();
        }
        assertFalse(styles.isEmpty());
        for (Path file : styles) {
            JsonObject json = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            if (!json.has("blocks")) {
                continue;
            }
            JsonElement paving = json.getAsJsonObject("blocks").get("minecraft:cobblestone");
            if (paving != null) {
                assertTrue(paths.contains(paving.getAsString()),
                        file.getFileName() + " paves with " + paving.getAsString() + ", which is not in nerocolonies:paths");
            }
        }
    }
}
