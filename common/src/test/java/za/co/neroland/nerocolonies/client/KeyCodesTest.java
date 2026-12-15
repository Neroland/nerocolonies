package za.co.neroland.nerocolonies.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * Key codes come from {@code InputConstants}: Minecraft 26.3 changed their values, so a key written as a number is
 * right on some lines and another key on the rest.
 */
class KeyCodesTest {

    private static final Pattern HARDCODED = Pattern.compile(
            "int\\s+KEY_\\w+\\s*=\\s*-?\\d|(?:\\bkey|\\bkeyCode|\\.key\\(\\))\\s*[!=]=\\s*-?\\d");

    private static Path sources() {
        Path dir = Path.of("").toAbsolutePath();
        while (dir != null && !Files.isDirectory(dir.resolve("common/src/main/java"))) {
            dir = dir.getParent();
        }
        if (dir == null) {
            throw new IllegalStateException("repository root not found");
        }
        return dir.resolve("common/src/main/java");
    }

    @Test
    void noKeyCodeIsWrittenAsANumber() throws IOException {
        List<Path> java;
        try (Stream<Path> files = Files.walk(sources())) {
            java = files.filter(p -> p.toString().endsWith(".java")).toList();
        }
        assertFalse(java.isEmpty(), "no sources scanned");
        for (Path file : java) {
            assertFalse(HARDCODED.matcher(Files.readString(file, StandardCharsets.UTF_8)).find(),
                    file.getFileName() + " hardcodes a key code; use InputConstants");
        }
    }

    @Test
    void thePatternCatchesTheOldForms() {
        assertTrue(HARDCODED.matcher("private static final int KEY_ENTER = 257;").find());
        assertTrue(HARDCODED.matcher("if (event.key() == 257) {").find());
        assertFalse(HARDCODED.matcher("event.key() == InputConstants.KEY_RETURN").find());
    }
}
