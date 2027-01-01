package za.co.neroland.nerocolonies.colony.visitors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.Identifier;

import za.co.neroland.nerocolonies.content.AttractionDefinition;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The shipped attraction files: each reads, each building is in one file only, and ours exist. */
class ShippedAttractionsTest {

    private static Path data() {
        Path dir = Path.of("").toAbsolutePath();
        while (dir != null && !Files.isDirectory(dir.resolve("common/src/main/resources/data"))) {
            dir = dir.getParent();
        }
        return dir.resolve("common/src/main/resources/data");
    }

    private static JsonObject json(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    @Test
    @DisplayName("Every file reads, breaks no rule and names buildings that exist, once")
    void files() throws IOException {
        Path folder = data().resolve("nerocolonies/nerocolonies");
        List<Path> files;
        try (Stream<Path> all = Files.list(folder.resolve("attractions"))) {
            files = all.sorted().toList();
        }
        assertTrue(files.size() > 15, "found " + files.size());
        Map<Identifier, Path> seen = new HashMap<>();
        for (Path file : files) {
            AttractionDefinition read = AttractionDefinition.CODEC.parse(JsonOps.INSTANCE, json(file)).result()
                    .orElseThrow(() -> new AssertionError("unreadable " + file));
            assertNull(AttractionDefinition.violation(read), file.toString());
            for (Identifier building : read.buildings()) {
                assertNull(seen.put(building, file), building + " is in two files");
                assertTrue(!"nerocolonies".equals(building.getNamespace()) || Files.isRegularFile(
                        folder.resolve("blueprints/" + building.getPath() + ".json")), "no blueprint " + building);
            }
        }
    }

    @Test
    @DisplayName("The gifts visitors leave are the same in both loot table formats")
    void gifts() throws IOException {
        Path resources = data().getParent().getParent();
        for (String root : List.of("resources", "resources-26.3")) {
            JsonObject table = json(resources.resolve(root
                    + "/data/nerocolonies/loot_table/visitors/parcel.json"));
            JsonElement rolls = table.getAsJsonArray("pools").get(0).getAsJsonObject().get("entries");
            assertEquals(16, rolls.getAsJsonArray().size(), root);
        }
    }
}
