package za.co.neroland.nerocolonies.network;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import io.netty.buffer.Unpooled;

import net.minecraft.network.FriendlyByteBuf;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.colony.tour.TourDesk;
import za.co.neroland.nerocolonies.colony.tour.Words;

/** What a tour tells its guest, what can be toured and the clicks survive the wire. */
class TourWireTest {

    @Test
    @DisplayName("A stop reads back unchanged")
    void stops() {
        TourViewPayload payload = new TourViewPayload(TourViewPayload.HERE, 3, 12, new Words("a.mill", List.of("II")),
                2, "a.line", List.of(new Words("a.works", List.of("a.miller", "2"))),
                List.of(new Words("a.waits", List.of())), Words.NONE, TourViewPayload.WAITS);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        TourViewPayload.write(buf, payload);
        assertEquals(payload, TourViewPayload.read(buf));
        assertEquals(0, buf.readableBytes());
        buf.release();
    }

    @Test
    @DisplayName("The choices read back unchanged")
    void choices() {
        TourChoicesPayload payload = new TourChoicesPayload(4, "Example", "", 9,
                List.of(new TourDesk.Trade("m:miller", "profession.m.miller")), List.of("m", "n"));
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        TourChoicesPayload.write(buf, payload);
        assertEquals(payload, TourChoicesPayload.read(buf));
        assertEquals(0, buf.readableBytes());
        buf.release();
    }

    @Test
    @DisplayName("A click reads back unchanged")
    void clicks() {
        for (TourIntentPayload payload : List.of(TourIntentPayload.of(TourIntentPayload.NEXT),
                new TourIntentPayload(TourIntentPayload.START, 4, "mod", "nerospace"))) {
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            TourIntentPayload.write(buf, payload);
            assertEquals(payload, TourIntentPayload.read(buf));
            assertEquals(0, buf.readableBytes());
            buf.release();
        }
    }
}
