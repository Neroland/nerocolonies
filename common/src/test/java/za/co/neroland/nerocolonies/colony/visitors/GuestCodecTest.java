package za.co.neroland.nerocolonies.colony.visitors;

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

/** What the Inn keeps survives a save, one visit moves the clock once, and only generated names get in. */
class GuestCodecTest {

    private static final Identifier PARK = Identifier.fromNamespaceAndPath("nerocolonies", "park");

    private static ColonyVisitors.Account account() {
        ColonyVisitors.Account account = new ColonyVisitors.Account(new UUID(1, 2));
        account.fame = 42;
        account.policy = InnPolicy.CLOSED;
        account.till = 9;
        account.coins = 77L;
        account.guests.add(new Guest(new UUID(3, 4), 7, VisitorKind.MERCHANT, VisitorWay.CART, 1_000L, 48_000L, 35));
        return account;
    }

    private static JsonElement json(ColonyVisitors.Account account) {
        return ColonyVisitors.Account.CODEC.encodeStart(JsonOps.INSTANCE, account).result().orElseThrow();
    }

    private static ColonyVisitors.Account read(JsonElement json) {
        return ColonyVisitors.Account.CODEC.parse(JsonOps.INSTANCE, json).resultOrPartial(e -> { }).orElseThrow();
    }

    @Test
    @DisplayName("An Inn reads back unchanged")
    void roundTrip() {
        ColonyVisitors.Account account = account();
        account.guests.get(0).visited(PARK, 6, 2_500L);
        account.guests.get(0).asks = PARK;
        ColonyVisitors.Account back = read(json(account));
        assertEquals(json(account), json(back));
        assertEquals(42, back.fame());
        assertEquals(InnPolicy.CLOSED, back.policy());
        assertTrue(back.guests().get(0).saw(PARK));
    }

    @Test
    @DisplayName("A visit counts once: it moves the next one on")
    void visited() {
        Guest guest = account().guests.get(0);
        long due = guest.next;
        assertEquals(1, VisitorRules.owed(guest.next, due, guest.leaves, 0L));
        guest.visited(PARK, 6, due);
        assertEquals(0, VisitorRules.owed(guest.next, due, guest.leaves, 0L));
        assertEquals(due + VisitorRules.VISIT_EVERY, guest.next);
        assertEquals(41, guest.joy());
        assertEquals(1, guest.total());
    }

    @Test
    @DisplayName("Only a generated name is ever kept, and one broken row does not take the others with it")
    void names() {
        JsonObject json = json(account()).getAsJsonObject();
        json.getAsJsonArray("guests").get(0).getAsJsonObject().addProperty("name", "Steve");
        json.getAsJsonArray("guests").add(JsonParser.parseString("{\"id\": \"nobody\"}"));
        List<Guest> guests = read(json).guests();
        assertEquals(1, guests.size());
        assertEquals(Guest.NAME_KEYS + "0", guests.get(0).nameKey());
    }

    @Test
    @DisplayName("Takings become only what the day's budget and the till allow")
    void earn() {
        ColonyVisitors.Account account = new ColonyVisitors.Account(new UUID(1, 2));
        for (int i = 0; i < 500; i++) {
            account.earn(20, 5L);
        }
        assertTrue(account.till() <= VisitorRules.MAX_TILL, "the till has an end: " + account.till());
        assertNull(account.guest(new UUID(9, 9)));
    }
}
