package za.co.neroland.nerocolonies.colony.duty;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.colony.trade.ColonyTrade;
import za.co.neroland.nerocolonies.colony.trade.ExpeditionKind;
import za.co.neroland.nerocolonies.colony.trade.ExpeditionRules;
import za.co.neroland.nerocolonies.colony.trade.Expeditions;
import za.co.neroland.nerocolonies.colony.trade.TradeDesk;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.ItemTarget;
import za.co.neroland.nerocolonies.entity.ColonistEntity;

/**
 * Relic trips (since 1.15.0): an ordinary expedition that leaves from a building instead of the Trade Dock and
 * brings home what that building's loot table gives. A small party sets off by itself when there is food to spare;
 * the owner and Chiefs may send a bigger one.
 */
public final class RelicDuty {

    /** What a party looks for without a table of its own. */
    private static final Identifier FALLBACK = Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID,
            "expedition/survey");

    /** The days of rest between two trips the colony sends by itself. */
    private static final long REST = 24_000L;

    /** A colony sends a party by itself only with this many times the food it needs. */
    private static final int SPARE_FOOD = 3;

    private RelicDuty() {
    }

    static Duties.Outcome run(ServerLevel level, Colony colony, Duties.Post post, @Nullable ColonistEntity neran) {
        MinecraftServer server = level.getServer();
        ColonyTrade store = ColonyTrade.get(server);
        ColonyTrade.Account trade = store.peek(colony.colonyId());
        if (trade != null && Expeditions.current(trade) != null) {
            return Duties.Outcome.done("away");
        }
        if (!NeroColoniesConfig.EXPEDITIONS.get()) {
            return Duties.Outcome.not("trips_off");
        }
        if (!NeroColoniesConfig.RELIC_AUTO_TRIPS.get()) {
            return Duties.Outcome.done("waiting");
        }
        ColonyJobs jobs = ColonyJobs.get(server);
        ColonyJobs.Account account = jobs.peek(colony.colonyId());
        long now = server.overworld().getGameTime();
        if (account != null && now < account.nextTrip) {
            return Duties.Outcome.done("resting");
        }
        int party = ExpeditionRules.MIN_PARTY;
        if (Expeditions.largestParty(level, colony, post.level()) == 0) {
            return Duties.Outcome.not("too_few");
        }
        if (za.co.neroland.nerocolonies.colony.FoodSupply.storedFood(server, colony.colonyId())
                < SPARE_FOOD * party * ExpeditionKind.RELICS.foodPerNeran()) {
            return Duties.Outcome.not("no_food");
        }
        ItemTarget lantern = Expeditions.toolTarget(ExpeditionKind.RELICS);
        if (ColonyStorage.count(server, colony.colonyId(), lantern) == 0) {
            return Duties.Outcome.lacks("no_lantern", lantern, 1, 0);
        }
        String answer = send(level, colony, post, party);
        if (!TradeDesk.SENT.equals(answer)) {
            return Duties.Outcome.not("waiting");
        }
        return Duties.Outcome.done("sent");
    }

    /** Sends a party out and keeps the day of rest after it. Returns the message key of what happened. */
    static String send(ServerLevel level, Colony colony, Duties.Post post, int party) {
        ColonyTrade store = ColonyTrade.get(level.getServer());
        String answer = Expeditions.send(level, store, store.account(colony.colonyId()), colony,
                ExpeditionKind.RELICS, party, post.level());
        if (TradeDesk.SENT.equals(answer)) {
            ColonyJobs jobs = ColonyJobs.get(level.getServer());
            jobs.account(colony.colonyId()).nextTrip = level.getServer().overworld().getGameTime() + REST
                    + ExpeditionRules.length(ExpeditionKind.RELICS, NeroColoniesConfig.EXPEDITION_LENGTH_PERCENT.get());
            jobs.setDirty();
        }
        return answer;
    }

    /** What a party brings home: the table of the colony's best hall. */
    public static Identifier table(ServerLevel level, Colony colony) {
        Duties.Post post = Duties.post(level, colony, Duty.RELICS);
        return post == null ? FALLBACK : post.duty().lootTable().orElse(FALLBACK);
    }

    /** Where the party comes home: at its hall, or where {@code other} says. */
    @Nullable
    public static BlockPos door(ServerLevel level, Colony colony, @Nullable BlockPos other) {
        Duties.Post post = Duties.post(level, colony, Duty.RELICS);
        return post == null ? other : post.placed().access() == null ? post.placed().centre()
                : post.placed().access();
    }
}
