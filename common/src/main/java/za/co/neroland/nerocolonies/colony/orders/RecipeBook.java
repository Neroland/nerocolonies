package za.co.neroland.nerocolonies.colony.orders;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
//? if >=26.1 {
import net.minecraft.world.item.ItemStackTemplate;
//?}
//? if >=1.21.2 {
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
//?}
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
//? if >=1.20.2 {
import net.minecraft.world.item.crafting.RecipeHolder;
//?}
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
//? if >=1.21.2 {
import net.minecraft.world.item.crafting.SingleRecipeInput;
//?}
import net.minecraft.world.item.crafting.SmeltingRecipe;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.content.ItemTarget;
import za.co.neroland.nerocolonies.content.MakingDefinition;

/**
 * Every recipe the making files name, by what it makes (since 2.0.0). Costs come from the server's own crafting
 * and smelting recipes, so they are always what a player would pay. Built once for a content load and thrown away
 * with it; session memory.
 */
public final class RecipeBook {

    private static final Identifier COALS = Identifier.withDefaultNamespace("coals");

    private static Map<Identifier, List<MakingRecipe>> recipes = Map.of();
    private static int generation = -1;
    private static Object source;
    private static Map<Item, List<Raw>> crafting = Map.of();
    private static Map<Set<Identifier>, Identifier> named = Map.of();

    private RecipeBook() {
    }

    /** All recipes by result, in the order of the files. */
    public static Map<Identifier, List<MakingRecipe>> all(ServerLevel level) {
        Object manager = manager(level);
        if (generation != ColonyDefinitions.generation() || source != manager) {
            recipes = build(level);
            generation = ColonyDefinitions.generation();
            source = manager;
        }
        return recipes;
    }

    public static void clearCaches() {
        recipes = Map.of();
        generation = -1;
        source = null;
        crafting = Map.of();
        named = Map.of();
    }

    /**
     * The crafting recipes for {@code outputs}, as work for one trade in one set of buildings (since 2.0.0): what
     * Pattern Cards teach. Costs come from the server's recipes, never from a card.
     */
    public static Map<Identifier, List<MakingRecipe>> crafts(ServerLevel level, Collection<Item> outputs,
            Identifier trade, Set<Identifier> buildings) {
        all(level);
        Map<Identifier, List<MakingRecipe>> out = new LinkedHashMap<>();
        for (Item item : outputs) {
            for (Raw raw : crafting.getOrDefault(item, List.of())) {
                List<MakingRecipe.Ingredient> inputs = inputs(raw, named);
                if (!inputs.isEmpty()) {
                    put(out, new MakingRecipe(MakingRecipe.Kind.CRAFT, trade, buildings, inputs, Optional.empty(),
                            BuiltInRegistries.ITEM.getKey(item), raw.count(), 0L));
                }
            }
        }
        return out;
    }

    private static Object manager(ServerLevel level) {
        //? if >=1.21.2 {
        return level.recipeAccess();
        //?} else {
        /*return level.getRecipeManager();
        *///?}
    }

    // --- reading ----------------------------------------------------------------------------------

    private record Raw(boolean smelt, List<Ingredient> parts, Item result, int count) {
    }

    private static Map<Identifier, List<MakingRecipe>> build(ServerLevel level) {
        Map<Identifier, List<MakingRecipe>> out = new LinkedHashMap<>();
        Collection<MakingDefinition> files = ColonyDefinitions.making().values();
        crafting = Map.of();
        named = Map.of();
        if (files.isEmpty() && ColonyDefinitions.duties().isEmpty()) {
            return out;
        }
        Map<Item, List<Raw>> crafts = new LinkedHashMap<>();
        Map<Item, List<Raw>> smelts = new LinkedHashMap<>();
        for (Raw raw : read(level)) {
            (raw.smelt() ? smelts : crafts).computeIfAbsent(raw.result(), key -> new ArrayList<>()).add(raw);
        }
        Map<Set<Identifier>, Identifier> tags = tagNames();
        crafting = crafts;
        named = tags;
        for (MakingDefinition file : files) {
            Set<Identifier> buildings = new LinkedHashSet<>(file.buildings());
            add(file, buildings, file.crafts(), crafts, tags, out);
            add(file, buildings, file.smelts(), smelts, tags, out);
            for (MakingDefinition.Make make : file.makes()) {
                List<MakingRecipe.Ingredient> inputs = new ArrayList<>();
                for (ItemTarget input : make.inputs()) {
                    List<Identifier> options = items(input).stream().map(BuiltInRegistries.ITEM::getKey).toList();
                    if (!options.isEmpty()) {
                        inputs.add(new MakingRecipe.Ingredient(options, input.count(),
                                options.size() > 1 ? input.tag() : Optional.empty()));
                    }
                }
                if (make.output().present() && inputs.size() == make.inputs().size()) {
                    put(out, new MakingRecipe(MakingRecipe.Kind.MAKE, file.trade(), buildings, inputs,
                            Optional.empty(), make.output().item(), make.output().count(), make.energy()));
                }
            }
        }
        out.values().removeIf(List::isEmpty);
        return out;
    }

    private static void add(MakingDefinition file, Set<Identifier> buildings, List<ItemTarget> names,
            Map<Item, List<Raw>> raws, Map<Set<Identifier>, Identifier> tags,
            Map<Identifier, List<MakingRecipe>> out) {
        Set<Item> done = new HashSet<>();
        for (ItemTarget name : names) {
            for (Item item : items(name)) {
                if (!done.add(item)) {
                    continue;
                }
                for (Raw raw : raws.getOrDefault(item, List.of())) {
                    List<MakingRecipe.Ingredient> inputs = inputs(raw, tags);
                    if (inputs.isEmpty()) {
                        continue;
                    }
                    put(out, new MakingRecipe(raw.smelt() ? MakingRecipe.Kind.SMELT : MakingRecipe.Kind.CRAFT,
                            file.trade(), buildings, inputs, raw.smelt() ? fuel() : Optional.empty(),
                            BuiltInRegistries.ITEM.getKey(item), raw.count(), 0L));
                }
            }
        }
    }

    private static void put(Map<Identifier, List<MakingRecipe>> out, MakingRecipe recipe) {
        List<MakingRecipe> same = out.computeIfAbsent(recipe.output(), key -> new ArrayList<>());
        if (!same.contains(recipe)) {
            same.add(recipe);
        }
    }

    private static Optional<MakingRecipe.Ingredient> fuel() {
        List<Identifier> coals = items(new ItemTarget(Optional.empty(), Optional.of(COALS), 1)).stream()
                .map(BuiltInRegistries.ITEM::getKey).toList();
        return coals.isEmpty() ? Optional.empty()
                : Optional.of(new MakingRecipe.Ingredient(coals, 1, Optional.of(COALS)));
    }

    /** The items a name stands for; none when the game does not have it. */
    private static List<Item> items(ItemTarget target) {
        if (!target.present()) {
            return List.of();
        }
        if (target.item().isPresent()) {
            return List.of(BuiltInRegistries.ITEM.getValue(target.item().get()));
        }
        List<Item> out = new ArrayList<>();
        BuiltInRegistries.ITEM.getTagOrEmpty(target.tagKey()).forEach(holder -> out.add(holder.value()));
        return out;
    }

    /** The parts of a recipe, with equal ones put together; none when one of them cannot be had as a plain item. */
    private static List<MakingRecipe.Ingredient> inputs(Raw raw, Map<Set<Identifier>, Identifier> tags) {
        Map<List<Identifier>, Integer> counts = new LinkedHashMap<>();
        for (Ingredient part : raw.parts()) {
            List<Identifier> options = options(part);
            if (options.isEmpty()) {
                return List.of();
            }
            counts.merge(options, 1, Integer::sum);
        }
        List<MakingRecipe.Ingredient> out = new ArrayList<>();
        counts.forEach((options, count) -> out.add(new MakingRecipe.Ingredient(options, count,
                options.size() < 2 ? Optional.empty() : Optional.ofNullable(tags.get(Set.copyOf(options))))));
        // The part with the fewest choices first, so a wide tag does not take the one thing another part needs.
        out.sort(Comparator.comparingInt(part -> part.options().size()));
        return out;
    }

    private static List<Identifier> options(Ingredient part) {
        List<Identifier> out = new ArrayList<>();
        //? if >=1.21.2 {
        part.items().forEach(holder -> {
            ItemStack stack = new ItemStack(holder.value());
        //?} else {
        /*java.util.Arrays.asList(part.getItems()).forEach(shown -> {
            ItemStack stack = new ItemStack(shown.getItem());
        *///?}
            Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
            if (!stack.isEmpty() && part.test(stack) && !out.contains(id)) {
                out.add(id);
            }
        });
        return out;
    }

    /** Plain shaped, shapeless and furnace recipes. One that throws belongs to another mod and is left out. */
    private static List<Raw> read(ServerLevel level) {
        List<Raw> out = new ArrayList<>();
        //? if >=1.21.2 {
        Collection<RecipeHolder<?>> all = level.recipeAccess().getRecipes();
        //?} else if >=1.20.2 {
        /*Collection<RecipeHolder<?>> all = level.getRecipeManager().getRecipes();
        *///?} else {
        /*Collection<Recipe<?>> all = level.getRecipeManager().getRecipes();
        *///?}
        //? if >=1.20.2 {
        List<RecipeHolder<?>> sorted = new ArrayList<>(all);
        sorted.sort(Comparator.comparing(holder -> holder.id().toString()));
        //?} else {
        /*List<Recipe<?>> sorted = new ArrayList<>(all);
        sorted.sort(Comparator.comparing(recipe -> recipe.getId().toString()));
        *///?}
        int broken = 0;
        for (var entry : sorted) {
            //? if >=1.20.2 {
            Recipe<?> recipe = entry.value();
            //?} else {
            /*Recipe<?> recipe = entry;
            *///?}
            try {
                Raw raw = raw(level, recipe);
                if (raw != null) {
                    out.add(raw);
                }
            } catch (RuntimeException e) {
                broken++;
            }
        }
        if (broken > 0) {
            NeroColoniesCommon.LOGGER.debug("[NeroColonies] {} recipes could not be read for colony orders.", broken);
        }
        return out;
    }

    private static Raw raw(ServerLevel level, Recipe<?> recipe) {
        boolean smelt = recipe.getClass() == SmeltingRecipe.class;
        if (!smelt && recipe.getClass() != ShapedRecipe.class && recipe.getClass() != ShapelessRecipe.class) {
            return null;
        }
        List<Ingredient> parts = new ArrayList<>();
        ItemStack result;
        //? if >=1.21.2 {
        parts.addAll(recipe.placementInfo().ingredients());
        //?} else {
        /*recipe.getIngredients().stream().filter(part -> !part.isEmpty()).forEach(parts::add);
        *///?}
        //? if >=26.1 {
        result = smelt ? ((SmeltingRecipe) recipe).assemble(new SingleRecipeInput(ItemStack.EMPTY))
                : ((CraftingRecipe) recipe).assemble(CraftingInput.EMPTY);
        //?} else if >=1.21.2 {
        /*result = smelt ? ((SmeltingRecipe) recipe).assemble(new SingleRecipeInput(ItemStack.EMPTY),
                level.registryAccess()) : ((CraftingRecipe) recipe).assemble(CraftingInput.EMPTY, level.registryAccess());
        *///?} else {
        /*result = recipe.getResultItem(level.registryAccess());
        *///?}
        return parts.isEmpty() || result.isEmpty() || !plain(result) ? null
                : new Raw(smelt, parts, result.getItem(), result.getCount());
    }

    /** The name of each item tag, by the items in it, so a list can say "any planks". */
    private static Map<Set<Identifier>, Identifier> tagNames() {
        Map<Set<Identifier>, Identifier> out = new HashMap<>();
        //? if >=1.21.2 {
        List<TagKey<Item>> keys = new ArrayList<>(BuiltInRegistries.ITEM.getTags().map(set -> set.key()).toList());
        //?} else {
        /*List<TagKey<Item>> keys = new ArrayList<>(BuiltInRegistries.ITEM.getTagNames().toList());
        *///?}
        // Minecraft's own names first: those are the ones with a translation.
        keys.sort(Comparator.<TagKey<Item>, Boolean>comparing(key -> !"minecraft".equals(key.location().getNamespace()))
                .thenComparing(key -> key.location().toString()));
        for (TagKey<Item> key : keys) {
            Set<Identifier> items = new HashSet<>();
            BuiltInRegistries.ITEM.getTagOrEmpty(key)
                    .forEach(holder -> items.add(BuiltInRegistries.ITEM.getKey(holder.value())));
            if (items.size() > 1) {
                out.putIfAbsent(Set.copyOf(items), key.location());
            }
        }
        return out;
    }

    // --- item stacks --------------------------------------------------------------------------------

    /** Whether a stack is just its item: no name, enchantment, damage, contents or other data. */
    public static boolean plain(ItemStack stack) {
        //? if >=1.20.5 {
        return stack.getComponentsPatch().isEmpty();
        //?} else {
        /*// Before 1.20.5 every item that wears out carries its damage, also a new one.
        return !stack.hasTag() || (stack.getTag().size() == 1 && stack.getTag().contains("Damage")
                && stack.getDamageValue() == 0);
        *///?}
    }

    /** What a used-up item leaves behind, such as the bucket of a milk bucket. */
    static ItemStack leftover(Item item) {
        //? if >=26.1 {
        ItemStackTemplate left = item.getCraftingRemainder();
        return left == null ? ItemStack.EMPTY : left.create();
        //?} else if >=1.21.2 {
        /*return item.getCraftingRemainder();
        *///?} else {
        /*Item left = item.getCraftingRemainingItem();
        return left == null ? ItemStack.EMPTY : new ItemStack(left);
        *///?}
    }
}
