package za.co.neroland.nerocolonies.colony.visitors;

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

import za.co.neroland.nerocolonies.content.AttractionDefinition;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Everything the Reception Desk, its commands and its answers can say has an English line. */
class InnLangTest {

    /** A whole key in the source: one that ends in a dot is only the start of one. */
    private static final Pattern KEY = Pattern
            .compile("\"((?:gui|message|command)\\.nerocolonies\\.inn\\.[a-z_.]*[a-z_])\"");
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
        for (String file : List.of("client/screen/InnScreen.java", "menu/ReceptionDeskMenu.java",
                "command/InnCommands.java", "colony/visitors/InnDesk.java", "colony/visitors/VisitorCycle.java")) {
            Matcher found = KEY.matcher(read(java + file));
            while (found.find()) {
                keys.add(found.group(1));
            }
        }
        Matcher command = PART.matcher(read(java + "command/InnCommands.java"));
        while (command.find()) {
            keys.add("command.nerocolonies.inn." + command.group(1));
        }
        Matcher answer = PART.matcher(read(java + "colony/visitors/InnDesk.java"));
        while (answer.find()) {
            keys.add("message.nerocolonies.inn." + answer.group(1));
        }
        for (InnPolicy policy : InnPolicy.values()) {
            keys.addAll(List.of(policy.key(), policy.key() + ".tip"));
        }
        for (VisitorKind kind : VisitorKind.values()) {
            keys.add(kind.key());
        }
        for (VisitorWay way : VisitorWay.values()) {
            keys.add(way.key());
        }
        for (AttractionDefinition.Does does : AttractionDefinition.Does.values()) {
            keys.add(does.key());
        }
        for (String doing : List.of("arriving", "leaving", "sheltering", "sleeping")) {
            keys.add("visitor.nerocolonies.does." + doing);
        }
        for (String mood : List.of("bye", "asks", "afraid", "happy", "fine", "bored")) {
            keys.add("message.nerocolonies.visitor." + mood);
        }
        assertTrue(keys.size() > 25, "the keys were found: " + keys.size());
        JsonObject lang = JsonParser.parseString(read("resources/assets/nerocolonies/lang/en_us.json"))
                .getAsJsonObject();
        keys.addAll(List.of("entity.nerocolonies.visitor", "profession.nerocolonies.innkeeper",
                "block.nerocolonies.reception_desk", "blueprint.nerocolonies.inn", "blueprint.nerocolonies.inn_2",
                "blueprint.nerocolonies.inn_3", "blueprint.nerocolonies.market_square",
                "neran.nerocolonies.task.hosting", "gallery.nerocolonies.demo.reception_desk",
                "gallery.nerocolonies.demo.inn", "gallery.nerocolonies.demo.inn.text",
                "demo.nerocolonies.inn.title", "demo.nerocolonies.inn.try"));
        keys.removeIf(lang::has);
        assertEquals(new TreeSet<String>(), keys, "keys without an en_us line");
    }
}
