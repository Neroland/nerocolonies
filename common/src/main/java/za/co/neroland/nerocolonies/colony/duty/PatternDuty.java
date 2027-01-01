package za.co.neroland.nerocolonies.colony.duty;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.colony.orders.MakingRecipe;
import za.co.neroland.nerocolonies.colony.orders.RecipeBook;
import za.co.neroland.nerocolonies.entity.ColonistEntity;

/**
 * Crafting from Pattern Cards (since 1.15.0). Every card of a crafting recipe in colony storage, linked crates
 * included, teaches the building what it shows, and colony orders do the rest: planning, parts, batches, the
 * counter. Only the result is read from a card. What it costs is the server's own recipe.
 */
public final class PatternDuty {

    private static final Identifier CARD = Identifier.fromNamespaceAndPath("nerologistics", "pattern_card");
    private static final String PATTERN = "nerologistics:crafting_pattern";

    /** Ticks the list of cards is kept. */
    private static final long KEEP_TICKS = 100L;
    private static final int MAX_CARDS = 128;

    private record Known(long at, Set<Item> outputs) {
    }

    private static final Map<UUID, Known> KNOWN = new HashMap<>();

    private PatternDuty() {
    }

    static Duties.Outcome run(ServerLevel level, Colony colony, Duties.Post post, @Nullable ColonistEntity neran) {
        return outputs(level, colony).isEmpty() ? Duties.Outcome.not("no_cards") : Duties.Outcome.done("cards");
    }

    /** What the cards in storage let this colony craft. */
    public static Map<Identifier, List<MakingRecipe>> recipes(ServerLevel level, Colony colony) {
        Duties.Post post = Duties.active(level, colony, Duty.PATTERNS);
        if (post == null) {
            return Map.of();
        }
        Set<Item> outputs = outputs(level, colony);
        return outputs.isEmpty() ? Map.of() : RecipeBook.crafts(level, outputs, post.duty().worker(),
                new LinkedHashSet<>(post.duty().buildings()));
    }

    private static Set<Item> outputs(ServerLevel level, Colony colony) {
        long now = level.getGameTime();
        Known known = KNOWN.get(colony.colonyId());
        if (known != null && now >= known.at() && now - known.at() < KEEP_TICKS) {
            return known.outputs();
        }
        Set<Item> outputs = new LinkedHashSet<>();
        if (BuiltInRegistries.ITEM.containsKey(CARD)) {
            for (ItemStack stack : ColonyStorage.stacks(level.getServer(), colony.colonyId())) {
                if (ForeignData.is(stack, CARD) && outputs.size() < MAX_CARDS) {
                    output(stack, outputs);
                }
            }
        }
        KNOWN.put(colony.colonyId(), new Known(now, outputs));
        return outputs;
    }

    private static void output(ItemStack card, Set<Item> outputs) {
        ForeignData.read(card, PATTERN).ifPresent(pattern -> {
            if (!pattern.get("crafting").asBoolean(false)) {
                return; // a card for a machine: what it makes is not a crafting recipe
            }
            Identifier id = Identifier.tryParse(pattern.get("output").get("id").asString(""));
            if (id != null && BuiltInRegistries.ITEM.containsKey(id)) {
                outputs.add(BuiltInRegistries.ITEM.getValue(id));
            }
        });
    }

    static void forget(UUID colony) {
        KNOWN.remove(colony);
    }

    static void clearCaches() {
        KNOWN.clear();
    }
}
