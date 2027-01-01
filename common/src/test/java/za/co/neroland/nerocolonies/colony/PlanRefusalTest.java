package za.co.neroland.nerocolonies.colony;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.contents.TranslatableContents;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** What the Colony Planner tells a player about a building that can't go somewhere. */
class PlanRefusalTest {

    @Test
    @DisplayName("every reason has a text with as many blanks as it gets values")
    void textsMatchTheirValues() throws IOException {
        JsonObject lang;
        try (Reader reader = new InputStreamReader(PlanRefusalTest.class.getResourceAsStream(
                "/assets/nerocolonies/lang/en_us.json"), StandardCharsets.UTF_8)) {
            lang = JsonParser.parseReader(reader).getAsJsonObject();
        }
        for (PlanRefusal.Kind kind : PlanRefusal.Kind.values()) {
            assertNotNull(lang.get(kind.key()), kind.key());
            assertEquals(kind.blanks(), lang.get(kind.key()).getAsString().split("%s", -1).length - 1, kind.key());
        }
    }

    @Test
    @DisplayName("what a plan waits for is told with its blanks")
    void waitingTexts() throws IOException {
        JsonObject lang;
        try (Reader reader = new InputStreamReader(PlanRefusalTest.class.getResourceAsStream(
                "/assets/nerocolonies/lang/en_us.json"), StandardCharsets.UTF_8)) {
            lang = JsonParser.parseReader(reader).getAsJsonObject();
        }
        String plan = "message.nerocolonies.plan.";
        assertEquals("54 Hull Plating", String.format(lang.get(plan + "material").getAsString(), 54, "Hull Plating"));
        assertEquals(1, lang.get(plan + "waiting").getAsString().split("%s", -1).length - 1);
        assertEquals(1, lang.get(plan + "confirmed_waiting").getAsString().split("%s", -1).length - 1);
    }

    @Test
    @DisplayName("ground is refused just past the reach below and above the beacon, with the heights allowed")
    void heightLimits() {
        assertNull(PlanRefusal.height(60, 64, 4, 4));
        assertNull(PlanRefusal.height(68, 64, 4, 4));
        assertEquals(PlanRefusal.of(PlanRefusal.Kind.TOO_LOW, 59, 60, 68), PlanRefusal.height(59, 64, 4, 4));
        assertEquals(PlanRefusal.of(PlanRefusal.Kind.TOO_HIGH, 69, 60, 68), PlanRefusal.height(69, 64, 4, 4));
    }

    @Test
    @DisplayName("places are told as three numbers")
    void placesBecomeNumbers() {
        PlanRefusal uneven = PlanRefusal.of(PlanRefusal.Kind.UNEVEN, new BlockPos(1, 2, 3),
                new BlockPos(4, 9, 6), 2);
        Object[] values = ((TranslatableContents) uneven.message().getContents()).getArgs();
        assertEquals(PlanRefusal.Kind.UNEVEN.blanks(), values.length);
        assertEquals(9, values[4]);
    }
}
