package za.co.neroland.nerocolonies.colony.orders;

import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyNeeds;
import za.co.neroland.nerocolonies.colony.ColonyRepairs;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.colony.Construction;
import za.co.neroland.nerocolonies.colony.FoodSupply;
import za.co.neroland.nerocolonies.content.ItemTarget;

/**
 * What orders may use (since 2.0.0): the colony's stock without what it needs itself. The materials of the
 * buildings under construction, the repair queue, the food of the next colony cycles and a little seed and fuel
 * for the other trades stay where they are.
 */
public final class OrderReserves {

    /** Small stocks the other trades work from; orders leave this much of each. */
    static final Map<String, Integer> FIXED = Map.of(
            "minecraft:wheat", 16, "minecraft:wheat_seeds", 16, "minecraft:carrot", 16, "minecraft:potato", 16,
            "minecraft:beetroot_seeds", 16, "minecraft:bone_meal", 4, "minecraft:sugar_cane", 8);

    /** What is there, and what orders may use of it. */
    public record Counted(Map<Identifier, Integer> owned, Map<Identifier, Integer> spare) {
    }

    private OrderReserves() {
    }

    public static Counted count(MinecraftServer server, Colony colony) {
        Map<Identifier, Integer> owned = new LinkedHashMap<>();
        Map<Identifier, ItemStack> samples = new HashMap<>();
        for (ItemStack stack : ColonyStorage.stacks(server, colony.colonyId())) {
            if (!stack.isEmpty() && RecipeBook.plain(stack)) {
                Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
                owned.merge(id, stack.getCount(), Integer::sum);
                samples.putIfAbsent(id, stack);
            }
        }
        Map<Identifier, Integer> spare = new HashMap<>(owned);
        // What a master signed counts as stock, so an order that keeps tools in stock ends; it is never a part.
        for (ItemStack stack : ColonyStorage.stacks(server, colony.colonyId())) {
            if (za.co.neroland.nerocolonies.colony.school.Signature.signed(stack) && !stack.isDamaged()) {
                owned.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()), stack.getCount(), Integer::sum);
            }
        }
        for (ItemTarget material : Construction.remainingMaterials(server, colony.colonyId())) {
            hold(spare, samples, material::matches, material.count());
        }
        for (ColonyRepairs.Shortfall repair : ColonyRepairs.shortfalls(colony.colonyId())) {
            hold(spare, samples, repair.target()::matches, repair.needed());
        }
        long food = FoodSupply.demandPerCycle(colony) * ColonyNeeds.FOOD_BUFFER_CYCLES - colony.foodStock();
        hold(spare, samples, FoodSupply::isFood, (int) Math.clamp(food, 0L, Integer.MAX_VALUE));
        FIXED.forEach((item, count) -> hold(spare, List.of(Identifier.parse(item)), count));
        return new Counted(owned, spare);
    }

    private static void hold(Map<Identifier, Integer> spare, Map<Identifier, ItemStack> samples,
            Predicate<ItemStack> test, int count) {
        if (count > 0) {
            hold(spare, samples.entrySet().stream().filter(entry -> test.test(entry.getValue()))
                    .map(Map.Entry::getKey).toList(), count);
        }
    }

    /** Takes {@code count} of any of {@code options} out of what is spare, from the largest stock first. */
    static void hold(Map<Identifier, Integer> spare, List<Identifier> options, int count) {
        int left = count;
        List<Identifier> largest = options.stream().filter(spare::containsKey)
                .sorted(Comparator.comparing((Identifier id) -> -spare.get(id)).thenComparing(Identifier::toString))
                .toList();
        for (Identifier id : largest) {
            int part = Math.min(left, spare.get(id));
            spare.put(id, spare.get(id) - part);
            left -= part;
            if (left <= 0) {
                return;
            }
        }
    }
}
