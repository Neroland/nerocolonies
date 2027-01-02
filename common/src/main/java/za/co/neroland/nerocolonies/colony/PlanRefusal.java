package za.co.neroland.nerocolonies.colony;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.block.Block;

/**
 * Why a building can't be planned, or doesn't fit where a player wants it (since 2.0.0). Shown to the player
 * who asked and kept nowhere.
 *
 * @param kind what stands in the way
 * @param args what the kind's text needs, in order
 */
public record PlanRefusal(Kind kind, List<Object> args) {

    /** What can stand in the way. The number is how many values its text takes. */
    public enum Kind {
        // Why it isn't on the planner's list.
        /** Nothing a player could change: a higher level, another colony type, or a file without a grid. */
        HIDDEN(0),
        STAGE(1), RESEARCH(1), TOO_BIG(0), BUILT(0),
        // Why it doesn't fit at a spot.
        CLAIM(2), NOT_LOADED(0), UNEVEN(7), TOO_LOW(3), TOO_HIGH(3), NEIGHBOUR(2), NEIGHBOUR_UNKNOWN(1),
        WORK_SITE(1), IN_THE_WAY(4), HOLLOW(3), LIVING_TREE(0);

        private final int blanks;

        Kind(int blanks) {
            this.blanks = blanks;
        }

        public int blanks() {
            return this.blanks;
        }

        public String key() {
            return "message.nerocolonies.plan.why." + name().toLowerCase(Locale.ROOT);
        }
    }

    public static PlanRefusal of(Kind kind, Object... args) {
        return new PlanRefusal(kind, List.copyOf(Arrays.asList(args)));
    }

    /**
     * Whether ground at this height is refused, and why.
     *
     * @return the refusal, or {@code null} when the height is fine
     */
    public static PlanRefusal height(int ground, int beacon, int drop, int lift) {
        if (ground < beacon - drop) {
            return of(Kind.TOO_LOW, ground, beacon - drop, beacon + lift);
        }
        return ground > beacon + lift ? of(Kind.TOO_HIGH, ground, beacon - drop, beacon + lift) : null;
    }

    /** The reason as a sentence. */
    public MutableComponent message() {
        return Component.translatable(this.kind.key(), values());
    }

    private Object[] values() {
        return this.args.stream().flatMap(PlanRefusal::shown).toArray();
    }

    private static java.util.stream.Stream<Object> shown(Object value) {
        if (value instanceof Block block) {
            return java.util.stream.Stream.of(block.getName());
        }
        if (value instanceof BlockPos pos) {
            return java.util.stream.Stream.of(pos.getX(), pos.getY(), pos.getZ());
        }
        return java.util.stream.Stream.of(value);
    }
}
