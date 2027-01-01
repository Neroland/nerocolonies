package za.co.neroland.nerocolonies.colony.mine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Everything the Mine Desk, its commands and its answers can say has an English line. */
class MineLangTest {

    /** A whole key in the source: one that ends in a dot is only the start of one. */
    private static final Pattern KEY = Pattern
            .compile("\"((?:gui|message|command)\\.nerocolonies\\.mine\\.[a-z_.]*[a-z_])\"");
    private static final Pattern PART = Pattern.compile("KEY \\+ \"([a-z_.]+)\"");

    /** {@code common/src/main}, from whichever directory the tests run in. */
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

    private static String read(String file) throws IOException {
        return Files.readString(root().resolve(file), StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("Every line the screen, the commands and the desk use is there")
    void everyKeyHasALine() throws IOException {
        TreeSet<String> keys = new TreeSet<>();
        String java = "java/za/co/neroland/nerocolonies/";
        for (String file : List.of("client/screen/MineDeskScreen.java", "menu/MineDeskMenu.java",
                "command/MineCommands.java", "colony/mine/MineDesk.java")) {
            Matcher found = KEY.matcher(read(java + file));
            while (found.find()) {
                keys.add(found.group(1));
            }
        }
        Matcher command = PART.matcher(read(java + "command/MineCommands.java"));
        while (command.find()) {
            keys.add("command.nerocolonies.mine." + command.group(1));
        }
        Matcher answer = PART.matcher(read(java + "colony/mine/MineDesk.java"));
        while (answer.find()) {
            keys.add("message.nerocolonies.mine." + answer.group(1));
        }
        for (MineCycle.Status state : MineCycle.Status.values()) {
            keys.add("gui.nerocolonies.mine.state." + state.name().toLowerCase(Locale.ROOT));
        }
        assertTrue(keys.size() > 50, "the keys were found: " + keys.size());
        JsonObject lang = JsonParser.parseString(read("resources/assets/nerocolonies/lang/en_us.json"))
                .getAsJsonObject();
        keys.addAll(List.of("message.nerocolonies.mine.found_cave", "message.nerocolonies.mine.found_crystal",
                "message.nerocolonies.mine.level_done", "entity.nerocolonies.mine_lift", "entity.nerocolonies.ore_cart"));
        keys.removeIf(lang::has);
        assertEquals(new TreeSet<String>(), keys, "keys without an en_us line");
    }
}
