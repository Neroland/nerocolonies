package za.co.neroland.nerocolonies.colony.orders;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import net.minecraft.resources.Identifier;

/**
 * Works out the steps that fill a colony's orders (since 1.13.0). Pure: item ids and counts in, steps and missing
 * parts out. A plan is never kept: it is worked out again from what the colony has now, so nothing goes stale
 * when goods come, go or are used by somebody else.
 *
 * <ul>
 *   <li>Orders are served in list order, and share one stock: what the first one uses the next one does not see.</li>
 *   <li>Parts in stock are used before parts are made. A part that cannot be made in full is made as far as it
 *       goes, and the rest is missing.</li>
 *   <li>A "keep" order never uses up what another "keep" order looks after, so ingots and blocks do not go
 *       round in circles.</li>
 *   <li>Depth, tries and steps are limited, and nothing is made out of itself.</li>
 * </ul>
 */
public final class OrderPlanner {

    /** How many steps deep parts of parts go. */
    static final int MAX_DEPTH = 8;
    /** How many recipes are tried for one order. */
    static final int MAX_TRIES = 2_000;
    /** Most steps in the plan of one order. */
    static final int MAX_STEPS = 64;

    /** A step of an order: how many runs it needs, and how many could begin with what is in stock. */
    public record Step(long order, MakingRecipe recipe, int runs, int ready, boolean last) {
    }

    /** What an order still lacks. */
    public record Missing(long order, MakingRecipe.Ingredient what, int count) {
    }

    /** The plan of all orders. {@code unknown} holds the orders nobody in the colony can make. */
    public record Plan(List<Step> steps, List<Missing> missing, Set<Long> unknown) {

        public static final Plan EMPTY = new Plan(List.of(), List.of(), Set.of());

        public List<Missing> missing(long order) {
            return this.missing.stream().filter(part -> part.order() == order).toList();
        }
    }

    /**
     * What the colony has.
     *
     * @param owned    everything in storage
     * @param spare    what orders may use of it
     * @param coming   goods being made now that will go to storage
     * @param finished for each one-off order, how many of its items are being made now
     */
    public record Stock(Map<Identifier, Integer> owned, Map<Identifier, Integer> spare,
            Map<Identifier, Integer> coming, Map<Long, Integer> finished) {
    }

    private record Change(Map<Identifier, Integer> map, Identifier item, int before) {
    }

    private record Supply(int present, int missing) {
    }

    private final Function<Identifier, List<MakingRecipe>> book;
    private final Map<Identifier, Integer> spare;
    private final Map<Identifier, Integer> coming;
    private Map<Identifier, Integer> floor = Map.of();
    private final List<Step> steps = new ArrayList<>();
    private final Deque<Change> undo = new ArrayDeque<>();
    private long order;
    private int tries;
    private int firstStep;

    private OrderPlanner(Function<Identifier, List<MakingRecipe>> book, Stock stock) {
        this.book = book;
        this.spare = new HashMap<>(stock.spare());
        this.coming = new HashMap<>(stock.coming());
    }

    /**
     * The plan for {@code orders}.
     *
     * @param book the recipes this colony can work by, for an item
     */
    public static Plan plan(List<Order> orders, Function<Identifier, List<MakingRecipe>> book, Stock stock) {
        OrderPlanner planner = new OrderPlanner(book, stock);
        List<Missing> missing = new ArrayList<>();
        Set<Long> unknown = new HashSet<>();
        Map<Identifier, Integer> kept = new HashMap<>();
        for (Order order : orders) {
            if (order.keep()) {
                kept.merge(order.item(), order.count(), Math::max);
            }
        }
        for (Order order : orders) {
            int wanted = order.keep()
                    ? order.count() - stock.owned().getOrDefault(order.item(), 0)
                            - planner.coming.getOrDefault(order.item(), 0)
                    : order.count() - order.made() - stock.finished().getOrDefault(order.id(), 0);
            if (book.apply(order.item()).isEmpty()) {
                unknown.add(order.id());
                continue;
            }
            if (wanted > 0) {
                planner.floor = order.keep() ? kept : Map.of();
                missing.addAll(planner.serve(order, wanted));
            }
        }
        return new Plan(List.copyOf(planner.steps), List.copyOf(missing), Set.copyOf(unknown));
    }

    // --- one order ------------------------------------------------------------------------------

    private List<Missing> serve(Order wish, int wanted) {
        this.order = wish.id();
        this.tries = 0;
        this.firstStep = this.steps.size();
        MakingRecipe best = null;
        int least = Integer.MAX_VALUE;
        for (MakingRecipe recipe : this.book.apply(wish.item())) {
            int mark = this.undo.size();
            int step = this.steps.size();
            Map<MakingRecipe.Ingredient, Integer> lacks = expand(recipe, recipe.runsFor(wanted));
            int total = lacks.values().stream().mapToInt(Integer::intValue).sum();
            if (total == 0) {
                this.undo.clear();
                return List.of();
            }
            rollBack(mark, step);
            if (total < least) {
                least = total;
                best = recipe;
            }
        }
        if (best == null) {
            return List.of();
        }
        List<Missing> out = new ArrayList<>();
        expand(best, best.runsFor(wanted)).forEach((what, count) -> out.add(new Missing(wish.id(), what, count)));
        this.undo.clear();
        return out;
    }

    /** Plans the last step of an order with as many of its parts as can be had, and says what is missing. */
    private Map<MakingRecipe.Ingredient, Integer> expand(MakingRecipe recipe, int runs) {
        Map<MakingRecipe.Ingredient, Integer> lacks = new LinkedHashMap<>();
        Set<Identifier> path = new HashSet<>(Set.of(recipe.output()));
        int ready = runs;
        for (MakingRecipe.Ingredient input : recipe.inputs()) {
            Supply got = supply(input, input.count() * runs, path, 1);
            ready = Math.min(ready, got.present() / input.count());
            if (got.missing() > 0) {
                lacks.merge(input, got.missing(), Integer::sum);
            }
        }
        if (recipe.fuel().isPresent()) {
            MakingRecipe.Ingredient fuel = recipe.fuel().get();
            Supply got = supply(fuel, recipe.fuelFor(runs), path, 1);
            ready = Math.min(ready, got.present() / fuel.count() * MakingRecipe.FUEL_RUNS);
            if (got.missing() > 0) {
                lacks.merge(fuel, got.missing(), Integer::sum);
            }
        }
        this.steps.add(new Step(this.order, recipe, runs, ready, true));
        return lacks;
    }

    /** Finds {@code need} of an ingredient: in stock, on its way, or to be made. */
    private Supply supply(MakingRecipe.Ingredient what, int need, Set<Identifier> path, int depth) {
        int left = need;
        List<Identifier> options = new ArrayList<>(what.options());
        options.sort((a, b) -> Integer.compare(free(b), free(a)));
        for (Identifier option : options) {
            left -= take(this.spare, option, Math.min(left, free(option)));
        }
        int present = need - left;
        for (Identifier option : options) {
            left -= take(this.coming, option, Math.min(left, this.coming.getOrDefault(option, 0)));
        }
        for (Identifier option : options) {
            if (left <= 0 || depth >= MAX_DEPTH) {
                break;
            }
            if (!path.contains(option)) {
                left -= makeUpTo(option, left, path, depth);
            }
        }
        return new Supply(present, Math.max(0, left));
    }

    /** Plans making up to {@code need} of an item with everything it takes, and says how many that gives. */
    private int makeUpTo(Identifier item, int need, Set<Identifier> path, int depth) {
        int made = 0;
        for (MakingRecipe recipe : this.book.apply(item)) {
            int left = need - made;
            if (left <= 0) {
                break;
            }
            int runs = recipe.runsFor(left);
            int done = 0;
            if (whole(recipe, runs, path, depth)) {
                done = runs;
            } else {
                done = most(recipe, runs - 1, path, depth);
            }
            int got = Math.min(left, done * recipe.count());
            // What a run gives beyond the need is there for the next step that wants it.
            change(this.coming, item, done * recipe.count() - got);
            made += got;
        }
        return made;
    }

    /** Plans the most runs that work, up to {@code limit}, as one step: a piece of fuel serves several runs. */
    private int most(MakingRecipe recipe, int limit, Set<Identifier> path, int depth) {
        int low = 0;
        int high = limit;
        while (low < high) {
            int middle = low == 0 ? 1 : (low + high + 1) / 2; // one run first: often not even that works
            int mark = this.undo.size();
            int step = this.steps.size();
            if (whole(recipe, middle, path, depth)) {
                rollBack(mark, step);
                low = middle;
            } else {
                high = middle - 1;
            }
        }
        return low > 0 && whole(recipe, low, path, depth) ? low : 0;
    }

    /** Plans a step in full, or changes nothing. */
    private boolean whole(MakingRecipe recipe, int runs, Set<Identifier> path, int depth) {
        if (++this.tries > MAX_TRIES || this.steps.size() - this.firstStep >= MAX_STEPS) {
            return false;
        }
        int mark = this.undo.size();
        int step = this.steps.size();
        path.add(recipe.output());
        int ready = runs;
        boolean fine = true;
        for (MakingRecipe.Ingredient input : recipe.inputs()) {
            Supply got = supply(input, input.count() * runs, path, depth + 1);
            ready = Math.min(ready, got.present() / input.count());
            if (got.missing() > 0) {
                fine = false;
                break;
            }
        }
        if (fine && recipe.fuel().isPresent()) {
            MakingRecipe.Ingredient fuel = recipe.fuel().get();
            Supply got = supply(fuel, recipe.fuelFor(runs), path, depth + 1);
            ready = Math.min(ready, got.present() / fuel.count() * MakingRecipe.FUEL_RUNS);
            fine = got.missing() == 0;
        }
        path.remove(recipe.output());
        if (!fine) {
            rollBack(mark, step);
            return false;
        }
        this.steps.add(new Step(this.order, recipe, runs, ready, false));
        return true;
    }

    // --- the shared stock -----------------------------------------------------------------------

    private int free(Identifier item) {
        return Math.max(0, this.spare.getOrDefault(item, 0) - this.floor.getOrDefault(item, 0));
    }

    private int take(Map<Identifier, Integer> from, Identifier item, int count) {
        if (count <= 0) {
            return 0;
        }
        change(from, item, -count);
        return count;
    }

    private void change(Map<Identifier, Integer> map, Identifier item, int by) {
        if (by == 0) {
            return;
        }
        int before = map.getOrDefault(item, 0);
        this.undo.push(new Change(map, item, before));
        map.put(item, before + by);
    }

    private void rollBack(int mark, int step) {
        while (this.undo.size() > mark) {
            Change change = this.undo.pop();
            change.map().put(change.item(), change.before());
        }
        this.steps.subList(step, this.steps.size()).clear();
    }
}
