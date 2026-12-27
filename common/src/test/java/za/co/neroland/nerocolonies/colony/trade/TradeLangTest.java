package za.co.neroland.nerocolonies.colony.trade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.client.TradeText;

/** Everything the Trade Dock and its commands can say has an English line. */
class TradeLangTest {

    /** A whole key in the source: one that ends in a dot is only the start of one. */
    private static final Pattern KEY = Pattern
            .compile("\"((?:gui\\.nerocolonies\\.(?:trade|expedition)|freight\\.nerocolonies)\\.[a-z_.]*[a-z_])\"");
    private static final Pattern COMMAND_KEY = Pattern.compile("KEY \\+ \"([a-z_]+)\"");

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

    private static JsonObject lang() throws IOException {
        return JsonParser.parseString(Files.readString(
                root().resolve("resources/assets/nerocolonies/lang/en_us.json"), StandardCharsets.UTF_8))
                .getAsJsonObject();
    }

    @Test
    @DisplayName("Answers, statuses, ties and expeditions are all named")
    void everyConstantHasALine() throws Exception {
        List<String> keys = new ArrayList<>();
        for (Field field : TradeDesk.class.getDeclaredFields()) {
            if (Modifier.isPublic(field.getModifiers()) && field.getType() == String.class) {
                keys.add((String) field.get(null));
            }
        }
        assertTrue(keys.size() > 20, "the answers were found");
        for (TradeLane.Status status : TradeLane.Status.values()) {
            keys.add(status.key());
        }
        for (TradeView.Tie tie : TradeView.Tie.values()) {
            keys.add(tie.key());
        }
        for (ExpeditionKind kind : ExpeditionKind.values()) {
            keys.add(kind.key());
            keys.add(kind.key() + ".desc");
            keys.add(kind.key() + ".tool");
        }
        assertAllNamed(keys);
    }

    @Test
    @DisplayName("Every key the screen, the menu and the commands use is named")
    void everyUsedKeyHasALine() throws IOException {
        List<String> keys = new ArrayList<>();
        Path java = root().resolve("java/za/co/neroland/nerocolonies");
        for (String file : List.of("client/screen/TradeDockScreen.java", "client/TradeText.java",
                "menu/TradeDockMenu.java", "menu/TradeShowcase.java", "command/TradeCommands.java")) {
            Matcher found = KEY.matcher(Files.readString(java.resolve(file), StandardCharsets.UTF_8));
            while (found.find()) {
                keys.add(found.group(1));
            }
        }
        Matcher found = COMMAND_KEY.matcher(
                Files.readString(java.resolve("command/TradeCommands.java"), StandardCharsets.UTF_8));
        while (found.find()) {
            keys.add("command.nerocolonies.trade." + found.group(1));
        }
        assertTrue(keys.size() > 80, "the keys were found: " + keys.size());
        assertAllNamed(keys);
    }

    @Test
    @DisplayName("Ticks read as whole seconds, rounded up")
    void ticksToSeconds() {
        assertEquals(0L, TradeText.seconds(0L));
        assertEquals(0L, TradeText.seconds(-40L));
        assertEquals(1L, TradeText.seconds(1L));
        assertEquals(1L, TradeText.seconds(20L));
        assertEquals(2L, TradeText.seconds(21L));
        assertEquals(600L, TradeText.seconds(12_000L));
    }

    private static void assertAllNamed(List<String> keys) throws IOException {
        JsonObject lang = lang();
        TreeSet<String> missing = new TreeSet<>();
        for (String key : keys) {
            if (!lang.has(key)) {
                missing.add(key);
            }
        }
        assertEquals(new TreeSet<String>(), missing, "keys without an en_us line");
    }
}
