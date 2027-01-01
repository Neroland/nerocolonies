package za.co.neroland.nerocolonies.colony.duty;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyPermissions;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.colony.orders.OrderDesk;
import za.co.neroland.nerocolonies.colony.orders.RecipeBook;
import za.co.neroland.nerocolonies.colony.trade.TradeDesk;
import za.co.neroland.nerocolonies.content.DutyDefinition;
import za.co.neroland.nerocolonies.content.ItemAmount;
import za.co.neroland.nerocolonies.content.ItemTarget;
import za.co.neroland.nerocolonies.platform.VersionCompat;

/**
 * Everything a player may change about a colony's jobs (since 1.15.0), and the one place that checks it. Every
 * method answers with the language key of what happened.
 */
public final class JobDesk {

    private static final String KEY = "message.nerocolonies.jobs.";

    public static final String DONE = KEY + "done";
    public static final String HANDED_IN = KEY + "handed_in";
    public static final String NOT_ALLOWED = KEY + "not_allowed";
    public static final String OWNER_ONLY = KEY + "owner_only";
    public static final String NO_BUILDING = KEY + "no_building";
    public static final String NO_FACTION = KEY + "no_faction";
    public static final String NO_NOTICE = KEY + "no_notice";
    public static final String DONE_TODAY = KEY + "done_today";
    public static final String BRING_MORE = KEY + "bring_more";
    public static final String NO_ROOM = KEY + "no_room";

    private static final Set<String> GOOD = Set.of(DONE, HANDED_IN, TradeDesk.SENT);

    private JobDesk() {
    }

    public static boolean good(String key) {
        return GOOD.contains(key);
    }

    private static MinecraftServer server(ServerPlayer player) {
        return VersionCompat.level(player).getServer();
    }

    @Nullable
    private static ServerLevel home(ServerPlayer player, Colony colony) {
        ServerLevel level = OrderDesk.home(server(player), colony);
        return level != null && level.isLoaded(colony.beaconPos()) ? level : null;
    }

    private static boolean plans(ServerPlayer player, Colony colony) {
        return !ColonyLife.isSandbox(server(player), colony.colonyId())
                && ColonyPermissions.can(player, colony, ColonyPermissions.Action.PLAN);
    }

    /** Switches one job on or off for this colony: the owner and Chiefs. */
    public static String turn(ServerPlayer player, Colony colony, Duty duty, boolean on) {
        if (!plans(player, colony)) {
            return NOT_ALLOWED;
        }
        ColonyJobs store = ColonyJobs.get(server(player));
        List<String> off = store.account(colony.colonyId()).off;
        off.remove(duty.id());
        if (!on) {
            off.add(duty.id());
        }
        store.setDirty();
        return DONE;
    }

    /** Sends a relic party: the owner and Chiefs. */
    public static String relics(ServerPlayer player, Colony colony, int party) {
        if (!plans(player, colony)) {
            return NOT_ALLOWED;
        }
        ServerLevel level = home(player, colony);
        Duties.Post post = level == null ? null : Duties.active(level, colony, Duty.RELICS);
        return post == null ? NO_BUILDING : RelicDuty.send(level, colony, post, party);
    }

    /**
     * Chooses the faction the colony delivers to, or none: the owner alone, because the standing is the owner's.
     * An operator may not, either.
     */
    public static String faction(ServerPlayer player, Colony colony, @Nullable Identifier faction) {
        if (!colony.isOwner(player.getUUID()) || ColonyLife.isSandbox(server(player), colony.colonyId())) {
            return OWNER_ONLY;
        }
        ServerLevel level = home(player, colony);
        Duties.Post post = level == null ? null : Duties.post(level, colony, Duty.DELIVERIES);
        if (faction != null && post == null) {
            return NO_BUILDING;
        }
        if (faction != null && !DeliveryDuty.factions(post).contains(faction)) {
            return NO_FACTION;
        }
        ColonyJobs store = ColonyJobs.get(server(player));
        store.account(colony.colonyId()).faction = faction;
        store.setDirty();
        return DONE;
    }

    /** Hands in the goods of one of today's notices, {@code number} from 1. Any member. */
    public static String handIn(ServerPlayer player, Colony colony, int number) {
        MinecraftServer server = server(player);
        if (ColonyLife.isSandbox(server, colony.colonyId())
                || !ColonyPermissions.can(player, colony, ColonyPermissions.Action.CONTRIBUTE)) {
            return NOT_ALLOWED;
        }
        ServerLevel level = home(player, colony);
        List<NoticeDuty.Notice> notices = level == null ? List.of() : NoticeDuty.notices(level, colony);
        if (number < 1 || number > notices.size()) {
            return notices.isEmpty() ? NO_BUILDING : NO_NOTICE;
        }
        NoticeDuty.Notice notice = notices.get(number - 1);
        if (notice.done()) {
            return DONE_TODAY;
        }
        DutyDefinition.Job job = notice.job();
        Inventory bag = player.getInventory();
        if (carried(bag, job.goods()) < job.goods().count()) {
            return BRING_MORE;
        }
        List<ItemStack> goods = new ArrayList<>();
        int left = job.goods().count();
        for (int slot = 0; slot < bag.getContainerSize() && left > 0; slot++) {
            ItemStack stack = bag.getItem(slot);
            if (fits(stack, job.goods())) {
                int part = Math.min(left, stack.getCount());
                goods.add(stack.copyWithCount(part));
                left -= part;
            }
        }
        int slots = ColonyStorage.usableSlots(level, colony);
        for (ItemStack stack : goods) {
            if (!ColonyStorage.fits(server, colony.colonyId(),
                    new ItemAmount(BuiltInRegistries.ITEM.getKey(stack.getItem()), stack.getCount()), slots)) {
                return NO_ROOM;
            }
        }
        // Done first, then the goods, then the reward: nothing can be handed in twice.
        ColonyJobs store = ColonyJobs.get(server);
        store.today(server, colony.colonyId()).done.add(notice.line());
        store.setDirty();
        for (ItemStack stack : goods) {
            int want = stack.getCount();
            for (int slot = 0; slot < bag.getContainerSize() && want > 0; slot++) {
                ItemStack there = bag.getItem(slot);
                if (there.is(stack.getItem()) && fits(there, job.goods())) {
                    int part = Math.min(want, there.getCount());
                    there.shrink(part);
                    want -= part;
                }
            }
            ColonyStorage.insertAnywhere(server, colony.colonyId(), stack);
        }
        bag.setChanged();
        for (ItemAmount reward : job.reward()) {
            int amount = reward.count();
            while (amount > 0) {
                ItemStack stack = new ItemAmount(reward.item(), 1).toStack();
                stack.setCount(Math.min(amount, stack.getMaxStackSize()));
                amount -= stack.getCount();
                if (!bag.add(stack) || !stack.isEmpty()) {
                    //? if >=26.3 {
                    player.drop(stack, false, net.minecraft.util.Prediction.SERVER_ONLY);
                    //?} else {
                    /*player.drop(stack, false);
                    *///?}
                }
            }
        }
        return HANDED_IN;
    }

    /** How many plain items of this kind are carried. Renamed, enchanted or filled ones are never taken. */
    static int carried(Inventory bag, ItemTarget goods) {
        int out = 0;
        for (int slot = 0; slot < bag.getContainerSize(); slot++) {
            ItemStack stack = bag.getItem(slot);
            if (fits(stack, goods)) {
                out += stack.getCount();
            }
        }
        return out;
    }

    private static boolean fits(ItemStack stack, ItemTarget goods) {
        return goods.matches(stack) && RecipeBook.plain(stack);
    }
}
