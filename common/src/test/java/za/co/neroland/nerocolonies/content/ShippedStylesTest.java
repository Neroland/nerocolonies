package za.co.neroland.nerocolonies.content;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The built-in styles: each decodes, has a name and description in the lang file, and every block it
 * swaps away is used by at least one shipped blueprint (so a swap never silently does nothing).
 */
class ShippedStylesTest {

    private static Path content() {
        Path dir = Path.of("").toAbsolutePath();
        while (dir != null && !Files.isDirectory(dir.resolve("common").resolve("src").resolve("main"))) {
            dir = dir.getParent();
        }
        assertNotNull(dir, "repository root not found");
        return dir.resolve("common/src/main/resources");
    }

    private static List<Path> json(Path dir) throws IOException {
        try (Stream<Path> walk = Files.walk(dir)) {
            return walk.filter(p -> p.toString().endsWith(".json")).sorted().toList();
        }
    }

    @Test
    @DisplayName("Every built-in style decodes, is named in the lang file and swaps only blocks in use")
    void builtInStylesAreSound() throws IOException {
        Path data = content().resolve("data/nerocolonies/nerocolonies");
        Set<Identifier> used = new HashSet<>();
        for (Path file : json(data.resolve("blueprints"))) {
            JsonElement blueprint = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            if (blueprint.getAsJsonObject().has("palette")) {
                for (var entry : blueprint.getAsJsonObject().getAsJsonObject("palette").entrySet()) {
                    String text = entry.getValue().getAsString();
                    int cut = text.indexOf('[');
                    used.add(Identifier.tryParse(cut < 0 ? text : text.substring(0, cut)));
                }
            }
        }
        String lang = Files.readString(content().resolve("assets/nerocolonies/lang/en_us.json"),
                StandardCharsets.UTF_8);
        List<Path> styles = json(data.resolve("styles"));
        assertFalse(styles.isEmpty(), "at least one built-in style ships");
        for (Path file : styles) {
            String name = file.getFileName().toString();
            ColonyStyle style = ColonyStyle.CODEC.parse(JsonOps.INSTANCE,
                    JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8))).getOrThrow();
            assertNotEquals("standard.json", name, "the standard look is never a file");
            assertTrue(lang.contains("\"" + style.name() + "\""), name + ": name key in en_us.json");
            assertTrue(lang.contains("\"" + style.description() + "\""), name + ": description key in en_us.json");
            assertFalse(style.blocks().isEmpty(), name + ": swaps blocks");
            for (Map.Entry<Identifier, Identifier> swap : style.blocks().entrySet()) {
                assertTrue(used.contains(swap.getKey()), name + ": no shipped blueprint uses " + swap.getKey());
                assertNotEquals(swap.getKey(), swap.getValue(), name + ": swaps " + swap.getKey() + " to itself");
            }
        }
    }
}
