package za.co.neroland.nerocolonies.link;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.google.gson.JsonObject;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.colony.trade.ExpeditionKind;
import za.co.neroland.nerocolonies.colony.trade.TradeDesk;
import za.co.neroland.nerocolonies.colony.trade.TradeLane;
import za.co.neroland.nerocolonies.colony.trade.TradeView;

/** The JSON of the {@code trade} and {@code expeditions} sections, and how their actions read parameters. */
class ColonyLinkTradeTest {

    private static final UUID OWN = UUID.fromString("00000000-0000-4000-8000-0000000000a1");
    private static final UUID OTHER = UUID.fromString("00000000-0000-4000-8000-0000000000a2");

    private static TradeView view(TradeView.Away away) {
        TradeView.Order order = new TradeView.Order(Identifier.withDefaultNamespace("oak_log"), 256, 100, 64);
        TradeView.Lane lane = new TradeView.Lane(7L, OTHER, "Ridge", TradeLane.Status.UNDER_WAY, false, 64, 2L, 5L,
                "freight.nerocolonies.caravan", List.of(order));
        return new TradeView(OWN, "Harbour", true, 2, 2, 8, true, 64, 12L, 640L, 128L,
                List.of(new TradeView.Sister(OTHER, "Ridge", TradeView.Tie.LINKED, true)), List.of(lane), List.of(),
                List.of(new TradeView.Moving(false, "Ridge", "freight.nerocolonies.caravan", 64, 600L, 1200L),
                        new TradeView.Moving(true, "Ridge", "freight.nerocolonies.caravan", 32, -1L, -1L)), away);
    }

    private static TradeView.Away home() {
        return new TradeView.Away(true, null, 0, 0L, 0L, 3, 40, List.of(true, false, true), 4L);
    }

    @Test
    void tradeRowHasEveryDocumentedField() {
        JsonObject row = new JsonObject();
        ColonyLinkTrade.tradeFields(view(home()), row);
        assertEquals(Set.of("can_manage", "dock_level", "lane_limit", "load_stacks", "money", "items_on_dock",
                "credits_owed", "items_sent", "items_received", "sisters", "lanes", "incoming_lanes", "loads"),
                row.keySet());
        JsonObject lane = row.getAsJsonArray("lanes").get(0).getAsJsonObject();
        assertEquals(7L, lane.get("lane").getAsLong());
        assertEquals("under_way", lane.get("status").getAsString());
        assertEquals(OTHER.toString(), lane.get("other_colony").getAsString());
        JsonObject order = lane.getAsJsonArray("orders").get(0).getAsJsonObject();
        assertEquals("minecraft:oak_log", order.get("item").getAsString());
        assertEquals(256, order.get("keep").getAsInt());
        assertEquals(100, order.get("in_stock_there").getAsInt());
        assertEquals("linked", row.getAsJsonArray("sisters").get(0).getAsJsonObject().get("tie").getAsString());
    }

    @Test
    void aLoadWithoutATimetableHasNoTicks() {
        JsonObject row = new JsonObject();
        ColonyLinkTrade.tradeFields(view(home()), row);
        JsonObject out = row.getAsJsonArray("loads").get(0).getAsJsonObject();
        assertEquals("out", out.get("direction").getAsString());
        assertEquals(600L, out.get("ticks_left").getAsLong());
        JsonObject in = row.getAsJsonArray("loads").get(1).getAsJsonObject();
        assertEquals("in", in.get("direction").getAsString());
        assertTrue(in.get("ticks_left").isJsonNull());
        assertTrue(in.get("ticks_total").isJsonNull());
    }

    @Test
    void nothingSaysWhere() {
        JsonObject row = new JsonObject();
        ColonyLinkTrade.tradeFields(view(home()), row);
        ColonyLinkTrade.expeditionFields(view(home()), row);
        String text = row.toString();
        for (String word : List.of("\"x\"", "\"y\"", "\"z\"", "pos", "dimension", "owner", "player")) {
            assertFalse(text.contains(word), word);
        }
    }

    @Test
    void expeditionRowTellsWhatIsAwayAndWhatCouldLeave() {
        JsonObject idle = new JsonObject();
        ColonyLinkTrade.expeditionFields(view(home()), idle);
        assertTrue(idle.get("under_way").isJsonNull());
        assertEquals(3, idle.get("largest_party_now").getAsInt());
        assertEquals(ExpeditionKind.dockKinds().size(), idle.getAsJsonArray("kinds").size());
        assertFalse(idle.getAsJsonArray("kinds").get(1).getAsJsonObject().get("has_tool").getAsBoolean());

        JsonObject busy = new JsonObject();
        ColonyLinkTrade.expeditionFields(view(new TradeView.Away(true, ExpeditionKind.SURVEY, 2, 500L, 24_000L, 0, 3,
                List.of(true, false, true), 4L)), busy);
        JsonObject trip = busy.getAsJsonObject("under_way");
        assertEquals("survey", trip.get("kind").getAsString());
        assertEquals(2, trip.get("party").getAsInt());
        assertEquals(500L, trip.get("ticks_left").getAsLong());
    }

    @Test
    void parametersAreReadStrictly() {
        JsonObject params = new JsonObject();
        params.addProperty("lane", 7);
        params.addProperty("half", 1.5D);
        params.addProperty("text", "7");
        assertEquals(7L, ColonyLinkAccess.whole(params, "lane"));
        assertNull(ColonyLinkAccess.whole(params, "half"));
        assertNull(ColonyLinkAccess.whole(params, "text"));
        assertNull(ColonyLinkAccess.whole(params, "absent"));
        assertEquals(ExpeditionKind.FORAGE, ColonyLinkTrade.kind("forage"));
        assertNull(ColonyLinkTrade.kind("FORAGE!"));
    }

    @Test
    void everyRefusalTheActionsCanGetIsASentence() {
        for (String key : List.of(TradeDesk.NOT_ALLOWED, TradeDesk.NO_COLONY, TradeDesk.NO_LANE, TradeDesk.NO_DOCK,
                TradeDesk.NO_ITEM, TradeDesk.TOO_MANY_ORDERS, TradeDesk.EXPEDITIONS_OFF, TradeDesk.ONE_AT_A_TIME,
                TradeDesk.TOO_FEW, TradeDesk.NO_FOOD, TradeDesk.NO_TOOL)) {
            String text = ColonyLinkTrade.sentence(key);
            assertTrue(text.endsWith(".") && !text.contains("nerocolonies"), text);
            assertFalse(text.equals(ColonyLinkTrade.sentence("anything else")), key);
        }
    }
}
