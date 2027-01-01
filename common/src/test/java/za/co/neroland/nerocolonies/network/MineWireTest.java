package za.co.neroland.nerocolonies.network;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import io.netty.buffer.Unpooled;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.colony.mine.MineCycle;
import za.co.neroland.nerocolonies.colony.mine.MineView;

/** The Mine Desk's view and its clicks survive the wire. */
class MineWireTest {

    @Test
    @DisplayName("A view reads back unchanged, in every status")
    void views() {
        Identifier iron = Identifier.fromNamespaceAndPath("nerocolonies", "iron");
        for (MineCycle.Status status : MineCycle.Status.values()) {
            MineView view = new MineView("Example", true, true, 2, true, 48, 96, 32, true, status,
                    "nerocolonies:iron", 1, 48, 5_000_000_000L, List.of(new MineView.Ore(iron, iron, "")),
                    List.of(new MineView.Floor(24, 100, true), new MineView.Floor(48, 3, false)),
                    List.of(new MineView.Seen(4, true, 48, false)));
            MineViewPayload payload = new MineViewPayload(7, false, "message.nerocolonies.mine.opened", true, view);
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            MineViewPayload.write(buf, payload);
            assertEquals(payload, MineViewPayload.read(buf));
            assertEquals(0, buf.readableBytes());
            buf.release();
        }
    }

    @Test
    @DisplayName("Every action reads back unchanged")
    void intents() {
        for (int op = MineIntentPayload.OP_OPEN; op <= MineIntentPayload.OP_CLOSE; op++) {
            MineIntentPayload payload = new MineIntentPayload(3, op, 64, "nerocolonies:iron");
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            MineIntentPayload.write(buf, payload);
            assertEquals(payload, MineIntentPayload.read(buf));
            assertEquals(0, buf.readableBytes());
            buf.release();
        }
    }
}
