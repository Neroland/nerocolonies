package za.co.neroland.nerocolonies.colony.visitors;

import java.util.List;

import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;

import za.co.neroland.nerolandcore.economy.CoreCurrencies;
import za.co.neroland.nerolandcore.economy.CurrencyApi;
import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.colony.ExportBuffer;
import za.co.neroland.nerocolonies.compat.CompatRegistry;
import za.co.neroland.nerocolonies.compat.EconomyCompat;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.ItemAmount;

/**
 * Empties the till of the Inn (since 2.0.0): coins to the colony's owner the way an export sale pays, with the same
 * budgets, or parcels of goods into colony storage when there is no money in this world. What cannot be paid now stays
 * in the till.
 */
final class VisitorTakings {

    static final Identifier PARCEL = Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "visitors/parcel");

    private VisitorTakings() {
    }

    /** Whether visitors pay in coins here: with a market and somebody to pay. */
    static boolean money(Colony colony) {
        return colony.hasOwner() && (CompatRegistry.economy().active() || CurrencyApi.hasRealProvider());
    }

    static boolean settle(ServerLevel level, Colony colony, ColonyVisitors.Account account) {
        if (account.till <= 0) {
            return false;
        }
        return money(colony) ? coins(level.getServer(), colony, account) : goods(level, colony, account);
    }

    private static boolean coins(MinecraftServer server, Colony colony, ColonyVisitors.Account account) {
        EconomyCompat economy = CompatRegistry.economy();
        int due = Math.min(account.till, Math.max(1, NeroColoniesConfig.EXPORT_PAYOUT_CHUNK.get()));
        boolean paid = economy.active()
                ? economy.pay(server, colony.ownerId(), due, EconomyCompat.REASON_VISITORS,
                        "colony/" + ExportBuffer.compactId(colony.colonyId()) + "/visit/" + account.payments).ok()
                : CurrencyApi.deposit(colony.ownerId(), CoreCurrencies.CREDITS, due);
        if (!paid) {
            return false;
        }
        account.payments++;
        account.till -= due;
        account.coins += due;
        return true;
    }

    private static boolean goods(ServerLevel level, Colony colony, ColonyVisitors.Account account) {
        boolean changed = false;
        int room = ColonyStorage.usableSlots(level, colony);
        for (int i = 0; i < 4 && account.till >= VisitorRules.PARCEL; i++) {
            List<ItemStack> parcel = parcel(level);
            if (parcel.isEmpty()) {
                return changed;
            }
            for (ItemStack stack : parcel) {
                if (!ColonyStorage.fits(level.getServer(), colony.colonyId(), new ItemAmount(
                        net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()), stack.getCount()),
                        room)) {
                    return changed;
                }
            }
            for (ItemStack stack : parcel) {
                // Two kinds may want the same free slot: the rest goes wherever there is still room.
                int left = ColonyStorage.insert(level.getServer(), colony.colonyId(), stack.copy(), room);
                if (left > 0) {
                    ColonyStorage.insertAnywhere(level.getServer(), colony.colonyId(), stack.copyWithCount(left));
                }
            }
            account.till -= VisitorRules.PARCEL;
            account.parcels++;
            changed = true;
        }
        return changed;
    }

    private static List<ItemStack> parcel(ServerLevel level) {
        //? if >=1.20.5 {
        LootTable table = level.getServer().reloadableRegistries().getLootTable(net.minecraft.resources.ResourceKey
                .create(net.minecraft.core.registries.Registries.LOOT_TABLE, PARCEL));
        //?} else {
        /*LootTable table = level.getServer().getLootData().getLootTable(PARCEL);
        *///?}
        return table.getRandomItems(new LootParams.Builder(level).create(LootContextParamSets.EMPTY)).stream()
                .filter(stack -> !stack.isEmpty()).toList();
    }
}
