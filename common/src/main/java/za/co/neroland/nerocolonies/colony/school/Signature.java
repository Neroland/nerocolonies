package za.co.neroland.nerocolonies.colony.school;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
//? if >=1.20.5 {
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.ItemLore;
//?} else {
/*import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.enchantment.Enchantments;
*///?}

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.ProfessionDefinition;
import za.co.neroland.nerocolonies.entity.ColonistEntity;

/**
 * What a master makes carries its name and lasts longer (since 2.0.0).
 *
 * <p>Only things that wear out and never stack are signed: tools, weapons, armour and the like. Planks, bread and
 * every other stack stay as they are. From 1.20.5 a signed item has more durability; older versions of Minecraft
 * have one fixed durability for each item, so it gets Unbreaking I there. The name is one of the mod's own for
 * Nerans; a Neran somebody renamed signs as a master of its trade, without a name.
 */
public final class Signature {

    private static final String MADE_BY = "item.nerocolonies.signed.by";
    private static final String MADE_BY_MASTER = "item.nerocolonies.signed.master";

    private Signature() {
    }

    /** Signs what came out of a step of work, where a master did it. */
    public static void sign(ServerLevel level, Colony colony, @Nullable ColonistEntity worker, Identifier trade,
            List<ItemStack> goods, Identifier product) {
        String name = SchoolCycle.signer(level, colony, worker, trade);
        ProfessionDefinition craft = SchoolCycle.trade(level, trade);
        if (name == null || craft == null) {
            return;
        }
        for (ItemStack stack : goods) {
            if (product.equals(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()))) {
                sign(stack, name, Component.translatable(craft.nameKey()), NeroColoniesConfig.SIGNED_BONUS.get());
            }
        }
    }

    /** Whether an item is one a master signs. */
    public static boolean signable(ItemStack stack) {
        return !stack.isEmpty() && stack.isDamageableItem() && stack.getMaxStackSize() == 1;
    }

    static void sign(ItemStack stack, String name, Component trade, int percent) {
        if (!signable(stack) || signed(stack)) {
            return;
        }
        MutableComponent line = (name.isEmpty() ? Component.translatable(MADE_BY_MASTER, trade)
                : Component.translatable(MADE_BY, Component.translatable(name), trade))
                .withStyle(style -> style.withColor(ChatFormatting.GOLD).withItalic(false));
        //? if >=1.20.5 {
        stack.set(DataComponents.LORE, stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).withLineAdded(line));
        stack.set(DataComponents.MAX_DAMAGE, SchoolRules.signedDurability(stack.getMaxDamage(), percent));
        //?} else {
        /*ListTag lore = new ListTag();
        lore.add(StringTag.valueOf(Component.Serializer.toJson(line)));
        stack.getOrCreateTagElement("display").put("Lore", lore);
        if (percent > 0) {
            stack.enchant(Enchantments.UNBREAKING, 1);
        }
        *///?}
    }

    /** Whether a master signed this. */
    public static boolean signed(ItemStack stack) {
        //? if >=1.20.5 {
        ItemLore lore = stack.get(DataComponents.LORE);
        return lore != null && lore.lines().stream().anyMatch(line -> line.getContents()
                instanceof TranslatableContents text && (MADE_BY.equals(text.getKey())
                        || MADE_BY_MASTER.equals(text.getKey())));
        //?} else {
        /*net.minecraft.nbt.CompoundTag display = stack.getTagElement("display");
        if (display == null) {
            return false;
        }
        ListTag lore = display.getList("Lore", Tag.TAG_STRING);
        for (int i = 0; i < lore.size(); i++) {
            Component line = Component.Serializer.fromJson(lore.getString(i));
            if (line != null && line.getContents() instanceof TranslatableContents text
                    && (MADE_BY.equals(text.getKey()) || MADE_BY_MASTER.equals(text.getKey()))) {
                return true;
            }
        }
        return false;
        *///?}
    }
}
