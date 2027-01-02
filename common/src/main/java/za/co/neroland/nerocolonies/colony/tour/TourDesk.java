package za.co.neroland.nerocolonies.colony.tour;

import java.util.List;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyPermissions;
import za.co.neroland.nerocolonies.colony.walls.Alarm;
import za.co.neroland.nerocolonies.platform.VersionCompat;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;

/**
 * Everything a player can ask of the colony tour (since 2.0.0), in one place for the tour screen, the panel's keys, the
 * guide and the commands. It checks the permission itself and answers with the language key of what happened.
 */
public final class TourDesk {

    private static final String KEY = "message.nerocolonies.tour.";

    public static final String STARTED = KEY + "started";
    public static final String WENT_ON = "";
    public static final String NOT_ALLOWED = KEY + "not_allowed";
    public static final String OFF = KEY + "off";
    public static final String NOTHING = KEY + "nothing";
    public static final String ALARM = KEY + "alarm";
    public static final String TOO_FAR = KEY + "too_far";
    public static final String NO_TOUR = KEY + "no_tour";

    /** What a tour can be about: trade ids with their names, and mod ids. */
    public record Choices(List<Trade> trades, List<String> mods, int places) {
    }

    public record Trade(String id, String nameKey) {
    }

    private TourDesk() {
    }

    /** Whether this player may be shown around this colony. */
    public static boolean may(ServerPlayer player, Colony colony) {
        return NeroColoniesConfig.TOUR.get() && ColonyPermissions.can(player, colony, ColonyPermissions.Action.TOUR)
                && (NeroColoniesConfig.TOUR_VISITORS.get()
                        || ColonyLife.isSandbox(VersionCompat.level(player).getServer(), colony.colonyId())
                        || ColonyPermissions.effectiveRole(player, colony).member());
    }

    public static Choices choices(ServerPlayer player, Colony colony) {
        ServerLevel level = VersionCompat.level(player);
        if (!may(player, colony) || !level.dimension().equals(colony.dimension())) {
            return new Choices(List.of(), List.of(), 0);
        }
        List<TourRules.Site> sites = TourPlaces.all(level, colony, false).stream().map(TourPlaces.Place::site).toList();
        List<Trade> trades = TourRules.trades(sites).stream().map(id -> new Trade(id,
                ColonyDefinitions.profession(net.minecraft.resources.Identifier.parse(id))
                        .map(trade -> trade.nameKey()).orElse(id))).toList();
        int stops = TourRules.stops(sites, TourRules.Choice.FULL, 0, 0, TourRules.MAX_STOPS - 1).size();
        return new Choices(trades, TourRules.mods(sites), stops == 0 ? 0 : stops + 1);
    }

    public static String start(ServerPlayer player, Colony colony, TourRules.Choice choice) {
        if (!NeroColoniesConfig.TOUR.get()) {
            return OFF;
        }
        if (!may(player, colony)) {
            return NOT_ALLOWED;
        }
        ServerLevel level = VersionCompat.level(player);
        if (!level.dimension().equals(colony.dimension()) || !colony.contains(player.blockPosition())
                && !colony.beaconPos().closerThan(player.blockPosition(), TourRules.LOST_AT)) {
            return TOO_FAR;
        }
        if (Alarm.ringing(colony.colonyId())) {
            return ALARM;
        }
        return Tours.start(player, level, colony, choice) == 0 ? NOTHING : STARTED;
    }

    public static String next(ServerPlayer player) {
        return Tours.next(player) ? WENT_ON : NO_TOUR;
    }

    public static String stop(ServerPlayer player) {
        return Tours.stop(player, Tours.End.STOPPED) ? WENT_ON : NO_TOUR;
    }
}
