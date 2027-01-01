package za.co.neroland.nerocolonies.colony.tour;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.content.TourDefinition;

/** The guide has something to say about every building, and everything the tour can say has an English line. */
class TourFilesTest {

    private static final String DATA = "resources/data/nerocolonies/nerocolonies/";
    private static final Pattern KEY = Pattern
            .compile("\"((?:gui|message|hud|key|tour)\\.nerocolonies\\.(?:tour[a-z_.]*|line[a-z_.]*)[a-z_])\"");

    private static Path root() {
        Path dir = Path.of("").toAbsolutePath();
        while (dir != null) {
            Path candidate = dir.resolve("common").resolve("src").resolve("main");
            if (Files.isDirectory(candidate)) {
                return candidate;
            }
            dir = dir.getParent();
        }
        throw new IllegalStateException("common/src/main not found");
    }

    private static String read(Path file) throws IOException {
        return Files.readString(file, StandardCharsets.UTF_8);
    }

    private static JsonObject lang() throws IOException {
        return JsonParser.parseString(read(root().resolve("resources/assets/nerocolonies/lang/en_us.json")))
                .getAsJsonObject();
    }

    private static List<Path> json(String folder) throws IOException {
        try (Stream<Path> files = Files.walk(root().resolve(DATA + folder))) {
            return files.filter(file -> file.toString().endsWith(".json")).sorted().toList();
        }
    }

    private static List<TourDefinition> files() throws IOException {
        List<TourDefinition> out = new ArrayList<>();
        for (Path file : json("tour")) {
            TourDefinition one = TourDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(read(file)))
                    .result().orElse(null);
            assertNotNull(one, file + " reads");
            assertNull(TourDefinition.violation(one), file.toString());
            String name = file.getFileName().toString().replace(".json", "");
            out.add(one.withId(Identifier.fromNamespaceAndPath("nerocolonies", name)));
        }
        return out;
    }

    @Test
    @DisplayName("Every building of the mod has a line of its own, and so has every role and trade")
    void everyBuilding() throws IOException {
        TourDefinition.Lines lines = TourDefinition.Lines.of(files());
        Path blueprints = root().resolve(DATA + "blueprints");
        TreeSet<String> missing = new TreeSet<>();
        for (Path file : json("blueprints")) {
            String path = blueprints.relativize(file).toString().replace('\\', '/').replace(".json", "");
            if (lines.line(Identifier.fromNamespaceAndPath("nerocolonies", path), List.of(), List.of()) == null) {
                missing.add(path);
            }
            JsonObject blueprint = JsonParser.parseString(read(file)).getAsJsonObject();
            if (blueprint.has("roles")) {
                for (JsonElement role : blueprint.getAsJsonArray("roles")) {
                    if (!lines.roles().containsKey(role.getAsString())) {
                        missing.add("role " + role.getAsString());
                    }
                }
            }
        }
        for (Path file : json("professions")) {
            String trade = "nerocolonies:" + file.getFileName().toString().replace(".json", "");
            if (!lines.trades().containsKey(Identifier.parse(trade))) {
                missing.add(trade);
            }
        }
        assertEquals(new TreeSet<String>(), missing, "nothing to say about");
    }

    @Test
    @DisplayName("Every key in the tour files and in the code has an English line that fits the panel")
    void everyKeyHasALine() throws IOException {
        JsonObject lang = lang();
        TreeSet<String> keys = new TreeSet<>();
        for (TourDefinition file : files()) {
            keys.addAll(file.buildings().values());
            keys.addAll(file.roles().values());
            keys.addAll(file.trades().values());
        }
        for (String key : keys) {
            assertTrue(lang.has(key), key);
            assertTrue(lang.get(key).getAsString().length() <= 130, key + " is too long to read on the walk");
        }
        String java = "java/za/co/neroland/nerocolonies/";
        for (String file : List.of("client/ClientTour.java", "client/screen/TourScreen.java",
                "client/screen/ColonyBeaconScreen.java", "menu/TourMenu.java", "colony/tour/TourDesk.java")) {
            Matcher found = KEY.matcher(read(root().resolve(java + file)));
            while (found.find()) {
                keys.add(found.group(1));
            }
        }
        for (Tours.End end : Tours.End.values()) {
            keys.add(end.key());
        }
        for (TourPlaces.Spot spot : TourPlaces.Spot.values()) {
            keys.add("tour.nerocolonies.place." + spot.id());
        }
        Matcher words = Pattern.compile("KEY \\+ \"([a-z_.]+[a-z])\"")
                .matcher(read(root().resolve(java + "colony/tour/TourPlaces.java")));
        while (words.find()) {
            keys.add("tour.nerocolonies." + words.group(1));
        }
        keys.addAll(List.of("tour.nerocolonies.line.home", "tour.nerocolonies.line.work", "tour.nerocolonies.line.other",
                "tour.nerocolonies.trouble.machine_waiting", "tour.nerocolonies.trouble.machine_storage_full",
                "tour.nerocolonies.trouble.machine_not_set_up", "hud.nerocolonies.tour.follow",
                "hud.nerocolonies.tour.waits", "hud.nerocolonies.tour.alone", "hud.nerocolonies.tour.guide_left",
                "neran.nerocolonies.task.guiding", "entity.nerocolonies.tour_marker"));
        keys.removeIf(lang::has);
        assertEquals(new TreeSet<String>(), keys, "keys without an en_us line");
    }

    @Test
    @DisplayName("A building is told by its own line, its family's, its work, then its role")
    void whatIsSaid() {
        Identifier mill = Identifier.parse("m:mill_2");
        Identifier miller = Identifier.parse("m:miller");
        TourDefinition own = new TourDefinition(Identifier.parse("m:a"), Map.of(Identifier.parse("m:mill"), "family"),
                Map.of("social", "role"), Map.of(miller, "trade"));
        TourDefinition other = new TourDefinition(Identifier.parse("a:a"), Map.of(Identifier.parse("m:mill"), "other",
                Identifier.parse("m:inn_1"), "first inn"), Map.of(), Map.of());
        TourDefinition.Lines lines = TourDefinition.Lines.of(List.of(other, own));
        assertEquals("family", lines.line(mill, List.of(miller), List.of("social")), "a mod's own line wins");
        assertEquals("first inn", lines.line(Identifier.parse("m:inn_1"), List.of(), List.of()));
        assertEquals("trade", lines.line(Identifier.parse("m:bakery"), List.of(miller), List.of("social")));
        assertEquals("role", lines.line(Identifier.parse("m:bakery"), List.of(), List.of("eat", "social")));
        assertNull(lines.line(Identifier.parse("m:bakery"), List.of(), List.of()));
        assertEquals(Identifier.parse("m:mill"), TourDefinition.family(mill));
        assertEquals(Identifier.parse("m:dome7"), TourDefinition.family(Identifier.parse("m:dome7")));
    }

    @Test
    @DisplayName("A file that says nothing is refused")
    void emptyFile() {
        assertNotNull(TourDefinition.violation(new TourDefinition(TourDefinition.UNNAMED, Map.of(), Map.of(), Map.of())));
        assertNotNull(TourDefinition.violation(new TourDefinition(TourDefinition.UNNAMED, Map.of(),
                Map.of("eat", " "), Map.of())));
    }
}
