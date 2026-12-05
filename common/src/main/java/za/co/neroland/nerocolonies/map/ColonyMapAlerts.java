package za.co.neroland.nerocolonies.map;

import java.util.Set;
import java.util.UUID;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.link.ColonyLinkEvents;
import za.co.neroland.nerocolonies.link.ColonyLinkModule;
import za.co.neroland.nerolandcore.link.LinkAlert;
import za.co.neroland.nerolandcore.map.MapAlert;
import za.co.neroland.nerolandcore.map.MapAlerts;
import za.co.neroland.nerolandcore.map.MapLabel;

/**
 * Located "enemies are inside the claim" alerts for a map consumer (Core 1.27.0 {@link MapAlerts}, 1.1.0). Raised
 * by {@code ColonyDefence} on the same crossing that raises the {@code enemy} link alert, for exactly that alert's
 * recipients ({@link ColonyLinkEvents#alertRecipients}: the colony's owner and access list, nobody for the gallery's
 * sandbox colony or with the link module off), at the colony beacon, and cleared for them when the last enemy has
 * left. One alert per colony, so a later raise replaces the earlier one.
 *
 * <p>Nothing is stored or logged: Core hands the alert to its listeners and forgets it. The position is the beacon's,
 * never a player's, and the label says only that enemies are inside: never who, never how many.
 */
public final class ColonyMapAlerts {

    /** How long a consumer may show the alert, in seconds: Core's longest. */
    static final int TTL_SECONDS = MapAlert.MAX_TTL;
    static final String LABEL_KEY = "map.alert.nerocolonies.enemy";

    /** What an enemy-count change does to the members' map alert. */
    public enum Change {
        /** Enemies have just arrived: raise. */
        RAISE,
        /** The last enemy has left: clear. */
        CLEAR,
        /** Nothing to do. */
        NONE
    }

    private ColonyMapAlerts() {
    }

    /** The rule, pure: none to some raises, some to none clears; anything else does nothing. */
    public static Change change(int previous, int now) {
        boolean was = previous > 0;
        boolean is = now > 0;
        if (was == is) {
            return Change.NONE;
        }
        return is ? Change.RAISE : Change.CLEAR;
    }

    /** The alert id for a colony: its id only. */
    static String id(UUID colonyId) {
        return "enemy/" + colonyId;
    }

    /** The alert for {@code colony}, at its beacon. Pure. */
    static MapAlert alert(Colony colony) {
        return new MapAlert(id(colony.colonyId()), ColonyLinkModule.MODULE_ID, LinkAlert.Severity.CRITICAL,
                colony.dimension(), colony.beaconPos().getX(), colony.beaconPos().getY(), colony.beaconPos().getZ(),
                ColonyMapLayers.ICON_BORDER, MapLabel.translatable(LABEL_KEY), TTL_SECONDS);
    }

    /**
     * Applies the change for {@code colony}'s enemy count going from {@code previous} to {@code now}. Never throws:
     * a map consumer is a nice-to-have, colony defence is not.
     */
    public static void enemies(Colony colony, int previous, int now) {
        Change change = change(previous, now);
        if (change == Change.NONE || colony == null) {
            return;
        }
        try {
            Set<UUID> recipients = ColonyLinkEvents.alertRecipients(colony);
            for (UUID recipient : recipients) {
                if (change == Change.RAISE) {
                    MapAlerts.raise(recipient, alert(colony));
                } else {
                    MapAlerts.clear(recipient, ColonyLinkModule.MODULE_ID, id(colony.colonyId()));
                }
            }
        } catch (RuntimeException | LinkageError e) {
            NeroColoniesCommon.LOGGER.debug("[NeroColonies] Map alert skipped ({}).", e.getClass().getSimpleName());
        }
    }
}
