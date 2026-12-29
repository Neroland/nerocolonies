package za.co.neroland.nerocolonies.colony;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The {@code nerocolonies:living_trees} tag, and that every place that guards blocks asks for it. */
class LivingTreesTest {

    @Test
    @DisplayName("Every living tree is optional and from another mod")
    void entriesAreOptionalAndForeign() throws IOException {
        JsonObject json = JsonParser.parseString(read(root().resolve(
                "common/src/main/resources/data/nerocolonies/tags/block/living_trees.json"))).getAsJsonObject();
        assertFalse(json.get("replace").getAsBoolean());
        List<String> ids = new ArrayList<>();
        for (JsonElement value : json.getAsJsonArray("values")) {
            JsonObject entry = value.getAsJsonObject();
            assertFalse(entry.get("required").getAsBoolean(), entry.toString());
            ids.add(entry.get("id").getAsString());
        }
        assertTrue(ids.contains("#neroland:living_logs"), ids.toString());
        assertTrue(ids.stream().noneMatch(id -> id.contains("nerocolonies:")), ids.toString());
    }

    /**
     * Whoever guards protected blocks has to spare living trees too, so the protected tag is read in one
     * class only: in {@code Construction.offLimits}, and for blocks an older building level placed itself.
     */
    @Test
    @DisplayName("Nobody asks for protected blocks and forgets the living trees")
    void theProtectedTagIsReadInOnePlace() throws IOException {
        List<String> readers = new ArrayList<>();
        try (Stream<Path> files = Files.walk(root().resolve("common/src/main/java"))) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                int reads = read(file).split("\\.is\\((Construction\\.)?PROTECTED\\)", -1).length - 1;
                if (reads > 0) {
                    readers.add(file.getFileName() + " " + reads);
                }
            }
        }
        assertEquals(List.of("Construction.java 2"), readers);
    }

    private static String read(Path file) throws IOException {
        return Files.readString(file, StandardCharsets.UTF_8);
    }

    private static Path root() {
        Path dir = Path.of("").toAbsolutePath();
        while (dir != null && !Files.isDirectory(dir.resolve("common/src/main"))) {
            dir = dir.getParent();
        }
        assertNotNull(dir, "repository root not found");
        return dir;
    }
}
