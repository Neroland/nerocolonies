package za.co.neroland.nerocolonies.colony.walls;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.content.ShippedDutiesTest;

/** Everything walls, gates and the bell can say has an English line. */
class WallLangTest {

    private static final Pattern PART = Pattern.compile("(KEY|WALLS|BELL) \\+ \"([a-z_.]*[a-z_])\"");
    private static final Pattern WHOLE = Pattern.compile("\"(message\\.nerocolonies\\.(?:walls|bell|gate)\\.[a-z_.]*[a-z_])\"");

    @Test
    void everyKeyHasALine() throws IOException {
        Path java = ShippedDutiesTest.main().resolve("java/za/co/neroland/nerocolonies");
        TreeSet<String> keys = new TreeSet<>();
        for (String block : List.of("colony_gate", "alarm_bell", "alloy_wall")) {
            keys.add("block.nerocolonies." + block);
            keys.add("block.nerocolonies." + block + ".tooltip");
            keys.add("info.nerocolonies." + block);
        }
        for (WallGrade grade : WallGrade.values()) {
            keys.add("message.nerocolonies.walls.grade." + grade.id());
        }
        for (Alarm.Cause cause : Alarm.Cause.values()) {
            keys.add("message.nerocolonies.bell.alarm." + cause.id());
        }
        keys.addAll(List.of("message.nerocolonies.walls.preview", "message.nerocolonies.walls.preview.gaps",
                "message.nerocolonies.walls.start", "message.nerocolonies.walls.start.carry_on",
                "message.nerocolonies.walls.gates_shut", "message.nerocolonies.walls.gates_open"));
        List<Path> files;
        try (Stream<Path> found = Files.list(java.resolve("colony/walls"))) {
            files = new ArrayList<>(found.toList());
        }
        files.add(java.resolve("command/WallCommands.java"));
        files.add(java.resolve("block/ColonyGateBlock.java"));
        files.add(java.resolve("block/AlarmBellBlock.java"));
        for (Path file : files) {
            String text = Files.readString(file, StandardCharsets.UTF_8);
            Matcher part = PART.matcher(text);
            while (part.find()) {
                keys.add("message.nerocolonies." + ("BELL".equals(part.group(1)) ? "bell." : "walls.") + part.group(2));
            }
            Matcher whole = WHOLE.matcher(text);
            while (whole.find()) {
                keys.add(whole.group(1));
            }
        }
        assertTrue(keys.size() > 50, "the keys were found: " + keys.size());
        JsonObject lang = JsonParser.parseString(Files.readString(ShippedDutiesTest.main()
                .resolve("resources/assets/nerocolonies/lang/en_us.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        keys.removeIf(lang::has);
        assertEquals(new TreeSet<String>(), keys, "keys without an en_us line");
    }
}
