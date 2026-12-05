package za.co.neroland.nerocolonies.network;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import za.co.neroland.nerocolonies.NeroColoniesCommon;

/**
 * Client &rarr; server, once per connection: the colonies this computer remembers having the needs
 * overlay on for, most recent first. Since 1.0.3.
 *
 * <p>The server switches the overlay back on for the first of them that exists and that the player
 * may still watch, and otherwise does nothing (see {@link NeedsHud#resume}). The ids are only looked
 * up, never trusted.
 */
public record NeedsResumePayload(List<String> colonyIds) implements CustomPacketPayload {

    /** The most ids one payload carries. */
    public static final int MAX_IDS = 16;

    private static final int MAX_ID_CHARS = 64;

    //? if >=1.20.5 {
    public static final Type<NeedsResumePayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "needs_resume"));
    //?} else {
    /*public static final Type<NeedsResumePayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "needs_resume"), NeedsResumePayload.class);
    *///?}

    public static final StreamCodec<RegistryFriendlyByteBuf, NeedsResumePayload> STREAM_CODEC =
            StreamCodec.of(NeedsResumePayload::write, NeedsResumePayload::read);

    public NeedsResumePayload {
        List<String> ids = new ArrayList<>();
        if (colonyIds != null) {
            for (String id : colonyIds) {
                if (ids.size() >= MAX_IDS) {
                    break;
                }
                if (id != null && !id.isEmpty() && id.length() <= MAX_ID_CHARS) {
                    ids.add(id);
                }
            }
        }
        colonyIds = List.copyOf(ids);
    }

    private static void write(RegistryFriendlyByteBuf buf, NeedsResumePayload payload) {
        buf.writeVarInt(payload.colonyIds.size());
        for (String id : payload.colonyIds) {
            buf.writeUtf(id, MAX_ID_CHARS);
        }
    }

    private static NeedsResumePayload read(RegistryFriendlyByteBuf buf) {
        int count = buf.readVarInt();
        if (count < 0 || count > MAX_IDS) {
            throw new IllegalArgumentException("Too many colony ids: " + count);
        }
        List<String> ids = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            ids.add(buf.readUtf(MAX_ID_CHARS));
        }
        return new NeedsResumePayload(ids);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
