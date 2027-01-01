package za.co.neroland.nerocolonies.platform;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
//? if >=1.20.5 {

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.TypedDataComponent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.ItemContainerContents;
//?}

/** Tells a block item that carries something with it from an empty one (since 1.16.0). */
public final class StackContents {

    private StackContents() {
    }

    /**
     * Whether a block item has contents or other data of its own that laying the block or using it up would lose:
     * a filled shulker box, a bee nest with bees, another mod's tank. A name, a colour or a repair cost is none.
     */
    public static boolean holdsSomething(ItemStack stack) {
        if (!(stack.getItem() instanceof BlockItem)) {
            return false;
        }
        //? if >=1.20.5 {
        if (stack.getComponentsPatch().isEmpty()) {
            return false;
        }
        for (TypedDataComponent<?> component : stack.getComponentsPatch().split().added()) {
            DataComponentType<?> type = component.type();
            if (type == DataComponents.CONTAINER) {
                if (!ItemContainerContents.EMPTY.equals(component.value())) {
                    return true;
                }
            } else if (type == DataComponents.BLOCK_ENTITY_DATA || type == DataComponents.BUNDLE_CONTENTS
                    || type == DataComponents.BEES || type == DataComponents.POT_DECORATIONS) {
                return true;
            } else {
                Identifier id = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type);
                if (id != null && !"minecraft".equals(id.getNamespace())) {
                    return true;
                }
            }
        }
        return false;
        //?} else {
        /*net.minecraft.nbt.CompoundTag tag = stack.getTag();
        if (tag == null) {
            return false;
        }
        for (String key : tag.getAllKeys()) {
            if (!"display".equals(key) && !"RepairCost".equals(key) && !"BlockStateTag".equals(key)) {
                return true;
            }
        }
        return false;
        *///?}
    }
}
