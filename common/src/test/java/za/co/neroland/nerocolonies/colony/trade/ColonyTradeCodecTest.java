package za.co.neroland.nerocolonies.colony.trade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

/** What the {@code nerocolonies:trade} store keeps survives a save, and holds nobody but Nerans. */
class ColonyTradeCodecTest {

    private static final UUID HOME = UUID.fromString("5a1d2c3b-7e4f-4a6b-8c9d-0e1f2a3b4c5d");
    private static final UUID AWAY = UUID.fromString("0c0d0e0f-7e4f-4a6b-8c9d-0e1f2a3b4c5d");
    private static final Identifier BREAD = Identifier.fromNamespaceAndPath("minecraft", "bread");

    //? if <1.20.5 {
    /*@org.junit.jupiter.api.BeforeAll
    static void registries() { // the item codec of these lines looks into the item registry when it is built
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }
    *///?}

    private static JsonElement save(ColonyTrade.Account account) {
        return ColonyTrade.Account.CODEC.encodeStart(JsonOps.INSTANCE, account).result().orElseThrow();
    }

    private static ColonyTrade.Account load(JsonElement saved) {
        return ColonyTrade.Account.CODEC.parse(JsonOps.INSTANCE, saved).result().orElseThrow();
    }

    @Test
    void anAccountRoundTrips() {
        ColonyTrade.Account account = new ColonyTrade.Account(HOME);
        account.sisters.add(AWAY);
        account.asked.add(AWAY);
        TradeLane lane = new TradeLane(7L, AWAY, List.of(), 32, true, 5L, 9L, List.of(), 1234L);
        assertTrue(lane.order(BREAD, 64));
        account.lanes.add(lane);
        Expedition.Traveller mara = new Expedition.Traveller(
                Optional.of(Identifier.fromNamespaceAndPath("nerocolonies", "miner")), 42, true, 99L, "Mara");
        account.expeditions.add(new Expedition(3L, ExpeditionKind.PROSPECT, List.of(mara, mara), List.of(), 10L, 20L));
        account.sent = 640L;
        account.received = 64L;
        account.trips = 2;

        ColonyTrade.Account read = load(save(account));
        assertEquals(HOME, read.colony());
        assertEquals(account.sisters(), read.sisters());
        assertEquals(account.asked(), read.asked());
        TradeLane again = read.lane(7L);
        assertEquals(AWAY, again.to());
        assertEquals(List.of(new TradeLane.Order(BREAD, 64)), again.orders());
        assertEquals(32, again.reserve());
        assertTrue(again.paused());
        assertEquals(5L, again.ask());
        assertEquals(9L, again.bid());
        assertEquals(1234L, again.loadingSince());
        assertEquals(account.expeditions(), read.expeditions(), "whoever left is who comes home");
        assertEquals(640L, read.sent());
        assertEquals(64L, read.received());
        assertEquals(2, read.trips());
    }

    @Test
    void aSparseRowLoads() {
        ColonyTrade.Account read = load(JsonParser.parseString("{\"colony\":"
                + save(new ColonyTrade.Account(HOME)).getAsJsonObject().get("colony") + "}"));
        assertTrue(read.lanes().isEmpty());
        assertTrue(read.expeditions().isEmpty());
        assertEquals(0, read.waiting());
    }

    @Test
    void aLaneHoldsEightOrdersAndZeroRemovesOne() {
        TradeLane lane = new TradeLane(1L, AWAY, List.of(), 0, false, 0L, 0L, List.of(), 0L);
        for (int i = 0; i < TradeRules.MAX_ORDERS; i++) {
            assertTrue(lane.order(Identifier.fromNamespaceAndPath("test", "item" + i), 10));
        }
        assertFalse(lane.order(BREAD, 10));
        assertTrue(lane.order(Identifier.fromNamespaceAndPath("test", "item0"), 0));
        assertTrue(lane.order(BREAD, 1_000_000));
        assertEquals(TradeRules.MAX_KEEP, lane.orders().get(lane.orders().size() - 1).keep());
    }
}
