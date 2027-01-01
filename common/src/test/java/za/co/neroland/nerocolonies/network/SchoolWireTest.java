package za.co.neroland.nerocolonies.network;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.netty.buffer.Unpooled;

import net.minecraft.network.FriendlyByteBuf;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.colony.school.SchoolView;

/** The School Board's view and its clicks survive the wire. */
class SchoolWireTest {

    @Test
    @DisplayName("A view reads back unchanged")
    void views() {
        SchoolViewPayload payload = new SchoolViewPayload(7, true, "message.nerocolonies.school.learns", true,
                SchoolView.exhibit("Example"));
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        SchoolViewPayload.write(buf, payload);
        assertEquals(payload, SchoolViewPayload.read(buf));
        assertEquals(0, buf.readableBytes());
        buf.release();
    }

    @Test
    @DisplayName("A chosen trade, or none, reads back unchanged")
    void intents() {
        for (String trade : new String[] {"", "nerocolonies:toolsmith"}) {
            SchoolIntentPayload payload = new SchoolIntentPayload(3, 412, trade);
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            SchoolIntentPayload.write(buf, payload);
            assertEquals(payload, SchoolIntentPayload.read(buf));
            assertEquals(0, buf.readableBytes());
            buf.release();
        }
    }
}
