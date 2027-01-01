package za.co.neroland.nerocolonies.network;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.netty.buffer.Unpooled;

import net.minecraft.network.FriendlyByteBuf;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.colony.visitors.InnView;

/** The Reception Desk's view and its clicks survive the wire. */
class InnWireTest {

    @Test
    @DisplayName("A view reads back unchanged")
    void views() {
        InnViewPayload payload = new InnViewPayload(7, true, "message.nerocolonies.inn.welcome", true,
                InnView.exhibit("Example"));
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        InnViewPayload.write(buf, payload);
        assertEquals(payload, InnViewPayload.read(buf));
        assertEquals(0, buf.readableBytes());
        buf.release();
    }

    @Test
    @DisplayName("Every click reads back unchanged")
    void intents() {
        for (int action : new int[] {InnIntents.POLICY, InnIntents.WELCOME, InnIntents.DECLINE}) {
            InnIntentPayload payload = new InnIntentPayload(3, action, -412);
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            InnIntentPayload.write(buf, payload);
            assertEquals(payload, InnIntentPayload.read(buf));
            assertEquals(0, buf.readableBytes());
            buf.release();
        }
    }
}
