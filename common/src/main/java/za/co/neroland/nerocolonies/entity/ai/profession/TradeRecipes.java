package za.co.neroland.nerocolonies.entity.ai.profession;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

import org.jetbrains.annotations.Nullable;

/**
 * What the working trades turn into what: the Cook, Researcher and Toolsmith conversions, and the
 * Miller's and Mason's {@link Batch batches} (a conversion with an input reserve and a product cap,
 * chosen by {@link #pick}). All ids are vanilla item paths ({@code minecraft:} items),
 * so the tables need no registry to be read and are unit-tested; a behaviour skips a line whose items
 * are not registered. Every conversion is all-or-nothing: the inputs leave storage only when the
 * output is known to fit.
 */
public final class TradeRecipes {

    /** One input line: so many of an item. */
    public record Part(String item, int count) {
    }

    /** A conversion: these inputs make {@code count} of {@code output}. */
    public record Conversion(List<Part> inputs, String output, int count) {
    }

    private TradeRecipes() {
    }

    private static Conversion one(String input, String output) {
        return new Conversion(List.of(new Part(input, 1)), output, 1);
    }

    /** What a Cook makes, in the order it looks for work. */
    public static final List<Conversion> COOKING = List.of(
            one("beef", "cooked_beef"),
            one("porkchop", "cooked_porkchop"),
            one("mutton", "cooked_mutton"),
            one("chicken", "cooked_chicken"),
            one("rabbit", "cooked_rabbit"),
            one("cod", "cooked_cod"),
            one("salmon", "cooked_salmon"),
            one("potato", "baked_potato"),
            one("kelp", "dried_kelp"),
            new Conversion(List.of(new Part("wheat", 3)), "bread", 1));

    /**
     * What a Researcher prepares when the next research needs it: the refining steps between what the
     * colony gathers and what a research cost asks for. Keyed by the output.
     */
    public static final Map<String, Conversion> RESEARCH_PREP;

    static {
        Map<String, Conversion> prep = new LinkedHashMap<>();
        prep.put("glass", one("sand", "glass"));
        prep.put("iron_ingot", one("raw_iron", "iron_ingot"));
        prep.put("copper_ingot", one("raw_copper", "copper_ingot"));
        prep.put("gold_ingot", one("raw_gold", "gold_ingot"));
        prep.put("paper", new Conversion(List.of(new Part("sugar_cane", 3)), "paper", 3));
        prep.put("book", new Conversion(List.of(new Part("paper", 3), new Part("leather", 1)), "book", 1));
        prep.put("smooth_stone", one("stone", "smooth_stone"));
        prep.put("stone", one("cobblestone", "stone"));
        prep.put("charcoal", one("oak_log", "charcoal"));
        RESEARCH_PREP = Map.copyOf(prep);
    }

    /** The vanilla crafting cost of the trade tools a Toolsmith makes. */
    public static final Map<String, List<Part>> TOOL_COSTS = Map.of(
            "iron_hoe", List.of(new Part("iron_ingot", 2), new Part("stick", 2)),
            "iron_axe", List.of(new Part("iron_ingot", 3), new Part("stick", 2)),
            "iron_pickaxe", List.of(new Part("iron_ingot", 3), new Part("stick", 2)),
            "iron_shovel", List.of(new Part("iron_ingot", 1), new Part("stick", 2)),
            "iron_sword", List.of(new Part("iron_ingot", 2), new Part("stick", 1)),
            "book", List.of(new Part("paper", 3), new Part("leather", 1)),
            "fishing_rod", List.of(new Part("stick", 3), new Part("string", 2)),
            "shears", List.of(new Part("iron_ingot", 2)));

    /** What a datapack trade tool with no known recipe costs: one iron ingot, as before. */
    public static final List<Part> FALLBACK_TOOL_COST = List.of(new Part("iron_ingot", 1));

    /** The cost of making a tool by its vanilla item path (or the fallback for anything else). */
    public static List<Part> toolCost(String namespace, String path) {
        if ("minecraft".equals(namespace)) {
            List<Part> cost = TOOL_COSTS.get(path);
            if (cost != null) {
                return cost;
            }
        }
        return FALLBACK_TOOL_COST;
    }

    // --- the Miller and the Mason ------------------------------------------------

    /**
     * One batch a workshop trade runs: the conversion, how many of its first input the colony keeps back
     * for other trades, and the stock of its output at which the trade stops making more.
     */
    public record Batch(Conversion conversion, int reserve, int cap) {
    }

    /** How many of a product the Mason keeps in store before it stops. */
    public static final int MASON_CAP = 128;

    /** How many of a product the Miller keeps in store before it stops. */
    public static final int MILLER_CAP = 64;

    /**
     * What a Miller grinds and bakes, in the order it looks: wheat into bread (leaving the Cook and the
     * Farmers {@code 16} wheat), bones into bone meal (leaving four for the kennel's wolves) and sugar cane
     * into sugar (leaving eight for the Researcher's paper).
     */
    public static final List<Batch> MILLING = List.of(
            new Batch(new Conversion(List.of(new Part("wheat", 3)), "bread", 1), 16, MILLER_CAP),
            new Batch(new Conversion(List.of(new Part("bone", 1)), "bone_meal", 3), 4, MILLER_CAP),
            new Batch(new Conversion(List.of(new Part("sugar_cane", 1)), "sugar", 1), 8, MILLER_CAP));

    /** The cobblestone a Mason always leaves for the Builders and the paving. */
    public static final int COBBLESTONE_RESERVE = 64;

    /**
     * What a Mason dresses, in the order it looks: cobblestone into stone bricks, stone into smooth stone
     * (the same furnace-free step the Researcher uses) and four clay balls into a block of bricks.
     */
    public static final List<Batch> MASONRY = List.of(
            new Batch(one("cobblestone", "stone_bricks"), COBBLESTONE_RESERVE, MASON_CAP),
            new Batch(one("stone", "smooth_stone"), 16, MASON_CAP),
            new Batch(new Conversion(List.of(new Part("clay_ball", 4)), "bricks", 1), 0, MASON_CAP));

    /**
     * The batch that makes a colony style's paving block, when the Mason can make it from what the colony
     * gathers, or null (cobblestone is gathered as it is; stone bricks are already in {@link #MASONRY}).
     *
     * @param paving the item path of the paving block (a vanilla item)
     */
    @Nullable
    public static Batch pavingBatch(String paving) {
        return switch (paving) {
            case "sandstone" -> new Batch(new Conversion(List.of(new Part("sand", 4)), "sandstone", 1), 0, MASON_CAP);
            case "smooth_stone" -> new Batch(one("stone", "smooth_stone"), 16, MASON_CAP);
            case "bricks" -> new Batch(new Conversion(List.of(new Part("clay_ball", 4)), "bricks", 1), 0, MASON_CAP);
            case "stone" -> new Batch(one("cobblestone", "stone"), COBBLESTONE_RESERVE, MASON_CAP);
            default -> null;
        };
    }

    /**
     * The first batch that may run now: its output is below its cap, and storage holds every input with
     * the first input's reserve still left over afterwards. Null when none may.
     *
     * @param stored how many of a vanilla item path the colony holds
     */
    @Nullable
    public static Batch pick(List<Batch> batches, ToIntFunction<String> stored) {
        for (Batch batch : batches) {
            if (ready(batch, stored)) {
                return batch;
            }
        }
        return null;
    }

    /** Whether one batch may run now (see {@link #pick}). */
    public static boolean ready(Batch batch, ToIntFunction<String> stored) {
        Conversion conversion = batch.conversion();
        if (stored.applyAsInt(conversion.output()) >= batch.cap()) {
            return false;
        }
        for (int i = 0; i < conversion.inputs().size(); i++) {
            Part part = conversion.inputs().get(i);
            int keep = i == 0 ? Math.max(0, batch.reserve()) : 0;
            if (stored.applyAsInt(part.item()) - keep < part.count()) {
                return false;
            }
        }
        return true;
    }

    /** Seeds a Farmer sows, most common first, with the crop block each grows into. */
    public static final List<Part> SEEDS = List.of(
            new Part("wheat_seeds", 1), new Part("carrot", 1), new Part("potato", 1),
            new Part("beetroot_seeds", 1));

    /** The crop block path a seed item path grows into, or null. */
    public static String cropFor(String seed) {
        return switch (seed) {
            case "wheat_seeds" -> "wheat";
            case "carrot" -> "carrots";
            case "potato" -> "potatoes";
            case "beetroot_seeds" -> "beetroots";
            default -> null;
        };
    }

    /** The seed item path a crop block path is replanted from, or null. */
    public static String seedFor(String crop) {
        return switch (crop) {
            case "wheat" -> "wheat_seeds";
            case "carrots" -> "carrot";
            case "potatoes" -> "potato";
            case "beetroots" -> "beetroot_seeds";
            default -> null;
        };
    }
}
