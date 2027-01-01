package za.co.neroland.nerocolonies.colony.streets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;

import net.minecraft.core.BlockPos;

import org.junit.jupiter.api.Test;

/** What the {@code nerocolonies:streets} store keeps survives a save and names nobody. */
class ColonyStreetsCodecTest {

    private static final UUID HOME = UUID.fromString("5a1d2c3b-7e4f-4a6b-8c9d-0e1f2a3b4c5d");

    private static JsonObject save(ColonyStreets.Account account) {
        return ColonyStreets.Account.CODEC.encodeStart(JsonOps.INSTANCE, account).result().orElseThrow()
                .getAsJsonObject();
    }

    private static ColonyStreets.Account load(JsonObject saved) {
        return ColonyStreets.Account.CODEC.parse(JsonOps.INSTANCE, saved).result().orElseThrow();
    }

    @Test
    void anAccountRoundTrips() {
        ColonyStreets.Account account = new ColonyStreets.Account(HOME);
        ColonyStreets.Middle middle = new ColonyStreets.Middle(BlockPos.asLong(4, 64, -7), StreetRules.STREET,
                StreetRules.WIDE, true);
        account.middles.put(middle.column(), middle);
        Piece lamp = new Piece(StreetPart.LAMP, BlockPos.asLong(6, 64, -7), 1);
        Piece stop = new Piece(StreetPart.STOP, BlockPos.asLong(6, 65, -3), 3);
        account.stands(stop);
        assertTrue(account.add(lamp));
        assertFalse(account.add(lamp), "a block waits once");
        account.stops.add(stop.pos());
        account.line = List.of(new Piece(StreetPart.TRACK, BlockPos.asLong(4, 65, -7), 0));
        account.ownLine = true;
        account.lanes.add(99L);

        JsonObject saved = save(account);
        assertEquals(Set.of("colony", "middles", "queue", "built", "stops", "line", "own_line", "lanes"),
                saved.keySet());
        ColonyStreets.Account read = load(saved);
        assertEquals(HOME, read.colony());
        assertEquals(1, read.streets(StreetRules.WIDE));
        assertEquals(0, read.streets(StreetRules.STREET));
        assertTrue(read.middles.get(middle.column()).drawn);
        assertEquals(List.of(lamp), read.queue);
        assertEquals(stop, read.at(stop.pos()));
        assertEquals(account.stops(), read.stops());
        assertEquals(account.line, read.line);
        assertTrue(read.ownLine);
        assertEquals(account.lanes, read.lanes);
    }

    @Test
    void aBrokenRowCostsOnlyItself() {
        ColonyStreets.Account account = new ColonyStreets.Account(HOME);
        account.add(new Piece(StreetPart.KERB, 5L, 0));
        JsonObject saved = save(account);
        JsonObject broken = new JsonObject();
        broken.addProperty("part", "nothing_like_this");
        saved.getAsJsonArray("queue").add(broken);
        assertEquals(1, load(saved).waiting());
    }
}
