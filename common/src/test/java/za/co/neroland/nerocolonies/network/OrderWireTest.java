package za.co.neroland.nerocolonies.network;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import io.netty.buffer.Unpooled;

import net.minecraft.network.FriendlyByteBuf;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.colony.orders.OrderView;

/** The Order Board's view and its clicks survive the wire. */
class OrderWireTest {

    @Test
    @DisplayName("A view reads back unchanged")
    void views() {
        for (OrderView view : List.of(
                new OrderView("Example", false, true, 16, 1024, true, 96, 12, List.of(), List.of()),
                new OrderView("", true, false, 16, 1024, false, 0, 0, List.of(), List.of()))) {
            OrderViewPayload payload = new OrderViewPayload(7, true, "message.nerocolonies.orders.placed", true, true,
                    view);
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            OrderViewPayload.write(buf, payload);
            assertEquals(payload, OrderViewPayload.read(buf));
            assertEquals(0, buf.readableBytes());
            buf.release();
        }
    }

    @Test
    @DisplayName("Every action reads back unchanged")
    void intents() {
        for (int op = OrderIntentPayload.OP_ONCE; op <= OrderIntentPayload.OP_CHANGE; op++) {
            OrderIntentPayload payload = new OrderIntentPayload(3, op, 12L, 64, "minecraft:bread");
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            OrderIntentPayload.write(buf, payload);
            assertEquals(payload, OrderIntentPayload.read(buf));
            assertEquals(0, buf.readableBytes());
            buf.release();
        }
    }
}
