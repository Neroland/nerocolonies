package za.co.neroland.nerocolonies.colony.trade;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import za.co.neroland.nerolandcore.freight.FreightTicket;
import za.co.neroland.nerocolonies.colony.Colony;

/**
 * A shipment a carrier has in its care (since 1.10.0). The goods themselves are the carrier's; this only
 * remembers what they were, so a lane does not order them twice.
 *
 * @param lane   the lane that sent it, or 0 for goods on their way back
 * @param price  credits the buyer owes when it arrives
 * @param counts how many of each item it holds
 */
public record Load(long lane, UUID from, UUID to, FreightTicket ticket, long price, Map<Identifier, Integer> counts) {

    static final Codec<Load> CODEC = RecordCodecBuilder.create(in -> in.group(
            Codec.LONG.fieldOf("lane").forGetter(Load::lane),
            Colony.UUID_CODEC.fieldOf("from").forGetter(Load::from),
            Colony.UUID_CODEC.fieldOf("to").forGetter(Load::to),
            FreightTicket.CODEC.fieldOf("ticket").forGetter(Load::ticket),
            Codec.LONG.optionalFieldOf("price", 0L).forGetter(Load::price),
            Codec.unboundedMap(Identifier.CODEC, Codec.INT).optionalFieldOf("counts", Map.of())
                    .forGetter(Load::counts)
    ).apply(in, Load::new));

    static Map<Identifier, Integer> count(List<ItemStack> goods) {
        Map<Identifier, Integer> counts = new LinkedHashMap<>();
        for (ItemStack stack : goods) {
            counts.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()), stack.getCount(), Integer::sum);
        }
        return counts;
    }

    public int items() {
        return this.counts.values().stream().mapToInt(Integer::intValue).sum();
    }
}
