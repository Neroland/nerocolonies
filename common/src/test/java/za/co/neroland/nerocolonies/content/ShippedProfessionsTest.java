package za.co.neroland.nerocolonies.content;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The shipped trades: each profession file is whole, its behaviour is one the mod registers, some shipped
 * blueprint employs it (the Engineer excepted: tending files open it), and its name is in the lang file. Reads the files and the behaviour registry's
 * source, so no game registry is needed.
 */
class ShippedProfessionsTest {

    private static Path root() {
        Path dir = Path.of("").toAbsolutePath();
        while (dir != null && !Files.isDirectory(dir.resolve("common").resolve("src").resolve("main"))) {
            dir = dir.getParent();
        }
        assertNotNull(dir, "repository root not found");
        return dir.resolve("common/src/main");
    }

    private static List<Path> json(Path dir) throws IOException {
        try (Stream<Path> walk = Files.walk(dir)) {
            return walk.filter(p -> p.toString().endsWith(".json")).sorted().toList();
        }
    }

    /** The behaviour paths {@code ProfessionBehaviours} registers, read from its source. */
    private static Set<String> registered() throws IOException {
        String source = Files.readString(root().resolve(
                "java/za/co/neroland/nerocolonies/entity/ai/profession/ProfessionBehaviours.java"),
                StandardCharsets.UTF_8);
        Set<String> out = new HashSet<>();
        Matcher m = Pattern.compile("register\\(\"([a-z_]+)\"").matcher(source);
        while (m.find()) {
            out.add(m.group(1));
        }
        return out;
    }

    @Test
    @DisplayName("Every shipped trade has a registered behaviour, a building that employs it and a name")
    void tradesAreWhole() throws IOException {
        Path data = root().resolve("resources/data/nerocolonies/nerocolonies");
        String lang = Files.readString(root().resolve("resources/assets/nerocolonies/lang/en_us.json"),
                StandardCharsets.UTF_8);
        Set<String> behaviours = registered();
        Set<String> employed = new HashSet<>();
        for (Path file : json(data.resolve("blueprints"))) {
            JsonObject blueprint = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            if (blueprint.has("unlocks")) {
                for (JsonElement unlock : blueprint.getAsJsonArray("unlocks")) {
                    employed.add(unlock.getAsString());
                }
            }
        }
        List<Path> trades = json(data.resolve("professions"));
        assertEquals(19, trades.size(), "nineteen shipped trades");
        assertEquals(19, behaviours.size(), "nineteen compiled behaviours");
        for (Path file : trades) {
            String id = file.getFileName().toString().replace(".json", "");
            JsonObject trade = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            String behaviour = trade.get("behaviour").getAsString();
            assertTrue(behaviour.startsWith("nerocolonies:"), id);
            assertTrue(behaviours.contains(behaviour.substring("nerocolonies:".length())),
                    id + ": behaviour " + behaviour + " is registered");
            // The Engineer (0.21.0) is opened by tending files other mods ship, never by a shipped blueprint.
            if (id.equals("engineer")) {
                assertTrue(!employed.contains("nerocolonies:engineer"), "no shipped blueprint lists the Engineer");
            } else {
                assertTrue(employed.contains("nerocolonies:" + id), id + ": some shipped blueprint unlocks it");
            }
            String name = trade.get("name").getAsString();
            assertTrue(lang.contains("\"" + name + "\""), id + ": name in en_us.json");
            assertTrue(lang.contains("\"gallery.nerocolonies.behaviour." + id + "\""), id + ": gallery stall text");
            assertTrue(trade.has("outputs"), id + ": outputs listed (may be empty)");
        }
    }
}
