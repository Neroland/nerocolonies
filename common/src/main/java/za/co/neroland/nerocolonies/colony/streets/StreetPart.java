package za.co.neroland.nerocolonies.colony.streets;

import java.util.Locale;

import com.mojang.serialization.Codec;

/** The kinds of block a street, a bridge or a tram line is made of. Saved by name. */
public enum StreetPart {
    /** An edging block, flush with the ground. */
    KERB,
    /** A lamp post of three blocks on a kerb. */
    LAMP,
    /** A signpost naming a building. */
    SIGN,
    /** A stair on the ground where the way goes up by one. */
    STEP,
    /** One block of a bridge: flat boards, or a stair. */
    DECK,
    /** A railing on the edge of a bridge. */
    RAIL,
    /** A bridge support standing in the water or the gap. */
    PILLAR,
    /** Stone filling under a stairway. */
    FILL,
    /** Tram track. */
    TRACK,
    /** A tram stop. */
    STOP;

    public static final Codec<StreetPart> CODEC = Codec.STRING.xmap(StreetPart::byId, StreetPart::id);

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The part with this id; an unknown one reads as a kerb, which is harmless. */
    public static StreetPart byId(String id) {
        for (StreetPart part : values()) {
            if (part.id().equals(id)) {
                return part;
            }
        }
        return KERB;
    }

    /** Whether this block stands in the way of somebody walking there. */
    public boolean blocks() {
        return this == LAMP || this == SIGN || this == RAIL || this == STOP;
    }

    /** Whether Nerans walk on this block, one above it. */
    public boolean walked() {
        return this == KERB || way();
    }

    /** Whether this block is part of the way itself, as good as a laid path. */
    public boolean way() {
        return this == STEP || this == DECK || this == TRACK;
    }
}
