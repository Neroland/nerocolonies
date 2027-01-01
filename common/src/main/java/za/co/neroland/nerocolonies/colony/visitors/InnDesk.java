package za.co.neroland.nerocolonies.colony.visitors;

import java.util.List;
import java.util.function.BiFunction;

import org.jetbrains.annotations.Nullable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyPermissions;
import za.co.neroland.nerocolonies.colony.trade.ColonyTrade;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.platform.VersionCompat;

/**
 * Everything a player may change about the Inn (since 2.0.0), for the desk's screen and the commands alike: who may
 * move in. Answers are language keys. Only the Owner and the Chiefs may.
 */
public final class InnDesk {

    private static final String KEY = "message.nerocolonies.inn.";

    public static final String POLICY = KEY + "policy";
    public static final String WELCOME = KEY + "welcome";
    public static final String DECLINED = KEY + "declined";

    public static final String NOT_ALLOWED = KEY + "not_allowed";
    public static final String OFF = KEY + "off";
    public static final String NO_INN = KEY + "no_inn";
    public static final String NO_GUEST = KEY + "no_guest";
    public static final String NO_BED = KEY + "no_bed";

    private InnDesk() {
    }

    /** Whether the answer is a success, for its colour. */
    public static boolean good(String key) {
        return List.of(POLICY, WELCOME, DECLINED).contains(key);
    }

    /** Sets who decides about visitors who ask to move in. */
    public static String policy(ServerPlayer player, Colony colony, InnPolicy policy) {
        return change(player, colony, (level, account) -> {
            account.policy = policy;
            return POLICY;
        });
    }

    public static String nextPolicy(ServerPlayer player, Colony colony) {
        return change(player, colony, (level, account) -> {
            account.policy = account.policy.next();
            return POLICY;
        });
    }

    /** Lets a visitor who asked move in. */
    public static String welcome(ServerPlayer player, Colony colony, int guest) {
        return change(player, colony, (level, account) -> {
            Guest one = find(account, guest);
            return one == null ? NO_GUEST : VisitorCycle.moveIn(level, colony, account, one, Inn.level(level, colony),
                    ColonyTrade.now(level.getServer())) ? WELCOME : NO_BED;
        });
    }

    /** Says no to a visitor who asked. It goes home. */
    public static String decline(ServerPlayer player, Colony colony, int guest) {
        return change(player, colony, (level, account) -> {
            Guest one = find(account, guest);
            if (one == null) {
                return NO_GUEST;
            }
            VisitorCycle.turnAway(level, colony, account, one, Inn.level(level, colony),
                    ColonyTrade.now(level.getServer()));
            return DECLINED;
        });
    }

    @Nullable
    private static Guest find(ColonyVisitors.Account account, int number) {
        for (Guest guest : account.guests) {
            if (guest.number() == number && guest.asks != null) {
                return guest;
            }
        }
        return null;
    }

    private static String change(ServerPlayer player, Colony colony,
            BiFunction<ServerLevel, ColonyVisitors.Account, String> what) {
        ServerLevel level = VersionCompat.level(player).getServer().getLevel(colony.dimension());
        if (level == null || !ColonyPermissions.can(player, colony, ColonyPermissions.Action.PLAN)
                || ColonyLife.isSandbox(level.getServer(), colony.colonyId())) {
            return NOT_ALLOWED;
        }
        if (!NeroColoniesConfig.VISITORS.get()) {
            return OFF;
        }
        if (Inn.level(level, colony) == 0) {
            return NO_INN;
        }
        ColonyVisitors store = ColonyVisitors.get(level.getServer());
        String answer = what.apply(level, store.account(colony.colonyId()));
        store.setDirty();
        return answer;
    }
}
