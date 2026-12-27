package za.co.neroland.nerocolonies.colony.trade;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.world.item.ItemStack;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.data.LenientCodecs;

/**
 * Goods that arrived and lie on a colony's dock until they are paid for and there is room in storage
 * (since 1.10.0).
 *
 * @param from  the colony that sent them; empty for goods that came home
 * @param goods the stacks, which are nowhere else
 * @param price credits still owed to the sender's owner, 0 once settled
 * @param since the overworld time they arrived
 */
public record Parcel(Optional<UUID> from, List<ItemStack> goods, long price, long since) {

    static final Codec<Parcel> CODEC = RecordCodecBuilder.create(in -> in.group(
            Colony.UUID_CODEC.optionalFieldOf("from").forGetter(Parcel::from),
            LenientCodecs.list(() -> ItemStack.CODEC, "parcel item").fieldOf("goods").forGetter(Parcel::goods),
            Codec.LONG.optionalFieldOf("price", 0L).forGetter(Parcel::price),
            Codec.LONG.optionalFieldOf("since", 0L).forGetter(Parcel::since)
    ).apply(in, Parcel::new));

    /** How long an unpaid parcel waits before it is sent back: three days. */
    static final long PAY_WITHIN = 72_000L;

    public Parcel {
        goods = new ArrayList<>(goods);
    }

    Parcel paid() {
        return new Parcel(this.from, this.goods, 0L, this.since);
    }

    int items() {
        return this.goods.stream().mapToInt(ItemStack::getCount).sum();
    }
}
