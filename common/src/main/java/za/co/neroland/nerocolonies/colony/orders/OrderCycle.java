package za.co.neroland.nerocolonies.colony.orders;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.block.entity.PickupCounterBlockEntity;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyBuildings;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyPower;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.colony.Morale;
import za.co.neroland.nerocolonies.colony.Population;
import za.co.neroland.nerocolonies.colony.WorkAccounting;
import za.co.neroland.nerocolonies.colony.duty.PatternDuty;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.ItemTarget;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.ai.DayCycle;
import za.co.neroland.nerocolonies.progression.ColonyGates;

/**
 * The world side of colony orders (since 2.0.0): keeps every colony's plan, hands out batches of work, and takes
 * the results in.
 *
 * <p><b>Goods are in exactly one place.</b> {@link #start} takes a batch's parts out of storage, and from then on
 * they are in the worker's hands. {@link #finish} turns them into the product, {@link #deliver} puts that on the
 * counter or into storage, and {@link #giveBack} returns the parts of a batch that is not finished.
 *
 * <p>Nerans do the work where they can ({@code entity/ai/profession/OrderWork}). {@link #tick} does a batch for
 * each trade whose Nerans did none lately, so orders go on with nobody there to watch.
 *
 * <p>Plans and work under way are session memory. After a restart a Neran brings what it carried back to storage
 * and the plan is worked out again.
 */
public final class OrderCycle {

    /** Ticks the Nerans of a trade have to begin a step before the colony cycle does it: a rest and a walk. */
    private static final long FIRST_TRY_TICKS = 600L;
    /** How long a plan holds when nothing is known to have changed, in ticks. */
    private static final int PLAN_TICKS = 100;
    /** How long a batch in a Neran's hands counts as on its way, in ticks. */
    private static final int BATCH_TICKS = 4_800;

    /** How an order stands. Sent by its number: append only. */
    public enum State {
        /** A Neran is on it. */
        MAKING,
        /** Everything is there; the next free Neran of the trade takes it. */
        WAITING,
        /** Parts are missing that nobody here can make. */
        MISSING,
        /** As much in stock as was asked for. */
        STOCKED,
        /** No finished building of this colony can make it. */
        UNKNOWN,
        /** The Pickup Counter has to be emptied first. */
        COUNTER_FULL,
        /** The colony has no power to spare. */
        NO_POWER,
        /** Orders are switched off on this server. */
        OFF
    }

    /** A batch of work. {@code last} is the step that gives the ordered item itself. */
    public record Job(long order, MakingRecipe recipe, int runs, boolean last, long since) {
        public int items() {
            return this.runs * this.recipe.count();
        }
    }

    /** A batch with its parts. */
    public record Batch(Job job, List<ItemStack> goods) {
    }

    /** What orders lack, for the needs list. */
    public record Shortfall(ItemTarget target, int needed, int have) {
    }

    private static final class Session {
        OrderPlanner.Plan plan = OrderPlanner.Plan.EMPTY;
        Map<Identifier, Integer> owned = Map.of();
        long planned;
        boolean stale = true;
        final Map<UUID, Job> jobs = new LinkedHashMap<>();
        final Map<Identifier, Long> worked = new HashMap<>();
        final Set<Long> powerless = new HashSet<>();
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    private OrderCycle() {
    }

    private static Session session(UUID colony) {
        return SESSIONS.computeIfAbsent(colony, id -> new Session());
    }

    /** Whether orders are worked on in this colony. */
    public static boolean enabled(MinecraftServer server, Colony colony) {
        return NeroColoniesConfig.COLONY_ORDERS.get() && !ColonyLife.isSandbox(server, colony.colonyId());
    }

    /** Says that an order or the colony's stock changed, so the next question makes a new plan. */
    public static void changed(UUID colony) {
        Session session = SESSIONS.get(colony);
        if (session != null) {
            session.stale = true;
        }
    }

    // --- the plan -------------------------------------------------------------------------------

    /** What this colony's finished buildings can make: the recipes for each item. */
    public static Map<Identifier, List<MakingRecipe>> book(ServerLevel level, Colony colony) {
        Set<Identifier> built = ColonyBuildings.placed(level, colony).stream()
                .map(ColonyBuildings.Placed::kind).collect(Collectors.toSet());
        Map<Identifier, List<MakingRecipe>> out = new LinkedHashMap<>();
        if (!built.isEmpty()) {
            RecipeBook.all(level).forEach((item, recipes) -> {
                List<MakingRecipe> mine = recipes.stream()
                        .filter(recipe -> recipe.buildings().stream().anyMatch(built::contains)).toList();
                if (!mine.isEmpty()) {
                    out.put(item, mine);
                }
            });
        }
        // Pattern Cards in storage teach a building that crafts from patterns what they show.
        PatternDuty.recipes(level, colony).forEach((item, recipes) -> out.merge(item, recipes, (ours, more) -> {
            List<MakingRecipe> both = new ArrayList<>(ours);
            more.stream().filter(recipe -> !both.contains(recipe)).forEach(both::add);
            return both;
        }));
        return out;
    }

    private static Session plan(ServerLevel level, Colony colony, ColonyOrders.Account account) {
        Session session = session(colony.colonyId());
        long now = level.getGameTime();
        if (!session.stale && now >= session.planned && now - session.planned < PLAN_TICKS) {
            return session;
        }
        session.stale = false;
        session.planned = now;
        session.jobs.values().removeIf(job -> now - job.since() > BATCH_TICKS || now < job.since());
        OrderReserves.Counted stock = OrderReserves.count(level.getServer(), colony);
        session.owned = stock.owned();
        Map<Identifier, Integer> coming = new HashMap<>();
        Map<Long, Integer> finished = new HashMap<>();
        for (Job job : session.jobs.values()) {
            Order order = account.order(job.order());
            if (job.last() && order != null && !order.keep()) {
                finished.merge(job.order(), job.items(), Integer::sum);
            } else {
                coming.merge(job.recipe().output(), job.items(), Integer::sum);
            }
        }
        List<Order> open = account.orders().stream().filter(order -> order.keep() || !account.full()).toList();
        Map<Identifier, List<MakingRecipe>> book = book(level, colony);
        session.plan = open.isEmpty() ? OrderPlanner.Plan.EMPTY
                : OrderPlanner.plan(open, item -> book.getOrDefault(item, List.of()),
                        new OrderPlanner.Stock(stock.owned(), stock.spare(), coming, finished));
        return session;
    }

    /** How an order stands now. */
    public static State state(ServerLevel level, Colony colony, ColonyOrders.Account account, Order order) {
        if (!enabled(level.getServer(), colony)) {
            return State.OFF;
        }
        if (!order.keep() && account.full()) {
            return State.COUNTER_FULL;
        }
        Session session = plan(level, colony, account);
        if (session.plan.unknown().contains(order.id())) {
            return State.UNKNOWN;
        }
        if (session.jobs.values().stream().anyMatch(job -> job.order() == order.id())) {
            return State.MAKING;
        }
        if (session.powerless.contains(order.id())) {
            return State.NO_POWER;
        }
        if (!session.plan.missing(order.id()).isEmpty()) {
            return State.MISSING; // also when some of its parts can be made meanwhile
        }
        if (session.plan.steps().stream().anyMatch(step -> step.order() == order.id() && step.ready() > 0)) {
            return State.WAITING;
        }
        return order.keep() && owned(level, colony, account, order.item()) >= order.count()
                ? State.STOCKED : State.WAITING;
    }

    /** What an order lacks. */
    public static List<OrderPlanner.Missing> missing(ServerLevel level, Colony colony,
            ColonyOrders.Account account, Order order) {
        return enabled(level.getServer(), colony) ? plan(level, colony, account).plan.missing(order.id())
                : List.of();
    }

    /** How many of an item are in storage, as orders count them. */
    public static int owned(ServerLevel level, Colony colony, ColonyOrders.Account account, Identifier item) {
        return plan(level, colony, account).owned.getOrDefault(item, 0);
    }

    /** What the needs list shows for orders. */
    public static List<Shortfall> shortfalls(ServerLevel level, Colony colony) {
        ColonyOrders.Account account = ColonyOrders.get(level.getServer()).peek(colony.colonyId());
        if (account == null || account.orders().isEmpty() || !enabled(level.getServer(), colony)) {
            return List.of();
        }
        Map<MakingRecipe.Ingredient, Integer> lacks = new LinkedHashMap<>();
        for (OrderPlanner.Missing missing : plan(level, colony, account).plan.missing()) {
            lacks.merge(new MakingRecipe.Ingredient(missing.what().options(), 1, missing.what().tag()),
                    missing.count(), Integer::sum);
        }
        List<Shortfall> out = new ArrayList<>();
        lacks.forEach((what, count) -> {
            ItemTarget target = target(what, count);
            int have = ColonyStorage.count(level.getServer(), colony.colonyId(), target);
            out.add(new Shortfall(target, have + count, have));
        });
        return out;
    }

    /** An ingredient as the lists name it: by its tag when it has one, else by its first item. */
    public static ItemTarget target(MakingRecipe.Ingredient what, int count) {
        return what.tag().isPresent() ? new ItemTarget(Optional.empty(), what.tag(), count)
                : new ItemTarget(Optional.of(what.options().get(0)), Optional.empty(), count);
    }

    // --- batches --------------------------------------------------------------------------------

    /** Whether there is a batch for this worker to do. Cheap: asked before walking anywhere. */
    public static boolean hasWork(ServerLevel level, Colony colony, Identifier trade, @Nullable Item tool) {
        ColonyOrders.Account account = ColonyOrders.get(level.getServer()).peek(colony.colonyId());
        return account != null && !account.orders().isEmpty() && enabled(level.getServer(), colony)
                && !steps(plan(level, colony, account), trade, tool).isEmpty();
    }

    private static List<OrderPlanner.Step> steps(Session session, Identifier trade, @Nullable Item tool) {
        Identifier own = tool == null ? null : BuiltInRegistries.ITEM.getKey(tool);
        return session.plan.steps().stream()
                .filter(step -> step.ready() > 0 && step.recipe().trade().equals(trade)
                        && (own == null || !uses(step.recipe(), own)))
                .toList();
    }

    /** A Neran cannot tell a tool it makes from the one it works with; the colony cycle does those. */
    private static boolean uses(MakingRecipe recipe, Identifier item) {
        return recipe.output().equals(item)
                || recipe.inputs().stream().anyMatch(input -> input.options().contains(item));
    }

    /**
     * Takes the parts of the next batch for a trade out of storage, all of them or none.
     *
     * @param worker the Neran that does it, or null for the colony cycle
     * @param slots  how many stacks the worker can carry
     */
    @Nullable
    public static Batch start(ServerLevel level, Colony colony, Identifier trade, @Nullable ColonistEntity worker,
            @Nullable Item tool, int slots) {
        MinecraftServer server = level.getServer();
        ColonyOrders.Account account = ColonyOrders.get(server).peek(colony.colonyId());
        if (account == null || account.orders().isEmpty() || !enabled(server, colony)) {
            return null;
        }
        Session session = plan(level, colony, account);
        for (OrderPlanner.Step step : steps(session, trade, tool)) {
            MakingRecipe recipe = step.recipe();
            int runs = Math.min(step.ready(), MakingRecipe.BATCH);
            while (runs > 1 && stacks(recipe, runs) > slots) {
                runs--;
            }
            if (stacks(recipe, runs) > slots) {
                continue;
            }
            if (recipe.energy() > 0L) {
                long power = ColonyPower.available(level, colony) / recipe.energy();
                if (power <= 0L) {
                    session.powerless.add(step.order());
                    continue;
                }
                runs = (int) Math.min(runs, power);
            }
            session.powerless.remove(step.order());
            List<ItemStack> goods = take(server, colony.colonyId(), recipe, runs);
            session.stale = true;
            if (goods == null || goods.size() > slots) {
                if (goods != null) {
                    goods.forEach(stack -> ColonyStorage.insertAnywhere(server, colony.colonyId(), stack));
                }
                continue;
            }
            Job job = new Job(step.order(), recipe, runs, step.last(), level.getGameTime());
            if (worker != null) {
                session.jobs.put(worker.getUUID(), job);
            }
            return new Batch(job, goods);
        }
        return null;
    }

    /** The most stacks a batch fills, before or after the work. */
    private static int stacks(MakingRecipe recipe, int runs) {
        int in = recipe.fuel().isPresent() ? 1 : 0;
        for (MakingRecipe.Ingredient input : recipe.inputs()) {
            in += stacks(input.options().get(0), input.count() * runs);
        }
        return Math.max(in, stacks(recipe.output(), recipe.count() * runs));
    }

    private static int stacks(Identifier item, int count) {
        int max = new ItemStack(BuiltInRegistries.ITEM.getValue(item)).getMaxStackSize();
        return (count + max - 1) / Math.max(1, max);
    }

    /** The parts of {@code runs} runs, or null when they are not all there. */
    @Nullable
    private static List<ItemStack> take(MinecraftServer server, UUID colony, MakingRecipe recipe, int runs) {
        List<ItemStack> goods = new ArrayList<>();
        boolean whole = true;
        for (MakingRecipe.Ingredient input : recipe.inputs()) {
            whole = whole && take(server, colony, input.options(), input.count() * runs, goods);
        }
        if (whole && recipe.fuel().isPresent()) {
            whole = take(server, colony, recipe.fuel().get().options(), recipe.fuelFor(runs), goods);
        }
        if (whole) {
            return goods;
        }
        goods.forEach(stack -> ColonyStorage.insertAnywhere(server, colony, stack));
        return null;
    }

    private static boolean take(MinecraftServer server, UUID colony, List<Identifier> options, int count,
            List<ItemStack> goods) {
        int left = count;
        while (left > 0) {
            ItemStack got = ColonyStorage.take(server, colony, stack -> RecipeBook.plain(stack)
                    && options.contains(BuiltInRegistries.ITEM.getKey(stack.getItem())), left);
            if (got.isEmpty()) {
                return false;
            }
            left -= got.getCount();
            goods.add(got);
        }
        return true;
    }

    /** Whether a batch is still wanted: its order stands, and orders are on. */
    public static boolean wanted(MinecraftServer server, Colony colony, Job job) {
        ColonyOrders.Account account = ColonyOrders.get(server).peek(colony.colonyId());
        return account != null && account.order(job.order()) != null && enabled(server, colony);
    }

    /**
     * Turns a batch's parts into what it makes.
     *
     * @return the product and what the parts leave behind, or null when there is no power for it; the parts are
     *         then still the worker's
     */
    @Nullable
    public static List<ItemStack> finish(ServerLevel level, Colony colony, @Nullable ColonistEntity worker, Job job,
            List<ItemStack> parts) {
        MakingRecipe recipe = job.recipe();
        if (recipe.energy() > 0L && !ColonyPower.draw(level, colony, recipe.energy() * job.runs())) {
            session(colony.colonyId()).powerless.add(job.order());
            return null;
        }
        List<ItemStack> out = new ArrayList<>();
        Item product = BuiltInRegistries.ITEM.getValue(recipe.output());
        int max = new ItemStack(product).getMaxStackSize();
        for (int left = job.items(); left > 0; left -= max) {
            out.add(new ItemStack(product, Math.min(left, max)));
        }
        for (ItemStack part : parts) {
            ItemStack left = RecipeBook.leftover(part.getItem());
            for (int i = 0; !left.isEmpty() && i < part.getCount(); i++) {
                out.add(left.copy());
            }
        }
        if (worker != null) {
            session(colony.colonyId()).worked.put(recipe.trade(), level.getGameTime());
        }
        return stepFinished(level, colony, worker, job, out);
    }

    /**
     * <b>The one moment a step of an order is done</b>, by a Neran or by the colony cycle. Everything that wants
     * to know who made what, or to change what came out (experience, signed goods), belongs here.
     *
     * @param worker the Neran that did it, or null when the colony cycle did
     * @param goods  what came out: the product first, then what the parts left behind
     * @return the goods as they go on to the counter or storage
     */
    private static List<ItemStack> stepFinished(ServerLevel level, Colony colony, @Nullable ColonistEntity worker,
            Job job, List<ItemStack> goods) {
        za.co.neroland.nerocolonies.colony.school.Signature.sign(level, colony, worker, job.recipe().trade(), goods,
                job.recipe().output());
        return goods;
    }

    /** Hands a batch's goods in: an order's own items at the counter, everything else in storage. */
    public static void deliver(ServerLevel level, Colony colony, @Nullable ColonistEntity worker, Job job,
            List<ItemStack> goods) {
        MinecraftServer server = level.getServer();
        ColonyOrders store = ColonyOrders.get(server);
        ColonyOrders.Account account = store.account(colony.colonyId());
        Session session = session(colony.colonyId());
        session.stale = true;
        if (worker != null) {
            session.jobs.remove(worker.getUUID());
        }
        Order order = account.order(job.order());
        boolean counter = job.last() && order != null && !order.keep();
        int made = 0;
        for (ItemStack stack : goods) {
            int left = counter ? order.count() - order.made() - made : 0;
            if (left > 0 && BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(job.recipe().output())) {
                ItemStack part = stack.split(left);
                made += part.getCount();
                if (account.hasCounter()) {
                    account.lay(part);
                } else {
                    ColonyStorage.insertAnywhere(server, colony.colonyId(), part);
                }
            }
            if (!stack.isEmpty()) {
                ColonyStorage.insertAnywhere(server, colony.colonyId(), stack);
            }
        }
        if (made > 0) {
            Order now = order.withMade(order.made() + made);
            if (now.done()) {
                account.orders.removeIf(old -> old.id() == now.id());
                account.filled++;
                ColonyGates.recordForOwner(server, colony, ColonyGates.FIRST_ORDER);
            } else {
                account.replace(now);
            }
            show(server, account);
        }
        store.setDirty();
    }

    /** The parts of a batch that is not finished go back to storage. */
    public static void giveBack(MinecraftServer server, Colony colony, @Nullable ColonistEntity worker,
            List<ItemStack> parts) {
        parts.forEach(stack -> ColonyStorage.insertAnywhere(server, colony.colonyId(), stack));
        if (worker != null) {
            dropped(colony.colonyId(), worker.getUUID());
        }
    }

    /** A Neran has nothing in hand for an order any more. */
    public static void dropped(UUID colony, UUID worker) {
        Session session = SESSIONS.get(colony);
        if (session != null && session.jobs.remove(worker) != null) {
            session.stale = true;
        }
    }

    // --- the colony cycle -----------------------------------------------------------------------

    /** Once a colony cycle: tidies up, and works for the trades whose Nerans did nothing for an order lately. */
    public static void tick(ServerLevel level, Colony colony) {
        MinecraftServer server = level.getServer();
        ColonyOrders store = ColonyOrders.get(server);
        ColonyOrders.Account account = store.peek(colony.colonyId());
        if (account == null || ColonyLife.isSandbox(server, colony.colonyId())) {
            return;
        }
        if (account.orders.removeIf(order -> !BuiltInRegistries.ITEM.containsKey(order.item()))) {
            store.setDirty(); // its mod is gone
        }
        show(server, account);
        if (account.orders.isEmpty() || !enabled(server, colony)) {
            return;
        }
        Session session = session(colony.colonyId());
        session.stale = true;
        session.powerless.clear();
        if (DayCycle.isNight(level, false) || Morale.workStopped(colony)) {
            return;
        }
        Map<Identifier, Integer> hands = new HashMap<>();
        Set<Identifier> busy = new HashSet<>();
        for (ColonistEntity neran : Population.colonistsOf(level, colony)) {
            if (neran.professionId() != null && !neran.isChildNeran()) {
                hands.merge(neran.professionId(), 1, Integer::sum);
                if (session.jobs.containsKey(neran.getUUID())) {
                    busy.add(neran.professionId());
                }
            }
        }
        long now = level.getGameTime();
        long window = Math.max(FIRST_TRY_TICKS,
                WorkAccounting.window(NeroColoniesConfig.colonyTickInterval()));
        List<OrderPlanner.Step> steps = plan(level, colony, account).plan.steps();
        Set<Identifier> trades = steps.stream().map(step -> step.recipe().trade()).collect(Collectors.toSet());
        Set<Identifier> ready = steps.stream().filter(step -> step.ready() > 0).map(step -> step.recipe().trade())
                .collect(Collectors.toSet());
        for (Identifier trade : trades) {
            if (!cycleWorks(session.worked, trade, hands.containsKey(trade), ready.contains(trade),
                    busy.contains(trade), now, window)) {
                continue;
            }
            for (int i = Math.max(1, hands.getOrDefault(trade, 0)); i > 0; i--) {
                Batch batch = start(level, colony, trade, null, null, Integer.MAX_VALUE);
                if (batch == null) {
                    break;
                }
                List<ItemStack> goods = finish(level, colony, null, batch.job(), batch.goods());
                if (goods == null) {
                    giveBack(server, colony, null, batch.goods());
                    break;
                }
                deliver(level, colony, null, batch.job(), goods);
            }
        }
    }

    /**
     * Whether the colony cycle does a trade's steps itself. Its Nerans get the first try, and only a finished step
     * counts as work: a batch that is begun again and again and never done must not keep the cycle waiting.
     *
     * @param worked when each trade last finished a step, or had nothing to do
     */
    static boolean cycleWorks(Map<Identifier, Long> worked, Identifier trade, boolean hands, boolean ready,
            boolean busy, long now, long window) {
        if (busy) {
            return false; // a batch is in somebody's hands
        }
        if (hands) {
            if (!ready) {
                worked.put(trade, now); // nothing to do yet: that is not idleness
            }
            worked.putIfAbsent(trade, now);
        }
        Long last = worked.get(trade);
        return last == null || !WorkAccounting.recent(last, now, window);
    }

    // --- counters -------------------------------------------------------------------------------

    /** A Pickup Counter was set down, or opened for the first time: the colony whose ground it is on uses it. */
    public static void counterPlaced(ServerLevel level, BlockPos pos) {
        MinecraftServer server = level.getServer();
        Colony colony = ColonyState.get(server).colonyAt(level.dimension(), pos);
        if (colony == null || ColonyLife.isSandbox(server, colony.colonyId())) {
            return;
        }
        ColonyOrders store = ColonyOrders.get(server);
        ColonyOrders.Account account = store.account(colony.colonyId());
        GlobalPos at = GlobalPos.of(level.dimension(), pos.immutable());
        if (!account.counters.contains(at) && account.counters.size() < ColonyOrders.MAX_COUNTERS) {
            account.counters.add(at);
            store.setDirty();
        }
        show(server, account);
    }

    /**
     * A Pickup Counter is gone. What waited stays for the other counters; with none left it goes into storage,
     * and what does not fit lies where the counter was.
     */
    public static void counterGone(ServerLevel level, BlockPos pos) {
        MinecraftServer server = level.getServer();
        ColonyOrders store = ColonyOrders.get(server);
        GlobalPos at = GlobalPos.of(level.dimension(), pos.immutable());
        for (Colony colony : ColonyState.get(server).colonies()) {
            ColonyOrders.Account account = store.peek(colony.colonyId());
            if (account == null || !account.counters.remove(at)) {
                continue;
            }
            store.setDirty();
            if (account.counters.isEmpty()) {
                List<ItemStack> goods = List.copyOf(account.goods);
                account.goods.clear();
                int slots = ColonyStorage.usableSlots(level, colony);
                for (ItemStack stack : goods) {
                    int left = ColonyStorage.insert(server, colony.colonyId(), stack.copy(), slots);
                    if (left > 0) {
                        Block.popResource(level, pos, stack.copyWithCount(left));
                    }
                }
            }
            changed(colony.colonyId());
        }
    }

    /** The colony's counter nearest to {@code from} in this world, in a loaded chunk. */
    @Nullable
    public static BlockPos counter(ServerLevel level, Colony colony, BlockPos from) {
        ColonyOrders.Account account = ColonyOrders.get(level.getServer()).peek(colony.colonyId());
        BlockPos best = null;
        if (account != null) {
            for (GlobalPos at : account.counters) {
                if (at.dimension().equals(level.dimension()) && level.isLoaded(at.pos())
                        && (best == null || from.distSqr(at.pos()) < from.distSqr(best))) {
                    best = at.pos();
                }
            }
        }
        return best;
    }

    /** Lets the counters show what waits on them. Loaded chunks only. */
    static void show(MinecraftServer server, ColonyOrders.Account account) {
        List<GlobalPos> gone = new ArrayList<>();
        for (GlobalPos at : account.counters) {
            ServerLevel level = server.getLevel(at.dimension());
            if (level != null && level.isLoaded(at.pos())) {
                if (level.getBlockEntity(at.pos()) instanceof PickupCounterBlockEntity counter) {
                    counter.show(account.goods);
                } else {
                    gone.add(at);
                }
            }
        }
        for (GlobalPos at : gone) {
            counterGone(server.getLevel(at.dimension()), at.pos());
        }
    }

    // --- the end of a colony --------------------------------------------------------------------

    /** Before a colony is given up in play: what waits at its counters goes back with the rest of its goods. */
    public static void goodsHome(@Nullable MinecraftServer server, UUID colonyId) {
        ColonyOrders.Account account = server == null ? null : ColonyOrders.get(server).peek(colonyId);
        if (account != null) {
            account.goods.forEach(stack -> ColonyStorage.insertAnywhere(server, colonyId, stack));
            account.goods.clear();
            show(server, account);
        }
    }

    /** Forgets everything about a colony's orders. */
    public static void forget(@Nullable MinecraftServer server, UUID colonyId) {
        SESSIONS.remove(colonyId);
        if (server != null) {
            ColonyOrders.get(server).remove(colonyId);
        }
    }

    /** Clears session memory. Called when the server stops. */
    public static void clearCaches() {
        SESSIONS.clear();
    }
}
