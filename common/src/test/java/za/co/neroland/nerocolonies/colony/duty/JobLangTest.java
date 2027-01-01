package za.co.neroland.nerocolonies.colony.duty;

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

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.content.ShippedDutiesTest;

/** Everything a job, its desk and its commands can say has an English line. */
class JobLangTest {

    private static final Pattern WHOLE = Pattern
            .compile("\"((?:message\\.nerocolonies\\.jobs|job\\.nerocolonies)\\.[a-z_.]*[a-z_])\"");
    private static final Pattern PART = Pattern.compile("(?:MESSAGE|KEY) \\+ \"([a-z_.]+)\"");
    private static final Pattern PICKED = Pattern.compile("\\? \"([a-z_.]+)\" : \"([a-z_.]+)\"\\)[,)]");
    private static final Pattern STATE = Pattern
            .compile("Outcome\\.(?:done|not|lacks)\\((?:[^\"\\n]*\\? )?\"([a-z_]+)\"(?: : \"([a-z_]+)\")?");

    @Test
    @DisplayName("Every job, state, answer and line is there")
    void everyKeyHasALine() throws IOException {
        Path java = ShippedDutiesTest.main().resolve("java/za/co/neroland/nerocolonies");
        TreeSet<String> keys = new TreeSet<>(List.of("job.nerocolonies.state.off", "job.nerocolonies.state.idle",
                "job.nerocolonies.state.off_server", "job.nerocolonies.state.failed"));
        for (Duty duty : Duty.values()) {
            keys.add(duty.key());
            keys.add(za.co.neroland.nerocolonies.entity.ai.profession.WorkLedger.Task.valueOf(duty.name()).key());
        }
        try (Stream<Path> files = Files.list(java.resolve("colony/duty"))) {
            for (Path file : files.toList()) {
                String text = Files.readString(file, StandardCharsets.UTF_8);
                collect(keys, WHOLE, text, "");
                collect(keys, PART, text, "message.nerocolonies.jobs.");
                collect(keys, STATE, text, "job.nerocolonies.state.");
            }
        }
        String commands = Files.readString(java.resolve("command/JobCommands.java"), StandardCharsets.UTF_8);
        collect(keys, PART, commands, "message.nerocolonies.jobs.");
        collect(keys, PICKED, commands, "message.nerocolonies.jobs.");
        assertTrue(keys.size() > 50, "the keys were found: " + keys.size());
        JsonObject lang = JsonParser.parseString(Files.readString(
                ShippedDutiesTest.main().resolve("resources/assets/nerocolonies/lang/en_us.json"),
                StandardCharsets.UTF_8)).getAsJsonObject();
        keys.removeIf(lang::has);
        assertEquals(new TreeSet<String>(), keys, "keys without an en_us line");
    }

    private static void collect(TreeSet<String> keys, Pattern pattern, String text, String start) {
        Matcher found = pattern.matcher(text);
        while (found.find()) {
            for (int i = 1; i <= found.groupCount(); i++) {
                if (found.group(i) != null && !found.group(i).endsWith(".")) {
                    keys.add(start + found.group(i));
                }
            }
        }
    }
}
