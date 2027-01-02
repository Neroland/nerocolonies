package za.co.neroland.nerocolonies.link;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import java.util.Set;

import com.google.gson.JsonObject;

import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.colony.orders.OrderDesk;
import za.co.neroland.nerocolonies.colony.orders.OrderView;

/** The {@code orders} section: its documented fields, and nothing about who or where. */
class ColonyLinkOrdersTest {

    private static JsonObject row(boolean makes) {
        JsonObject row = new JsonObject();
        ColonyLinkOrders.orderFields(OrderView.exhibit("Harbour"), makes, row);
        return row;
    }

    @Test
    void rowHasEveryDocumentedField() {
        assertEquals(Set.of("can_manage", "enabled", "order_limit", "largest_count", "has_counter", "items_waiting",
                "orders_finished", "orders", "can_make_count"), row(false).keySet());
        JsonObject once = row(true).getAsJsonArray("orders").get(0).getAsJsonObject();
        assertEquals(Set.of("order", "item", "count", "keep", "made", "state", "missing"), once.keySet());
        assertEquals("making", once.get("state").getAsString());
        JsonObject keep = row(true).getAsJsonArray("orders").get(1).getAsJsonObject();
        assertEquals(41, keep.get("in_stock").getAsInt());
        JsonObject make = row(true).getAsJsonArray("can_make").get(0).getAsJsonObject();
        assertEquals(Set.of("item", "in_stock", "trade"), make.keySet());
    }

    @Test
    void nothingSaysWhoOrWhere() {
        String text = row(true).toString();
        for (String word : List.of("\"x\"", "\"y\"", "\"z\"", "pos", "dimension", "owner", "player", "uuid")) {
            assertFalse(text.contains(word), word);
        }
    }

    @Test
    void everyRefusalHasItsOwnSentence() {
        for (String key : List.of(OrderDesk.NOT_ALLOWED, OrderDesk.OFF, OrderDesk.CANNOT_MAKE, OrderDesk.BAD_COUNT,
                OrderDesk.TOO_MANY, OrderDesk.NO_ORDER)) {
            assertFalse(ColonyLinkOrders.sentence(key).equals(ColonyLinkOrders.sentence("anything else")), key);
        }
    }
}
