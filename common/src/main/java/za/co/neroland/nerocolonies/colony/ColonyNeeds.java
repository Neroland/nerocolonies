package za.co.neroland.nerocolonies.colony;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.Blueprint;
import za.co.neroland.nerocolonies.content.ItemAmount;
import za.co.neroland.nerocolonies.content.ItemTarget;
import za.co.neroland.nerocolonies.content.ProfessionDefinition;
import za.co.neroland.nerocolonies.entity.ColonistEntity;

/**
 * The colony's needs list: what it is short of, why, and how long until it has it.
 *
 * <p>The list is <b>derived</b>, never stored: every time it is asked for it is worked out from
 * three sources, so it cannot drift from the truth.
 *
 * <ol>
 *   <li><b>Storage</b> — a colony with no Colony Depot or Storage Crate has nowhere to keep what it is
 *       given, so placing one is its first need, ahead of everything else.</li>
 *   <li><b>Construction</b> — the unpaid materials of the building under way (or, while founding,
 *       of the next Starter Works), less what the blocks already laid have used. Marked
 *       {@code STARTER} when only the player can supply them. Materials stay in storage until used,
 *       so taking them back out puts them back on this list.</li>
 *   <li><b>Food</b> — the shortfall against a few cycles of what the colony eats.</li>
 *   <li><b>Tools</b> — tradespeople without their trade's tool.</li>
 *   <li><b>Repairs</b>, <b>wonders</b> and <b>machines</b> — what the repair queue, the next wonder phase and
 *       the tended machines (since 1.0.0) are short of.</li>
 *   <li><b>Orders</b> — parts for what the players ordered (since 2.0.0).</li>
 * </ol>
 *
 * <p>Each need shows two times. <em>Alone</em> is how long the colony's own gatherers will take at
 * their current rate (or "never" if nobody gathers that item, as with the Starter Works).
 * <em>With help</em> is zero: hand it over and it is satisfied at once. There are three ways to hand
 * something over, and all three end in colony storage, which is the one place needs are paid from:
 * the beacon screen's "Give needed items" button ({@link #contributeAll}), the Needs Board
 * ({@link #contribute}), or simply putting it in a Colony Depot.
 *
 * <p>The owner or a Chief may prioritise one need — a single item, or a tag such as "any planks" —
 * and the trades that gather it work half as fast again.
 */
public final class ColonyNeeds {

    /** Why the colony needs something. Lower-case name is the payload value. */
    public enum Reason {
        STORAGE, STARTER, CONSTRUCTION, FOOD, TOOLS,
        /** Materials for repairing the colony's buildings (since 1.0.0). Never a morale penalty. */
        REPAIR,
        /**
         * The bill of the next wonder phase, which starts only once all of it is in storage (since 1.0.0).
         * Never a morale penalty, and last: a wonder never comes before what the colony needs to live.
         */
        WONDER,
        /**
         * An input or fuel a tended machine wants while colony storage is at that line's reserve (since 1.0.0).
         * Never a morale penalty, and last: a machine is fed only from what the colony can spare.
         */
        MACHINES,
        /**
         * Seed for the colony's resource crops, when storage holds none and none is growing (since 1.0.0). Never
         * a morale penalty, and last: a resource crop never comes before food or a machine.
         */
        CROPS,
        /**
         * Parts an order lacks and nobody here can make (since 2.0.0). Never a morale penalty, and last: an
         * order is something the player asked for, not something the colony needs.
         */
        ORDERS,
        /** What a building's job lacks (since 2.0.0). Never a morale penalty, and last: the colony lives without. */
        JOBS,
        /** What the Deep Mine lacks to dig on (since 2.0.0). Never a morale penalty, and last. */
        MINE;

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /**
     * One line of the needs list.
     *
     * @param label           an item id, or {@code #tag} for a tag
     * @param nameKey         translation key for display
     * @param etaSoloMinutes  minutes until the colony gathers it alone, or -1 for "not without help"
     */
    public record Need(ItemTarget target, String label, String nameKey, int needed, int have, Reason reason,
            int etaSoloMinutes, boolean priority) {

        public int missing() {
            return Math.max(0, this.needed - this.have);
        }
    }

    /** The item the storage need shows: the Storage Crate. */
    private static final Identifier STORAGE_CRATE =
            Identifier.fromNamespaceAndPath(za.co.neroland.nerocolonies.NeroColoniesCommon.MOD_ID, "storage_crate");

    /** The storage need's name key; the beacon screen keeps it out of "Give needed items". */
    public static final String STORAGE_NAME_KEY = "need.nerocolonies.storage";

    /** Shown while a deposit did not fit. Same reason as a missing crate, so it is not a hand-over. */
    public static final String STORAGE_FULL_NAME_KEY = "need.nerocolonies.storage_full";

    /** Cycles of food the colony likes to keep in hand. */
    public static final int FOOD_BUFFER_CYCLES = 10;

    /** Extra gathering speed for the prioritised need. */
    public static final double PRIORITY_BOOST = 1.5D;

    private static final int TICKS_PER_MINUTE = 1_200;

    private ColonyNeeds() {
    }

    /** The colony's needs right now, most urgent first. */
    public static List<Need> derive(ServerLevel level, Colony colony) {
        MinecraftServer server = level.getServer();
        ColonyStage stage = ColonyProgress.stage(server, colony);
        ColonyLife.Life life = ColonyLife.get(server).peek(colony.colonyId());
        Identifier priority = life == null ? null : life.priorityNeed();
        Identifier priorityTag = life == null ? null : life.priorityTag();
        Map<Identifier, Double> rates = gatherRates(level, colony, priority, priorityTag);
        List<Need> needs = new ArrayList<>();

        // 0. Somewhere to keep things.
        if (!ColonyStorageBlocks.get(server).hasStorage(colony.colonyId())
                && !ColonyLife.isSandbox(server, colony.colonyId())) {
            ItemTarget crate = new ItemTarget(Optional.of(STORAGE_CRATE), Optional.empty(), 1);
            needs.add(new Need(crate, STORAGE_CRATE.toString(), STORAGE_NAME_KEY, 1, 0, Reason.STORAGE, -1,
                    false));
        } else if (WorkNotices.storageFull(colony.colonyId())) {
            ItemTarget crate = new ItemTarget(Optional.of(STORAGE_CRATE), Optional.empty(), 1);
            needs.add(new Need(crate, STORAGE_CRATE.toString(), STORAGE_FULL_NAME_KEY, 1, 0, Reason.STORAGE, -1,
                    false));
        }

        // 1. Construction materials.
        Blueprint building = Construction.activeBlueprint(server, colony.colonyId());
        boolean supplied = Construction.isSupplied(server, colony.colonyId());
        List<ItemTarget> materials = building == null ? List.of()
                : Construction.remainingMaterials(server, colony.colonyId());
        if (building == null && stage == ColonyStage.FOUNDING) {
            List<Blueprint> missing = ColonyProgress.missingStarterWorks(server, colony);
            building = missing.isEmpty() ? null : ColonyStyles.look(
                    za.co.neroland.nerocolonies.content.ColonyDefinitions.stylesForServer(server), missing.get(0),
                    ColonyStyles.styleOf(server, colony.colonyId()));
            materials = building == null ? List.of() : building.materials();
            supplied = false;
        }
        if (building != null && !supplied) {
            Reason reason = building.starter() && stage == ColonyStage.FOUNDING ? Reason.STARTER
                    : Reason.CONSTRUCTION;
            for (ItemTarget material : materials) {
                int have = ColonyStorage.count(server, colony.colonyId(), material);
                if (have < material.count()) {
                    needs.add(need(material, material.count(), have, reason, rates, priority, priorityTag));
                }
            }
        }

        // 1b. What a colony's own design waits for before it is begun (since 2.0.0).
        for (ItemTarget material : Construction.awaitingDesign(server, colony.colonyId())) {
            int have = ColonyStorage.count(server, colony.colonyId(), material);
            if (have < material.count() && needs.stream().noneMatch(need -> need.target().item()
                    .equals(material.item()))) {
                needs.add(need(material, material.count(), have, Reason.CONSTRUCTION, rates, priority, priorityTag));
            }
        }

        // 2. Food.
        long demand = FoodSupply.demandPerCycle(colony) * FOOD_BUFFER_CYCLES;
        if (demand > 0 && colony.foodStock() + (long) FoodSupply.storedFood(server, colony.colonyId()) < demand) {
            ItemTarget food = new ItemTarget(Optional.empty(), Optional.of(FoodSupply.FOOD.location()), 1);
            needs.add(new Need(food, "#" + FoodSupply.FOOD.location(), "need.nerocolonies.food",
                    (int) Math.min(Integer.MAX_VALUE, demand),
                    (int) Math.min(Integer.MAX_VALUE,
                            (long) colony.foodStock() + FoodSupply.storedFood(server, colony.colonyId())),
                    Reason.FOOD, -1,
                    FoodSupply.FOOD.location().equals(priorityTag)));
        }

        // 3. Tools.
        Map<Identifier, Integer> lacking = new HashMap<>();
        for (ColonistEntity neran : Population.colonistsOf(level, colony)) {
            ProfessionDefinition trade = neran.profession();
            if (trade != null && trade.toolItem() != null && !neran.hasTool()) {
                lacking.merge(BuiltInRegistries.ITEM.getKey(trade.toolItem()), 1, Integer::sum);
            }
        }
        lacking.forEach((tool, count) -> {
            ItemTarget target = new ItemTarget(Optional.of(tool), Optional.empty(), count);
            int have = ColonyStorage.count(server, colony.colonyId(), target);
            if (have < count) {
                needs.add(need(target, count, have, Reason.TOOLS, rates, priority, priorityTag));
            }
        });

        // 4. Repairs (since 1.0.0): what the repair queue is short of. No morale effect.
        for (ColonyRepairs.Shortfall shortfall : ColonyRepairs.shortfalls(colony.colonyId())) {
            ItemTarget target = shortfall.target();
            int have = ColonyStorage.count(server, colony.colonyId(), target);
            if (have < shortfall.needed()) {
                needs.add(need(target, shortfall.needed(), have, Reason.REPAIR, rates, priority, priorityTag));
            }
        }

        // 5. The next wonder phase's bill (since 1.0.0), while it waits for all of it. No morale effect.
        Blueprint wonderPhase = Construction.awaitingWonderPhase(server, colony, stage);
        if (wonderPhase != null) {
            for (ItemTarget material : wonderPhase.materials()) {
                int have = ColonyStorage.count(server, colony.colonyId(), material);
                if (have < material.count()) {
                    needs.add(need(material, material.count(), have, Reason.WONDER, rates, priority, priorityTag));
                }
            }
        }

        // 6. Tended machines (since 1.0.0): what storage cannot spare above its reserve. No morale effect.
        for (MachineTending.Shortfall shortfall : MachineTending.shortfalls(level, colony)) {
            needs.add(need(shortfall.target(), shortfall.needed(), shortfall.have(), Reason.MACHINES, rates, priority,
                    priorityTag));
        }

        // 7. Resource crops (since 1.0.0): seed when storage holds none and none is growing. No morale effect.
        for (ColonyCrops.Shortfall shortfall : ColonyCrops.shortfalls(level, colony)) {
            needs.add(need(shortfall.target(), shortfall.needed(), shortfall.have(), Reason.CROPS, rates, priority,
                    priorityTag));
        }

        // 8. Parts for orders (since 2.0.0). No morale effect.
        for (za.co.neroland.nerocolonies.colony.orders.OrderCycle.Shortfall shortfall
                : za.co.neroland.nerocolonies.colony.orders.OrderCycle.shortfalls(level, colony)) {
            needs.add(need(shortfall.target(), shortfall.needed(), shortfall.have(), Reason.ORDERS, rates, priority,
                    priorityTag));
        }

        // 9. What a building's job lacks (since 2.0.0). No morale effect.
        for (za.co.neroland.nerocolonies.colony.duty.Duties.Shortfall lack : za.co.neroland.nerocolonies.colony.duty.Duties.shortfalls(level, colony)) {
            needs.add(need(lack.target(), lack.needed(), lack.have(), Reason.JOBS, rates, priority, priorityTag));
        }

        // 10. What the Deep Mine lacks (since 2.0.0). No morale effect.
        for (za.co.neroland.nerocolonies.colony.mine.MineCycle.Shortfall lack
                : za.co.neroland.nerocolonies.colony.mine.MineCycle.shortfalls(level, colony)) {
            needs.add(need(lack.target(), lack.needed(), lack.have(), Reason.MINE, rates, priority, priorityTag));
        }

        needs.sort(ORDER);
        return needs;
    }

    /**
     * Priority first, then by reason (storage, starter, construction, food, tools, repair, wonder, machines, crops,
     * orders, jobs, mine),
     * then by most missing.
     */
    static final Comparator<Need> ORDER = Comparator
            .comparing((Need n) -> !n.priority())
            .thenComparing(Need::reason)
            .thenComparing(Comparator.comparingInt(Need::missing).reversed())
            .thenComparing(Need::label);

    private static Need need(ItemTarget target, int needed, int have, Reason reason,
            Map<Identifier, Double> rates, @Nullable Identifier priority, @Nullable Identifier priorityTag) {
        double rate = rateFor(target, rates);
        boolean prioritised = (priority != null && target.item().map(priority::equals).orElse(false))
                || (priorityTag != null && target.tag().map(priorityTag::equals).orElse(false));
        int eta = reason == Reason.STARTER ? -1
                : etaMinutes(needed - have, rate, NeroColoniesConfig.colonyTickInterval());
        return new Need(target, target.label(), nameKey(target), needed, have, reason, eta, prioritised);
    }

    /** Translation key for a target: the item's own description, or a generic tag line. */
    private static String nameKey(ItemTarget target) {
        if (target.item().isPresent() && BuiltInRegistries.ITEM.containsKey(target.item().get())) {
            return BuiltInRegistries.ITEM.getValue(target.item().get()).getDescriptionId();
        }
        return target.tag().map(tag -> "tag.item." + tag.getNamespace() + "." + tag.getPath().replace('/', '.'))
                .orElse("need.nerocolonies.unknown");
    }

    /**
     * Minutes for gatherers producing {@code ratePerCycle} items a cycle to gather {@code missing}
     * items, or -1 when nothing is gathering it. Pure; unit-tested.
     */
    public static int etaMinutes(int missing, double ratePerCycle, int cycleTicks) {
        if (missing <= 0) {
            return 0;
        }
        if (ratePerCycle <= 0.0D) {
            return -1;
        }
        double ticks = Math.ceil(missing / ratePerCycle) * Math.max(1, cycleTicks);
        return (int) Math.max(1L, Math.min(Math.round(ticks / TICKS_PER_MINUTE), Integer.MAX_VALUE));
    }

    /** Items gathered per colony cycle by the colony's tradespeople, by item id. */
    private static Map<Identifier, Double> gatherRates(ServerLevel level, Colony colony,
            @Nullable Identifier priority, @Nullable Identifier priorityTag) {
        Map<Identifier, Double> rates = new HashMap<>();
        double morale = Morale.outputMultiplier(colony);
        for (ColonistEntity neran : Population.colonistsOf(level, colony)) {
            ProfessionDefinition trade = neran.profession();
            if (trade == null || neran.isChildNeran()) {
                continue;
            }
            // Half the day is night, so the average rate is half the daytime rate.
            double chance = trade.outputChance() * morale * (neran.hasTool() ? 1.0D : 0.5D) * 0.5D;
            if (boosted(trade, priority, priorityTag)) {
                chance *= PRIORITY_BOOST;
            }
            for (ItemAmount output : trade.outputs()) {
                rates.merge(output.item(), chance * output.count(), Double::sum);
            }
        }
        return rates;
    }

    /**
     * Whether a trade works faster because of the colony's priority: it gathers the prioritised item,
     * or something in the prioritised tag.
     */
    public static boolean boosted(ProfessionDefinition trade, @Nullable Identifier priority,
            @Nullable Identifier priorityTag) {
        if (priority != null && gathers(trade, priority)) {
            return true;
        }
        if (priorityTag == null) {
            return false;
        }
        ItemTarget tagged = new ItemTarget(Optional.empty(), Optional.of(priorityTag), 1);
        for (ItemAmount output : trade.outputs()) {
            if (BuiltInRegistries.ITEM.containsKey(output.item()) && tagged.matches(output.toStack())) {
                return true;
            }
        }
        return false;
    }

    /** Whether a trade's outputs include an item. */
    public static boolean gathers(ProfessionDefinition trade, Identifier item) {
        for (ItemAmount output : trade.outputs()) {
            if (output.item().equals(item)) {
                return true;
            }
        }
        return false;
    }

    private static double rateFor(ItemTarget target, Map<Identifier, Double> rates) {
        double rate = 0.0D;
        for (Map.Entry<Identifier, Double> entry : rates.entrySet()) {
            if (!BuiltInRegistries.ITEM.containsKey(entry.getKey())) {
                continue;
            }
            if (target.matches(new ItemStack(BuiltInRegistries.ITEM.getValue(entry.getKey())))) {
                rate += entry.getValue();
            }
        }
        return rate;
    }

    // --- whole-build estimates --------------------------------------------------

    /** Minutes until the current building is finished: alone, and if supplied now. -1 = not alone. */
    public record BuildEta(int soloMinutes, int helpMinutes) {
        public static final BuildEta NONE = new BuildEta(0, 0);
    }

    /** The two estimates for the building under way (or the next Starter Works). */
    public static BuildEta buildEta(ServerLevel level, Colony colony, List<Need> needs) {
        MinecraftServer server = level.getServer();
        ColonyConstruction.Plan plan = ColonyConstruction.get(server).peek(colony.colonyId());
        Blueprint building = Construction.activeBlueprint(server, colony.colonyId());
        ColonyStage stage = ColonyProgress.stage(server, colony);
        int remaining;
        boolean supplied = false;
        if (building != null && plan != null) {
            remaining = Math.max(0, plan.total() - plan.cursor());
            supplied = Construction.isSupplied(server, colony.colonyId());
        } else if (stage == ColonyStage.FOUNDING) {
            List<Blueprint> missing = ColonyProgress.missingStarterWorks(server, colony);
            if (missing.isEmpty()) {
                return BuildEta.NONE;
            }
            building = missing.get(0);
            remaining = building.blockCount();
        } else {
            return BuildEta.NONE;
        }
        int cycle = NeroColoniesConfig.colonyTickInterval();
        double rate = NeroColoniesConfig.constructionBlocksPerCycle() * Growth.buildMultiplierFor(
                colony.population(), plan == null ? 0 : plan.totalBuilt());
        int help = etaMinutes(remaining, rate, cycle);
        if (supplied) {
            return new BuildEta(help, help);
        }
        // Alone: either gather every material and then build at full speed, or (when scrap is
        // allowed) fabricate at the unsupplied rate — whichever is sooner.
        int gather = 0;
        for (Need need : needs) {
            if (need.reason() == Reason.STARTER || need.reason() == Reason.CONSTRUCTION) {
                gather = need.etaSoloMinutes() < 0 || gather < 0 ? -1 : Math.max(gather, need.etaSoloMinutes());
            }
        }
        int viaGather = gather < 0 || help < 0 ? -1 : gather + help;
        boolean scrap = !Construction.supplyOnly(building, stage); // never for Starter Works or mod buildings
        int viaScrap = scrap ? etaMinutes(remaining,
                rate * NeroColoniesConfig.CONSTRUCTION_UNSUPPLIED_FACTOR.get(), cycle) : -1;
        int solo = viaGather < 0 ? viaScrap : (viaScrap < 0 ? viaGather : Math.min(viaGather, viaScrap));
        return new BuildEta(solo, help);
    }

    // --- contributions ------------------------------------------------------------

    /**
     * Takes from {@code stack} whatever the needs list still wants of it and puts it in colony
     * storage. Returns how many items were accepted (the stack is shrunk by that much).
     */
    public static int contribute(ServerLevel level, Colony colony, ItemStack stack) {
        if (stack.isEmpty() || !ColonyStorageBlocks.get(level.getServer()).hasStorage(colony.colonyId())) {
            return 0;
        }
        int wanted = 0;
        for (Need need : derive(level, colony)) {
            if (need.reason() != Reason.STORAGE && need.target().matches(stack)) {
                wanted += need.missing();
            }
        }
        if (wanted <= 0) {
            return 0;
        }
        int offer = Math.min(wanted, stack.getCount());
        ItemStack give = stack.copyWithCount(offer);
        int left = ColonyStorage.insert(level.getServer(), colony.colonyId(), give,
                ColonyStorage.usableSlots(level, colony));
        int accepted = offer - left;
        stack.shrink(accepted);
        return accepted;
    }

    /**
     * What one "Give needed items" press did.
     *
     * @param accepted    items taken from the player and put in colony storage
     * @param storageFull whether the hand-over stopped because colony storage had no room left
     * @param noStorage   whether nothing was taken because the colony has no depot or crate yet
     */
    public record Delivery(int accepted, boolean storageFull, boolean noStorage) {

        public Delivery(int accepted, boolean storageFull) {
            this(accepted, storageFull, false);
        }
    }

    /**
     * Takes from the first {@code slots} slots of {@code inventory} everything the needs list still
     * wants and puts it in colony storage — each need only as far as it is short, so a player who
     * walks up with nine stacks of planks hands over fifty-two and keeps the rest.
     *
     * <p>The list is derived once and each need is ticked off as it is filled, rather than derived
     * again for every stack. Food is taken too: the colony eats from storage as well as from the
     * beacon's food supply slots.
     */
    public static Delivery contributeAll(ServerLevel level, Colony colony,
            net.minecraft.world.Container inventory, int slots) {
        if (!ColonyStorageBlocks.get(level.getServer()).hasStorage(colony.colonyId())
                && !ColonyLife.isSandbox(level.getServer(), colony.colonyId())) {
            // What is handed over goes into the colony's depots and crates; with none, there is
            // nowhere to put it.
            return new Delivery(0, false, true);
        }
        List<Need> needs = derive(level, colony);
        int[] missing = new int[needs.size()];
        boolean anything = false;
        for (int i = 0; i < missing.length; i++) {
            Need need = needs.get(i);
            missing[i] = need.reason() == Reason.STORAGE ? 0 : need.missing();
            anything |= missing[i] > 0;
        }
        if (!anything) {
            return new Delivery(0, false);
        }
        int usable = ColonyStorage.usableSlots(level, colony);
        int accepted = 0;
        int limit = Math.min(slots, inventory.getContainerSize());
        for (int slot = 0; slot < limit; slot++) {
            ItemStack stack = inventory.getItem(slot);
            for (int i = 0; i < missing.length && !stack.isEmpty(); i++) {
                if (missing[i] <= 0 || !needs.get(i).target().matches(stack)) {
                    continue;
                }
                int offer = Math.min(missing[i], stack.getCount());
                int left = ColonyStorage.insert(level.getServer(), colony.colonyId(),
                        stack.copyWithCount(offer), usable);
                int taken = offer - left;
                if (taken > 0) {
                    stack.shrink(taken);
                    missing[i] -= taken;
                    accepted += taken;
                }
                if (left > 0) {
                    inventory.setChanged();
                    return new Delivery(accepted, true);
                }
            }
        }
        if (accepted > 0) {
            inventory.setChanged();
        }
        return new Delivery(accepted, false);
    }
}
