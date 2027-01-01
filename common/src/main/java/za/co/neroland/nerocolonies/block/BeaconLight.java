package za.co.neroland.nerocolonies.block;

import java.util.Locale;

import net.minecraft.util.StringRepresentable;

/** What the Colony Beacon's light says about its colony, so a player sees it from across the town. Since 2.0.0. */
public enum BeaconLight implements StringRepresentable {

    /** Cyan: all is well. */
    CALM,
    /** Amber: the colony needs its player, because the air is short, the food is gone or nobody works. */
    HELP,
    /** Red: the alarm is ringing. */
    ALARM;

    /** The light for a colony in this state; the alarm comes before everything else. */
    public static BeaconLight of(boolean alarm, boolean airFine, boolean workStopped, int food, int population) {
        if (alarm) {
            return ALARM;
        }
        return !airFine || workStopped || population > 0 && food <= 0 ? HELP : CALM;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
