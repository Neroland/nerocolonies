package za.co.neroland.nerocolonies.colony.orders;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

/**
 * One order of a colony (since 1.13.0): make {@code count} once, or keep {@code count} in storage. Who placed it is
 * never stored.
 *
 * @param made how many of a one-off order are finished
 */
public record Order(long id, Identifier item, int count, boolean keep, int made) {

    static final Codec<Order> CODEC = RecordCodecBuilder.create(in -> in.group(
            Codec.LONG.fieldOf("id").forGetter(Order::id),
            Identifier.CODEC.fieldOf("item").forGetter(Order::item),
            Codec.INT.fieldOf("count").forGetter(Order::count),
            Codec.BOOL.optionalFieldOf("keep", false).forGetter(Order::keep),
            Codec.INT.optionalFieldOf("made", 0).forGetter(Order::made)
    ).apply(in, Order::new));

    public Order {
        count = Math.max(1, count);
        made = keep ? 0 : Math.max(0, Math.min(count, made));
    }

    Order withMade(int now) {
        return new Order(this.id, this.item, this.count, this.keep, now);
    }

    Order withCount(int now) {
        return new Order(this.id, this.item, now, this.keep, this.made);
    }

    /** Whether a one-off order has everything it asked for. */
    public boolean done() {
        return !this.keep && this.made >= this.count;
    }
}
