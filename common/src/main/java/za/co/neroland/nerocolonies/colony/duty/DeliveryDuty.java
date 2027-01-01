package za.co.neroland.nerocolonies.colony.duty;

import java.util.List;
import java.util.UUID;

import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.content.DutyDefinition;
import za.co.neroland.nerocolonies.content.ItemTarget;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerolandcore.reputation.ReputationApi;

/**
 * Deliveries to a faction (since 1.15.0): goods from colony storage, never below each line's reserve, for standing
 * that goes to the colony's owner through Neroland Core. Nothing is delivered until the owner has chosen a faction.
 * The owner's standing is changed at that moment and never read, kept or shown.
 */
public final class DeliveryDuty {

    private DeliveryDuty() {
    }

    static Duties.Outcome run(ServerLevel level, Colony colony, Duties.Post post, @Nullable ColonistEntity neran) {
        MinecraftServer server = level.getServer();
        if (!ReputationApi.hasRealProvider()) {
            return Duties.Outcome.not("no_factions_mod");
        }
        if (!colony.hasOwner()) {
            return Duties.Outcome.not("no_owner");
        }
        ColonyJobs store = ColonyJobs.get(server);
        ColonyJobs.Account account = store.today(server, colony.colonyId());
        Identifier faction = account.faction();
        if (faction == null) {
            return Duties.Outcome.not("no_faction");
        }
        if (account.delivered >= JobRules.deliveries(post.level())) {
            return Duties.Outcome.done("enough_today");
        }
        List<DutyDefinition.Delivery> lines = post.duty().deliveries().stream()
                .filter(line -> line.faction().equals(faction) && line.goods().present()).toList();
        if (lines.isEmpty()) {
            return Duties.Outcome.not("takes_nothing");
        }
        // A different line first each time, so one plentiful thing is not all that ever goes.
        int first = (int) Math.floorMod(account.day + account.delivered, (long) lines.size());
        DutyDefinition.Delivery wanted = lines.get(first);
        for (int i = 0; i < lines.size(); i++) {
            DutyDefinition.Delivery line = lines.get((first + i) % lines.size());
            if (ColonyStorage.count(server, colony.colonyId(), line.goods()) - line.keep() >= line.goods().count()) {
                return deliver(level, colony, store, account, line) ? Duties.Outcome.done("delivered")
                        : Duties.Outcome.not("failed");
            }
        }
        ItemTarget goods = wanted.goods();
        return Duties.Outcome.lacks("nothing_to_deliver", goods, goods.count() + wanted.keep(),
                ColonyStorage.count(server, colony.colonyId(), goods));
    }

    private static boolean deliver(ServerLevel level, Colony colony, ColonyJobs store, ColonyJobs.Account account,
            DutyDefinition.Delivery line) {
        MinecraftServer server = level.getServer();
        UUID id = colony.colonyId();
        List<ItemStack> sent = new java.util.ArrayList<>();
        int left = line.goods().count();
        while (left > 0) {
            ItemStack got = ColonyStorage.take(server, id, line.goods(), left);
            if (got.isEmpty()) {
                break;
            }
            left -= got.getCount();
            sent.add(got);
        }
        boolean done = false;
        try {
            if (left == 0) {
                ReputationApi.adjust(colony.ownerId(), line.faction(), line.reputation());
                done = true;
            }
        } finally {
            if (!done) {
                sent.forEach(stack -> ColonyStorage.insertAnywhere(server, id, stack)); // nobody took it
            }
        }
        if (done) {
            account.delivered++;
            store.setDirty();
        }
        return done;
    }

    /** The factions this embassy can deliver to, in the order of its file. */
    public static List<Identifier> factions(@Nullable Duties.Post post) {
        return post == null ? List.of()
                : post.duty().deliveries().stream().map(DutyDefinition.Delivery::faction).distinct().toList();
    }
}
