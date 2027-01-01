package za.co.neroland.nerocolonies.colony.school;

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

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Everything the School Board, its commands and its answers can say has an English line. */
class SchoolLangTest {

    /** A whole key in the source: one that ends in a dot is only the start of one. */
    private static final Pattern KEY = Pattern
            .compile("\"((?:gui|message|command)\\.nerocolonies\\.school\\.[a-z_.]*[a-z_])\"");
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
        for (String file : List.of("client/screen/SchoolBoardScreen.java", "menu/SchoolBoardMenu.java",
                "command/SchoolCommands.java", "colony/school/SchoolDesk.java")) {
            Matcher found = KEY.matcher(read(java + file));
            while (found.find()) {
                keys.add(found.group(1));
            }
        }
        Matcher command = PART.matcher(read(java + "command/SchoolCommands.java"));
        while (command.find()) {
            keys.add("command.nerocolonies.school." + command.group(1));
        }
        Matcher answer = PART.matcher(read(java + "colony/school/SchoolDesk.java"));
        while (answer.find()) {
            keys.add("message.nerocolonies.school." + answer.group(1));
        }
        for (SchoolView.State state : SchoolView.State.values()) {
            if (state != SchoolView.State.NONE) {
                keys.add(state.key());
            }
        }
        assertTrue(keys.size() > 25, "the keys were found: " + keys.size());
        JsonObject lang = JsonParser.parseString(read("resources/assets/nerocolonies/lang/en_us.json"))
                .getAsJsonObject();
        keys.addAll(List.of("item.nerocolonies.signed.by", "item.nerocolonies.signed.master",
                "profession.nerocolonies.teacher", "block.nerocolonies.school_board",
                "neran.nerocolonies.task.teaching", "gallery.nerocolonies.demo.school_board",
                "gallery.nerocolonies.demo.school", "gallery.nerocolonies.demo.school.text",
                "demo.nerocolonies.school.title", "demo.nerocolonies.school.try"));
        keys.removeIf(lang::has);
        assertEquals(new TreeSet<String>(), keys, "keys without an en_us line");
    }
}
