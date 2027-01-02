package za.co.neroland.nerocolonies.colony.designs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

/** Every answer of the Design Book is a sentence somebody can read. */
class DesignTextsTest {

    private static JsonObject english() throws IOException {
        try (InputStream in = DesignTextsTest.class.getResourceAsStream("/assets/nerocolonies/lang/en_us.json");
                Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    @Test
    void everyAnswerAndEveryProblemHasASentence() throws IOException, IllegalAccessException {
        JsonObject texts = english();
        Set<String> seen = new HashSet<>();
        for (Field field : DesignDesk.class.getFields()) {
            String key = (String) field.get(null);
            assertTrue(texts.has(key), key);
            assertTrue(seen.add(key), key);
        }
        assertTrue(seen.size() > 20);
        for (DesignProblem problem : DesignProblem.values()) {
            assertTrue(texts.has(problem.langKey()), problem.langKey());
        }
        for (Design.Purpose purpose : Design.Purpose.values()) {
            assertTrue(texts.has("gui.nerocolonies.design.purpose." + purpose.id()));
            assertTrue(texts.has("gui.nerocolonies.design.purpose." + purpose.id() + ".tip"));
            assertEquals(purpose, Design.Purpose.byId(purpose.id()));
        }
        assertEquals(null, Design.Purpose.byId("castle"));
    }
}
