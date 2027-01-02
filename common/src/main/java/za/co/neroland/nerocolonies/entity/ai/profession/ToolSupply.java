package za.co.neroland.nerocolonies.entity.ai.profession;

import java.util.Optional;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.ItemTarget;
import za.co.neroland.nerocolonies.content.ProfessionDefinition;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.ai.WorkGoal;

/**
 * The trade's tool: taken from colony storage when the Neran has none, and worn when the Neran
 * uses it. Wear lands on the stack in the carry inventory. The item in the hand is a copy for
 * show, so it is refreshed after every point of wear. A tool that breaks is replaced from storage
 * when storage has another; otherwise the Neran works on, more slowly.
 */
public final class ToolSupply {

    private ToolSupply() {
    }

    /** Whether the Neran holds the tool this trade uses, or the trade needs none. */
    public static boolean carries(ColonistEntity neran, ProfessionDefinition trade) {
        if (trade == null || trade.toolItem() == null) {
            return true;
        }
        Item tool = trade.toolItem();
        return neran.inventory().hasAnyMatching(stack -> !stack.isEmpty() && stack.is(tool));
    }

    /**
     * Moves one of the trade's tools from colony storage into the Neran's inventory.
     *
     * @return whether the Neran holds one afterwards
     */
    public static boolean withdraw(ServerLevel level, Colony colony, ColonistEntity neran, ProfessionDefinition trade) {
        if (carries(neran, trade)) {
            return true;
        }
        Item item = trade.toolItem();
        if (item == null || colony == null) {
            return false;
        }
        Identifier id = BuiltInRegistries.ITEM.getKey(item);
        // The very tool that lay there: its wear, its enchantments and a master's signature stay on it.
        ItemStack tool = ColonyStorage.take(level.getServer(), colony.colonyId(),
                new ItemTarget(Optional.of(id), Optional.empty(), 1), 1);
        if (tool.isEmpty()) {
            return false;
        }
        neran.inventory().addItem(tool);
        neran.inventory().setChanged();
        neran.updateHeldTool();
        return true;
    }

    /** One point of wear on the tool the Neran is working with. No effect when wear is switched off. */
    static void wear(ServerLevel level, Colony colony, ColonistEntity neran) {
        if (!NeroColoniesConfig.TOOL_WEAR.get()) {
            return;
        }
        ProfessionDefinition trade = neran.profession();
        if (trade == null || trade.toolItem() == null) {
            trade = WorkGoal.tradeOf(neran);
        }
        if (trade == null || trade.toolItem() == null) {
            return;
        }
        Item tool = trade.toolItem();
        for (int slot = 0; slot < neran.inventory().getContainerSize(); slot++) {
            ItemStack stack = neran.inventory().getItem(slot);
            if (stack.isEmpty() || !stack.is(tool)) {
                continue;
            }
            if (!stack.isDamageableItem() || stack.getMaxDamage() <= 0) {
                return;
            }
            int next = stack.getDamageValue() + 1;
            if (next >= stack.getMaxDamage()) {
                stack.shrink(1);
                if (stack.isEmpty()) {
                    neran.inventory().setItem(slot, ItemStack.EMPTY);
                }
                neran.inventory().setChanged();
                if (!withdraw(level, colony, neran, trade)) {
                    neran.updateHeldTool();
                    WorkLedger.note(neran, neran.workMemory().task, WorkLedger.Result.NO_TOOL, false);
                    za.co.neroland.nerocolonies.colony.WorkNotices.missingTool(level, colony);
                }
                return;
            }
            stack.setDamageValue(next);
            neran.inventory().setChanged();
            neran.updateHeldTool();
            return;
        }
    }
}
