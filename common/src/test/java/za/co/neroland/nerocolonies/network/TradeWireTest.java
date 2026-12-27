package za.co.neroland.nerocolonies.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;

import io.netty.buffer.Unpooled;

import net.minecraft.network.FriendlyByteBuf;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.colony.trade.TradeView;
import za.co.neroland.nerocolonies.menu.TradeShowcase;

/** The Trade Dock's view and its clicks survive the wire. */
class TradeWireTest {

    private static TradeViewPayload roundTrip(TradeViewPayload payload) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            TradeViewPayload.write(buf, payload);
            TradeViewPayload read = TradeViewPayload.read(buf);
            assertEquals(0, buf.readableBytes(), "every byte written is read back");
            return read;
        } finally {
            buf.release();
        }
    }

    private static TradeIntentPayload roundTrip(TradeIntentPayload payload) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            TradeIntentPayload.write(buf, payload);
            TradeIntentPayload read = TradeIntentPayload.read(buf);
            assertEquals(0, buf.readableBytes(), "every byte written is read back");
            return read;
        } finally {
            buf.release();
        }
    }

    @Test
    @DisplayName("A full view reads back unchanged")
    void viewRoundTrips() {
        TradeView view = TradeShowcase.view(new UUID(4L, 5L), "Example");
        TradeViewPayload payload = new TradeViewPayload(7, true, "message.nerocolonies.trade.done", true,
                List.of(1L, 2L, 3L), view);
        assertEquals(payload, roundTrip(payload));
        assertFalse(view.manage(), "an example can not be changed");
    }

    @Test
    @DisplayName("A colony with no trade, no dock and nobody away reads back unchanged")
    void emptyViewRoundTrips() {
        TradeView view = new TradeView(new UUID(1L, 1L), "", true, 0, 0, 0, true, 0, 0L, 0L, 0L, List.of(),
                List.of(), List.of(), List.of(),
                new TradeView.Away(false, null, 0, 0L, 0L, 0, 0, List.of(false, false, false), 0L));
        TradeViewPayload payload = new TradeViewPayload(1, false, "", false, List.of(), view);
        assertEquals(payload, roundTrip(payload));
    }

    @Test
    @DisplayName("Every action reads back unchanged; an unknown one is not valid")
    void intentsRoundTrip() {
        for (int op = TradeIntentPayload.OP_LINK_NAME; op <= TradeIntentPayload.OP_EXPEDITION; op++) {
            TradeIntentPayload payload = new TradeIntentPayload(3, op, new UUID(8L, 9L), 12L, 640L,
                    "minecraft:iron_ingot");
            assertEquals(payload, roundTrip(payload));
            assertTrue(payload.validOp());
        }
        assertFalse(new TradeIntentPayload(3, 99, TradeIntentPayload.NOBODY, 0L, 0L, "").validOp());
        assertFalse(new TradeIntentPayload(3, -1, TradeIntentPayload.NOBODY, 0L, 0L, "").validOp());
    }
}
