package za.co.neroland.nerocolonies.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerolandcore.plan.PlanCode;

/**
 * Server &rarr; client: a share code the player asked for, to put on their clipboard. Since 1.16.0. Blocks only.
 *
 * @param menu the container id of the menu it was asked for in
 */
public record DesignCodePayload(int menu, String code) implements CustomPacketPayload {

    //? if >=1.20.5 {
    public static final Type<DesignCodePayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "design_code"));
    //?} else {
    /*public static final Type<DesignCodePayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "design_code"), DesignCodePayload.class);
    *///?}

    public static final StreamCodec<RegistryFriendlyByteBuf, DesignCodePayload> STREAM_CODEC =
            StreamCodec.of(DesignCodePayload::write, DesignCodePayload::read);

    static void write(FriendlyByteBuf buf, DesignCodePayload payload) {
        buf.writeVarInt(payload.menu);
        buf.writeUtf(payload.code, PlanCode.LONGEST_TEXT);
    }

    static DesignCodePayload read(FriendlyByteBuf buf) {
        return new DesignCodePayload(buf.readVarInt(), buf.readUtf(PlanCode.LONGEST_TEXT));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
