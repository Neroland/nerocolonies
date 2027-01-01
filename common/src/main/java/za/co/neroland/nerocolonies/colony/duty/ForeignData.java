package za.co.neroland.nerocolonies.colony.duty;

import java.util.Optional;

import com.mojang.serialization.Dynamic;

//? if >=1.20.5 {
import net.minecraft.core.component.DataComponentType;
//?}
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

/**
 * Reads and writes one named piece of data on another mod's item by its id (since 1.15.0), so no class of that mod
 * is ever needed. Whoever reads it must trust nothing in it.
 */
final class ForeignData {

    private ForeignData() {
    }

    static boolean is(ItemStack stack, Identifier item) {
        return !stack.isEmpty() && BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(item);
    }

    static Optional<Dynamic<Tag>> read(ItemStack stack, String key) {
        Tag tag;
        //? if >=1.20.5 {
        DataComponentType<?> type = BuiltInRegistries.DATA_COMPONENT_TYPE.getOptional(Identifier.parse(key))
                .orElse(null);
        tag = type == null ? null : encode(stack, type);
        //?} else {
        /*CompoundTag all = stack.getTag();
        tag = all == null ? null : all.get(key);
        *///?}
        return tag == null ? Optional.empty() : Optional.of(new Dynamic<>(NbtOps.INSTANCE, tag));
    }

    //? if >=1.20.5 {
    private static <T> Tag encode(ItemStack stack, DataComponentType<T> type) {
        T value = stack.get(type);
        return value == null || type.codec() == null ? null
                : type.codec().encodeStart(NbtOps.INSTANCE, value).result().orElse(null);
    }
    //?}

    /** One item with one piece of data, or nothing when this game does not know the item or refuses the data. */
    static Optional<ItemStack> create(ServerLevel level, Identifier item, String key, CompoundTag data) {
        if (!BuiltInRegistries.ITEM.containsKey(item)) {
            return Optional.empty();
        }
        //? if >=1.20.5 {
        CompoundTag components = new CompoundTag();
        components.put(key, data);
        CompoundTag stack = new CompoundTag();
        stack.putString("id", item.toString());
        stack.putInt("count", 1);
        stack.put("components", components);
        return ItemStack.CODEC.parse(level.registryAccess().createSerializationContext(NbtOps.INSTANCE), stack)
                .result().filter(made -> !made.isEmpty());
        //?} else {
        /*ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(item));
        stack.getOrCreateTag().put(key, data);
        return Optional.of(stack);
        *///?}
    }
}
