package za.co.neroland.nerocolonies.colony.streets;

import net.minecraft.util.StringRepresentable;

/** How a tram track lies in its block: straight, round a corner, or up a ramp. Saved by number: append only. */
public enum TrackShape implements StringRepresentable {
    NORTH_SOUTH("north_south", Turn.NORTH, Turn.SOUTH, false),
    EAST_WEST("east_west", Turn.WEST, Turn.EAST, false),
    SOUTH_EAST("south_east", Turn.SOUTH, Turn.EAST, false),
    SOUTH_WEST("south_west", Turn.SOUTH, Turn.WEST, false),
    NORTH_WEST("north_west", Turn.NORTH, Turn.WEST, false),
    NORTH_EAST("north_east", Turn.NORTH, Turn.EAST, false),
    UP_SOUTH("up_south", Turn.NORTH, Turn.SOUTH, true),
    UP_WEST("up_west", Turn.EAST, Turn.WEST, true),
    UP_NORTH("up_north", Turn.SOUTH, Turn.NORTH, true),
    UP_EAST("up_east", Turn.WEST, Turn.EAST, true);

    private final String id;
    private final int from;
    private final int to;
    private final boolean ramp;

    TrackShape(String id, int from, int to, boolean ramp) {
        this.id = id;
        this.from = from;
        this.to = to;
        this.ramp = ramp;
    }

    @Override
    public String getSerializedName() {
        return this.id;
    }

    /** One open end; the low one of a ramp. */
    public int from() {
        return this.from;
    }

    /** The other open end; the high one of a ramp. */
    public int to() {
        return this.to;
    }

    public boolean ramp() {
        return this.ramp;
    }

    /** The ramp that climbs this way. */
    public static TrackShape up(int turn) {
        return values()[UP_SOUTH.ordinal() + (turn & 3)];
    }

    /** The flat track that joins two sides of a block. */
    public static TrackShape joining(int a, int b) {
        for (TrackShape shape : values()) {
            if (!shape.ramp && (shape.from == a && shape.to == b || shape.from == b && shape.to == a)) {
                return shape;
            }
        }
        return (a & 1) == 0 ? NORTH_SOUTH : EAST_WEST;
    }

    /** The shape with this number; an unknown one reads as the first. */
    public static TrackShape byNumber(int number) {
        TrackShape[] all = values();
        return number >= 0 && number < all.length ? all[number] : NORTH_SOUTH;
    }

    /** The same track on a structure turned a quarter clockwise. */
    public TrackShape clockwise() {
        return this.ramp ? up(this.to + 1) : joining((this.from + 1) & 3, (this.to + 1) & 3);
    }
}
