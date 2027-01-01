package za.co.neroland.nerocolonies.colony.designs;

import java.util.Locale;

/** Why a design cannot be added (since 1.16.0), with the sentence a player reads. */
public enum DesignProblem {
    TOO_SMALL, TOO_LARGE, NO_FLOOR, NO_DOOR, NO_WAY_IN, NO_BED, BED_OUT_OF_REACH, TOO_MANY_BEDS, NO_STATION,
    STATION_OUT_OF_REACH, TOO_DARK, FALLING, FORBIDDEN_BLOCKS, MISSING_BLOCKS, LEVEL_TOO_LARGE, LEVEL_FRONT,
    LEVEL_KEEPS, LEVEL_DIFFERENT, LEVEL_SAME;

    /** The sentence's key. It takes one number. */
    public String langKey() {
        return "design.nerocolonies.problem." + name().toLowerCase(Locale.ROOT);
    }
}
