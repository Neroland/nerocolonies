package za.co.neroland.nerocolonies.colony.school;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** What the School keeps of a Neran survives a save, and nothing a player typed gets into it. */
class PupilCodecTest {

    private static final Identifier SMITH = Identifier.fromNamespaceAndPath("nerocolonies", "toolsmith");
    private static final Identifier FARMER = Identifier.fromNamespaceAndPath("nerocolonies", "farmer");

    @Test
    @DisplayName("A row reads back unchanged")
    void roundTrip() {
        ColonySchool.Account account = new ColonySchool.Account(new UUID(1, 2), List.of());
        Pupil row = account.row(new UUID(3, 4), 500L);
        row.name = "neran.nerocolonies.name.7";
        row.child = true;
        row.talent = FARMER;
        row.wish = SMITH;
        row.trade = FARMER;
        row.level = 4;
        row.lean.put(FARMER, 9);
        row.known.put(SMITH, 120);
        row.masteries.add(FARMER);
        row.lessons = 3;
        row.lessonAt = 77L;
        row.visitAt = 88L;
        JsonElement json = ColonySchool.Account.CODEC.encodeStart(JsonOps.INSTANCE, account).result().orElseThrow();
        ColonySchool.Account back = ColonySchool.Account.CODEC.parse(JsonOps.INSTANCE, json).result().orElseThrow();
        assertEquals(json, ColonySchool.Account.CODEC.encodeStart(JsonOps.INSTANCE, back).result().orElseThrow());
        Pupil read = back.peek(new UUID(3, 4));
        assertTrue(read.master(FARMER) && !read.master(SMITH) && !read.master(null));
        assertEquals(SMITH, read.wish());
        assertEquals(3, read.lessons());
    }

    @Test
    @DisplayName("Only a generated name is ever kept")
    void names() {
        assertEquals("neran.nerocolonies.name.7", Pupil.generated("neran.nerocolonies.name.7"));
        assertEquals("", Pupil.generated("Steve"));
        JsonObject json = ColonySchool.Account.CODEC.encodeStart(JsonOps.INSTANCE,
                new ColonySchool.Account(new UUID(1, 2), List.of(new Pupil(new UUID(3, 4), 0L))))
                .result().orElseThrow().getAsJsonObject();
        json.getAsJsonArray("pupils").get(0).getAsJsonObject().addProperty("name", "Steve");
        assertEquals("", ColonySchool.Account.CODEC.parse(JsonOps.INSTANCE, json).result().orElseThrow()
                .pupils().get(0).name);
    }

    @Test
    @DisplayName("One broken row does not take the others with it")
    void brokenRow() {
        JsonObject json = ColonySchool.Account.CODEC.encodeStart(JsonOps.INSTANCE,
                new ColonySchool.Account(new UUID(1, 2), List.of(new Pupil(new UUID(3, 4), 0L))))
                .result().orElseThrow().getAsJsonObject();
        json.getAsJsonArray("pupils").add(JsonParser.parseString("{\"neran\": \"nobody\"}"));
        assertEquals(1, ColonySchool.Account.CODEC.parse(JsonOps.INSTANCE, json).resultOrPartial(e -> { })
                .orElseThrow().pupils().size());
    }

    @Test
    @DisplayName("Somebody who comes home under a new id keeps what it learned, once")
    void move() {
        ColonySchool.Account account = new ColonySchool.Account(new UUID(1, 2), List.of());
        account.row(new UUID(3, 4), 0L).known.put(SMITH, 50);
        account.move(new UUID(3, 4), new UUID(5, 6), 9L);
        assertNull(account.peek(new UUID(3, 4)));
        assertEquals(50, account.peek(new UUID(5, 6)).known.get(SMITH));
        assertEquals(1, account.pupils().size());
    }

    @Test
    @DisplayName("There is an end to the rows: whoever was not seen for longest goes")
    void most() {
        ColonySchool.Account account = new ColonySchool.Account(new UUID(1, 2), List.of());
        for (int i = 0; i <= ColonySchool.MOST_ROWS; i++) {
            account.row(new UUID(0, i), i);
        }
        assertEquals(ColonySchool.MOST_ROWS, account.pupils().size());
        assertNull(account.peek(new UUID(0, 0)));
    }
}
