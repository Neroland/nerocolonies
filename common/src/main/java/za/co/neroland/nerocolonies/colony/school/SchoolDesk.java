package za.co.neroland.nerocolonies.colony.school;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyPermissions;
import za.co.neroland.nerocolonies.colony.Professions;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.platform.VersionCompat;

/**
 * Everything a person can decide about the School (since 2.0.0), in one place for the School Board's screen and the
 * commands. It checks the permission itself and answers with the language key of what happened. The owner and Chiefs
 * decide; who did is never kept.
 */
public final class SchoolDesk {

    private static final String KEY = "message.nerocolonies.school.";

    public static final String LEARNS = KEY + "learns";
    public static final String CLEARED = KEY + "cleared";

    public static final String NOT_ALLOWED = KEY + "not_allowed";
    public static final String OFF = KEY + "off";
    public static final String NO_SCHOOL = KEY + "no_school";
    public static final String NO_NERAN = KEY + "no_neran";
    public static final String NO_TRADE = KEY + "no_trade";
    public static final String HAS_TRADE = KEY + "has_trade";

    private SchoolDesk() {
    }

    /** Whether the answer is a success, for its colour. */
    public static boolean good(String key) {
        return List.of(LEARNS, CLEARED).contains(key);
    }

    /**
     * Sets the trade a Neran is to learn, or takes the wish back.
     *
     * @param neran the entity number of the Neran
     * @param trade a trade the colony has a workplace for, or null for none
     */
    public static String learn(ServerPlayer player, Colony colony, int neran, @Nullable Identifier trade) {
        ServerLevel level = VersionCompat.level(player).getServer().getLevel(colony.dimension());
        if (level == null || !ColonyPermissions.can(player, colony, ColonyPermissions.Action.PLAN)
                || ColonyLife.isSandbox(level.getServer(), colony.colonyId())) {
            return NOT_ALLOWED;
        }
        return learn(level, colony, neran, trade);
    }

    static String learn(ServerLevel level, Colony colony, int neran, @Nullable Identifier trade) {
        if (!NeroColoniesConfig.SCHOOL.get()) {
            return OFF;
        }
        if (!(level.getEntity(neran) instanceof ColonistEntity learner) || !learner.isAlive()
                || !colony.colonyId().equals(learner.colonyId())) {
            return NO_NERAN;
        }
        ColonySchool store = ColonySchool.get(level.getServer());
        if (trade == null) {
            Pupil row = store.peek(colony.colonyId(), learner.getUUID());
            if (row != null && row.wish != null) {
                row.wish = null;
                store.setDirty();
            }
            return CLEARED;
        }
        if (SchoolSites.level(level, colony) == 0) {
            return NO_SCHOOL;
        }
        if (Professions.places(level, colony).getOrDefault(trade, 0) <= 0) {
            return NO_TRADE;
        }
        if (trade.equals(learner.professionId())) {
            return HAS_TRADE;
        }
        Pupil row = store.account(colony.colonyId()).row(learner.getUUID(), level.getGameTime());
        row.wish = trade;
        row.name = Pupil.generated(learner.nameToKeep());
        row.child = learner.isChildNeran();
        store.setDirty();
        return LEARNS;
    }
}
