package za.co.neroland.nerocolonies.colony.orders;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import net.minecraft.resources.Identifier;

/**
 * One way to make something: what goes in, what comes out, which trade does it and where (since 1.13.0). Read from
 * the making files and the server's recipes by {@link RecipeBook}. Pure.
 *
 * @param kind      crafted, smelted or made as the file says
 * @param trade     the trade that does it
 * @param buildings where it can be done
 * @param inputs    what one run uses
 * @param fuel      what a furnace burns: one for every {@link #FUEL_RUNS} runs or part of them
 * @param output    what comes out
 * @param count     how many of it one run gives
 * @param energy    energy one run draws from the colony's power sources
 */
public record MakingRecipe(Kind kind, Identifier trade, Set<Identifier> buildings, List<Ingredient> inputs,
        Optional<Ingredient> fuel, Identifier output, int count, long energy) {

    /** How many runs one piece of fuel lasts, as in a furnace. */
    public static final int FUEL_RUNS = 8;

    /** Most runs a Neran does in one go. */
    public static final int BATCH = 8;

    /** How a thing is made; it decides what the Neran is seen doing. */
    public enum Kind {
        CRAFT, SMELT, MAKE
    }

    /**
     * Something a recipe uses: any of these items, and how many for a run.
     *
     * @param tag the tag that names exactly these items, for lists that people read; empty when there is none
     */
    public record Ingredient(List<Identifier> options, int count, Optional<Identifier> tag) {

        public Ingredient {
            options = List.copyOf(options);
            count = Math.max(1, count);
        }

        public Ingredient(List<Identifier> options, int count) {
            this(options, count, Optional.empty());
        }
    }

    public MakingRecipe {
        buildings = Set.copyOf(buildings);
        inputs = List.copyOf(inputs);
        count = Math.max(1, count);
    }

    /** How many runs give at least {@code wanted}. */
    public int runsFor(int wanted) {
        return (Math.max(0, wanted) + this.count - 1) / this.count;
    }

    /** How much fuel {@code runs} need. */
    public int fuelFor(int runs) {
        return this.fuel.isEmpty() ? 0 : (Math.max(0, runs) + FUEL_RUNS - 1) / FUEL_RUNS * this.fuel.get().count();
    }
}
