package za.co.neroland.nerocolonies.colony.streets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.content.ShippedDutiesTest;

/** Everything streets and trams can say has an English line, and a building's name fits on a sign. */
class StreetLangTest {

    private static final Pattern PART = Pattern.compile("(KEY|TRAM|STREETS) \\+ \"([a-z_.]*[a-z_])\"");
    private static final Pattern WHOLE = Pattern.compile("\"(message\\.nerocolonies\\.(?:streets|tram)\\.[a-z_.]*[a-z_])\"");
    /** What fits on a line of a sign in plain letters, roughly: 90 pixels of about 5.5 each. */
    private static final int SIGN = 17;

    private static JsonObject lang() throws IOException {
        return JsonParser.parseString(Files.readString(ShippedDutiesTest.main()
                .resolve("resources/assets/nerocolonies/lang/en_us.json"), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    @Test
    void everyKeyHasALine() throws IOException {
        Path java = ShippedDutiesTest.main().resolve("java/za/co/neroland/nerocolonies");
        TreeSet<String> keys = new TreeSet<>(List.of("block.nerocolonies.tram_stop", "block.nerocolonies.tram_track",
                "block.nerocolonies.tram_stop.tooltip", "block.nerocolonies.tram_track.tooltip",
                "entity.nerocolonies.tram"));
        for (String mode : List.of("buildings", "street", "tram", "remove", "wall", "wall_remove")) {
            keys.add("message.nerocolonies.streets.mode." + mode);
        }
        for (TramLines.Link link : TramLines.Link.values()) {
            keys.add(link.key());
        }
        List<Path> files;
        try (Stream<Path> found = Files.list(java.resolve("colony/streets"))) {
            files = new java.util.ArrayList<>(found.toList());
        }
        files.add(java.resolve("command/StreetCommands.java"));
        files.add(java.resolve("entity/TramEntity.java"));
        files.add(java.resolve("block/TramStopBlock.java"));
        for (Path file : files) {
            String text = Files.readString(file, StandardCharsets.UTF_8);
            Matcher part = PART.matcher(text);
            while (part.find()) {
                keys.add("message.nerocolonies." + ("TRAM".equals(part.group(1)) ? "tram." : "streets.")
                        + part.group(2));
            }
            Matcher whole = WHOLE.matcher(text);
            while (whole.find()) {
                keys.add(whole.group(1));
            }
        }
        assertTrue(keys.size() > 40, "the keys were found: " + keys.size());
        JsonObject lang = lang();
        keys.removeIf(lang::has);
        assertEquals(new TreeSet<String>(), keys, "keys without an en_us line");
    }

    @Test
    void ourBuildingsFitOnASign() throws IOException {
        JsonObject lang = lang();
        TreeSet<String> wide = new TreeSet<>();
        for (String key : lang.keySet()) {
            if (key.startsWith("blueprint.nerocolonies.") && key.chars().filter(c -> c == '.').count() == 2
                    && !lang.has(key + ".sign") && lang.get(key).getAsString().length() > SIGN) {
                wide.add(key + " = " + lang.get(key).getAsString());
            }
        }
        assertEquals(new TreeSet<String>(), wide, "give these a short name under <key>.sign");
    }
}
