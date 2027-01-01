package za.co.neroland.nerocolonies.colony;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.UnaryOperator;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.machines.MachineRules;
import za.co.neroland.nerocolonies.colony.machines.TaggedMachine;
import za.co.neroland.nerocolonies.colony.machines.TaggedMachines;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.Blueprint;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.content.ItemTarget;
import za.co.neroland.nerocolonies.content.TendingDefinition;
import za.co.neroland.nerocolonies.content.TendingRules;

/**
 * <b>Machine tending</b>, the world side (since 1.0.0): which cells of a colony's finished buildings are tended
 * machines, the guard every access goes through, the item moves, the shared per-machine budget and the colony
 * cycle's fallback. The rules and the arithmetic are in {@link TendingRules}.
 *
 * <h2>What tending may touch</h2>
 *
 * <p>Only a cell the finished building's own blueprint placed with the rule's block, in a building of this colony,
 * in the colony's dimension, in a loaded chunk, inside the claim, still that block, and whose block entity is a
 * vanilla {@link Container}. All of it is checked again on every access ({@link #resolve}). Items go in and come
 * out only through the faces the machine offers: a {@link WorldlyContainer}'s {@code getSlotsForFace},
 * {@code canPlaceItemThroughFace} and {@code canTakeItemThroughFace}, and every container's
 * {@code canPlaceItem}. Tending never opens a menu, never breaks, replaces or rotates the machine, never loads a
 * chunk, and never touches a block a player placed.
 *
 * <h2>Goods only move</h2>
 *
 * <p>Items taken from storage are exactly what storage lost; what the machine will not take goes back to storage;
 * an output that storage cannot hold goes back into the slot it came from (and, if somehow that slot is taken,
 * drops at the machine). Nothing is voided or duplicated.
 *
 * <h2>Memory</h2>
 *
 * <p>The only state is session memory per machine: when an Engineer last tended it, which cycle the fallback last
 * served it, and how many items moved this cycle. It is never saved, holds nothing player-shaped, and is cleared
 * when the colony is forgotten and when the server stops.
 */
public final class MachineTending {

    /**
     * One tended machine: where it is and its rule.
     *
     * @param tagged    whether a player built it and put a Machine Tag on it (since 1.14.0), rather than a
     *                  building of the colony
     * @param takesOut  whether products are taken out of it
     */
    public record Machine(BlockPos pos, TendingDefinition.Machine rule, boolean tagged, boolean takesOut) {
    }

    /** One line of the needs list a machine adds: storage is at its reserve and the machine wants more. */
    public record Shortfall(ItemTarget target, int needed, int have) {
    }

    private record Key(UUID colony, long pos) {
    }

    private static final class Slot {
        long lastNeran = WorkAccounting.NEVER;
        long fallbackCycle = Long.MIN_VALUE;
        long movedCycle = Long.MIN_VALUE;
        int moved;
    }

    private record Cached(List<ColonyBuildings.Placed> source, List<TaggedMachine> tags, List<Machine> machines) {
    }

    private static final Map<Key, Slot> MEMORY = new HashMap<>();
    private static final Map<UUID, Cached> MACHINES = new HashMap<>();

    private static final Direction[] UP = {Direction.UP};
    private static final Direction[] DOWN = {Direction.DOWN};
    private static final Direction[] SIDE = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private static final Direction[] ANY = {Direction.UP, Direction.NORTH, Direction.EAST, Direction.SOUTH,
            Direction.WEST, Direction.DOWN};

    private MachineTending() {
    }

    // --- finding machines ----------------------------------------------------------------

    /**
     * Every tended machine of the colony: those of its finished buildings, then those a player tagged (since
     * 1.14.0). Cached with the building list and the list of tags.
     */
    public static List<Machine> machinesOf(ServerLevel level, Colony colony) {
        List<TaggedMachine> tags = TaggedMachines.active(level.getServer(), colony.colonyId());
        if (!ColonyDefinitions.anyTending() && tags.isEmpty()) {
            return List.of();
        }
        List<ColonyBuildings.Placed> placed = ColonyBuildings.placed(level, colony);
        Cached cached = MACHINES.get(colony.colonyId());
        if (cached != null && cached.source() == placed && cached.tags() == tags) {
            return cached.machines();
        }
        List<Machine> out = new ArrayList<>();
        java.util.Set<BlockPos> seen = new java.util.HashSet<>();
        for (ColonyBuildings.Placed building : placed) {
            ColonyConstruction.Structure structure = building.structure();
            TendingDefinition file = ColonyDefinitions.tendingFor(structure.blueprint()).orElse(null);
            if (file == null) {
                continue;
            }
            Blueprint look = building.blueprint();
            for (TendingDefinition.Machine rule : file.machines()) {
                if (!rule.tended()) {
                    continue; // a power source only (1.0.0): ColonyPower draws from it, nothing tends it
                }
                for (BlockPos cell : look.cellsOf(rule.block())) {
                    BlockPos pos = structure.origin().offset(look.rotate(cell, structure.rotation()));
                    seen.add(pos);
                    out.add(new Machine(pos, rule, false, true));
                }
            }
        }
        for (TaggedMachine tag : tags) {
            if (tag.tended() && !seen.contains(tag.pos())) {
                out.add(new Machine(tag.pos(), tag.rule(), true, tag.output()));
            }
        }
        List<Machine> frozen = List.copyOf(out);
        MACHINES.put(colony.colonyId(), new Cached(placed, tags, frozen));
        return frozen;
    }

    /** The tended machine of this colony at {@code pos}, or null when there is none (any more). */
    @Nullable
    public static Machine machineAt(ServerLevel level, Colony colony, BlockPos pos) {
        for (Machine machine : machinesOf(level, colony)) {
            if (machine.pos().equals(pos)) {
                return machine;
            }
        }
        return null;
    }

    /**
     * The guard: the machine's inventory when every check passes, else null. Never loads a chunk: the loaded
     * check comes before anything reads the block.
     */
    @Nullable
    public static Container resolve(ServerLevel level, Colony colony, Machine machine) {
        boolean owned = machineAt(level, colony, machine.pos()) != null;
        boolean sameDimension = level.dimension().equals(colony.dimension());
        boolean loaded = owned && sameDimension && level.isLoaded(machine.pos());
        boolean inClaim = loaded && colony.contains(machine.pos());
        boolean expected = false;
        boolean inventory = false;
        Container container = null;
        if (inClaim) {
            BlockState state = level.getBlockState(machine.pos());
            expected = machine.rule().block().equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
            if (expected) {
                BlockEntity entity = level.getBlockEntity(machine.pos());
                if (entity instanceof Container found && !entity.isRemoved()) {
                    container = found;
                    inventory = true;
                }
            }
        }
        return TendingRules.access(owned, sameDimension, loaded, inClaim, expected, inventory)
                == TendingRules.Access.OK ? container : null;
    }

    // --- accounting ----------------------------------------------------------------------

    private static Slot slot(UUID colonyId, BlockPos pos) {
        return MEMORY.computeIfAbsent(new Key(colonyId, pos.asLong()), k -> new Slot());
    }

    private static long cycle(long gameTime) {
        return TendingRules.cycleOf(gameTime, NeroColoniesConfig.colonyTickInterval());
    }

    /** The machine's budget left this colony cycle. */
    public static int budgetLeft(UUID colonyId, Machine machine, long gameTime) {
        Slot slot = slot(colonyId, machine.pos());
        return TendingRules.budgetLeft(machine.rule().budget(), slot.movedCycle, slot.moved, cycle(gameTime));
    }

    /** Counts items moved in or out of a machine against its budget this cycle. */
    public static void spend(UUID colonyId, Machine machine, long gameTime, int items) {
        if (items <= 0) {
            return;
        }
        Slot slot = slot(colonyId, machine.pos());
        long now = cycle(gameTime);
        if (slot.movedCycle != now) {
            slot.movedCycle = now;
            slot.moved = 0;
        }
        slot.moved += items;
    }

    /** Records that an Engineer is tending a machine (from the moment it sets off with the inputs). */
    public static void markNeran(UUID colonyId, Machine machine, long gameTime) {
        slot(colonyId, machine.pos()).lastNeran = gameTime;
    }

    /** Whether an Engineer may serve the machine now: the fallback has not served it this cycle. */
    public static boolean engineerMay(UUID colonyId, Machine machine, long gameTime) {
        return TendingRules.engineerMay(slot(colonyId, machine.pos()).fallbackCycle, cycle(gameTime));
    }

    // --- moving items --------------------------------------------------------------------

    private static Direction[] directions(String face) {
        String normal = TendingRules.face(face);
        if (TendingRules.DOWN.equals(normal)) {
            return DOWN;
        }
        if (TendingRules.SIDE.equals(normal)) {
            return SIDE;
        }
        if (TendingRules.ANY.equals(normal)) {
            return ANY;
        }
        return UP;
    }

    private static int[] slotsFor(Container container, Direction direction) {
        if (container instanceof WorldlyContainer worldly) {
            return worldly.getSlotsForFace(direction);
        }
        int[] all = new int[container.getContainerSize()];
        for (int i = 0; i < all.length; i++) {
            all[i] = i;
        }
        return all;
    }

    private static boolean mayPlace(Container container, int slot, ItemStack stack, Direction direction) {
        if (slot < 0 || slot >= container.getContainerSize() || !container.canPlaceItem(slot, stack)) {
            return false;
        }
        return !(container instanceof WorldlyContainer worldly) || worldly.canPlaceItemThroughFace(slot, stack,
                direction);
    }

    private static boolean mayTake(Container container, int slot, ItemStack stack, Direction direction) {
        if (slot < 0 || slot >= container.getContainerSize()) {
            return false;
        }
        return !(container instanceof WorldlyContainer worldly) || worldly.canTakeItemThroughFace(slot, stack,
                direction);
    }

    /** How many items {@code target} selects sit in the slots reachable through a face. */
    public static int countIn(Container container, ItemTarget target, String face) {
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        int count = 0;
        for (Direction direction : directions(face)) {
            for (int slot : slotsFor(container, direction)) {
                if (slot >= 0 && slot < container.getContainerSize() && seen.add(slot)) {
                    ItemStack stack = container.getItem(slot);
                    if (target.matches(stack)) {
                        count += stack.getCount();
                    }
                }
            }
        }
        return count;
    }

    /** How many of {@code stack}'s kind the machine would take through a face right now. */
    public static int roomFor(Container container, ItemStack stack, String face) {
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        int room = 0;
        for (Direction direction : directions(face)) {
            for (int slot : slotsFor(container, direction)) {
                if (!seen.add(slot) || !mayPlace(container, slot, stack, direction)) {
                    continue;
                }
                ItemStack existing = container.getItem(slot);
                int max = Math.min(stack.getMaxStackSize(), container.getMaxStackSize());
                if (existing.isEmpty()) {
                    room += max;
                } else if (ItemStack.isSameItemSameComponents(existing, stack)) {
                    room += Math.max(0, max - existing.getCount());
                }
            }
        }
        return room;
    }

    /**
     * Puts a stack into the machine through a face, topping up partial stacks first.
     *
     * @return what did not go in
     */
    public static ItemStack insert(Container container, ItemStack stack, String face) {
        ItemStack rest = stack.copy();
        for (Direction direction : directions(face)) {
            int[] slots = slotsFor(container, direction);
            for (int slot : slots) {
                if (rest.isEmpty()) {
                    break;
                }
                if (!mayPlace(container, slot, rest, direction)) {
                    continue;
                }
                ItemStack existing = container.getItem(slot);
                if (existing.isEmpty() || !ItemStack.isSameItemSameComponents(existing, rest)) {
                    continue;
                }
                int room = Math.min(existing.getMaxStackSize(), container.getMaxStackSize()) - existing.getCount();
                if (room > 0) {
                    int moved = Math.min(room, rest.getCount());
                    existing.grow(moved);
                    rest.shrink(moved);
                }
            }
            for (int slot : slots) {
                if (rest.isEmpty()) {
                    break;
                }
                if (!mayPlace(container, slot, rest, direction) || !container.getItem(slot).isEmpty()) {
                    continue;
                }
                int moved = Math.min(Math.min(rest.getMaxStackSize(), container.getMaxStackSize()), rest.getCount());
                container.setItem(slot, rest.copyWithCount(moved));
                rest.shrink(moved);
            }
        }
        if (rest.getCount() != stack.getCount()) {
            container.setChanged();
        }
        return rest;
    }

    /** Whether a stack in the machine is one of the rule's stocked items (an input or fuel). */
    public static boolean stocked(TendingDefinition.Machine rule, ItemStack stack) {
        for (TendingDefinition.Stock stock : rule.stocked()) {
            if (stock.target().matches(stack)) {
                return true;
            }
        }
        return false;
    }

    /** Whether a stack in the machine is an output of the rule. */
    public static boolean output(TendingDefinition.Machine rule, ItemStack stack) {
        boolean listed = false;
        for (ItemTarget target : rule.outputs()) {
            if (target.matches(stack)) {
                listed = true;
                break;
            }
        }
        return TendingRules.isOutput(!rule.outputs().isEmpty(), listed, stocked(rule, stack));
    }

    /** Whether the stack in one slot of the machine is something to take out. */
    private static boolean output(Machine machine, Container container, int slot, ItemStack stack) {
        if (!machine.takesOut()) {
            return false;
        }
        if (!machine.tagged()) {
            return output(machine.rule(), stack);
        }
        boolean input = false;
        for (TendingDefinition.Stock stock : machine.rule().inputs()) {
            input |= stock.target().matches(stack);
        }
        boolean fuel = false;
        for (TendingDefinition.Stock stock : machine.rule().fuel()) {
            fuel |= stock.target().matches(stack);
        }
        return MachineRules.product(input, fuel, container.canPlaceItem(slot, stack));
    }

    /**
     * What to take from storage for a stocked line. A tag line that already has some of one kind in the machine
     * asks for more of that kind, because a slot holds one kind only; otherwise anything the line names.
     */
    public static ItemTarget wanted(Container container, ItemTarget target, String face) {
        if (target.item().isPresent()) {
            return target;
        }
        for (Direction direction : directions(face)) {
            for (int slot : slotsFor(container, direction)) {
                if (slot < 0 || slot >= container.getContainerSize()) {
                    continue;
                }
                ItemStack stack = container.getItem(slot);
                if (target.matches(stack) && stack.getCount() < stack.getMaxStackSize()
                        && mayPlace(container, slot, stack, direction)) {
                    return new ItemTarget(Optional.of(BuiltInRegistries.ITEM.getKey(stack.getItem())),
                            Optional.empty(), 1);
                }
            }
        }
        return target;
    }

    /** Whether the machine has an output it would give up through its output face. */
    public static boolean hasOutput(Container container, Machine machine) {
        return !firstOutput(container, machine).isEmpty();
    }

    /** The first stack {@link #extract} would take out, or an empty one. Still the machine's own: never change it. */
    public static ItemStack firstOutput(Container container, Machine machine) {
        for (Direction direction : directions(machine.rule().outputFaceOrDefault())) {
            for (int slot : slotsFor(container, direction)) {
                if (slot < 0 || slot >= container.getContainerSize()) {
                    continue;
                }
                ItemStack stack = container.getItem(slot);
                if (!stack.isEmpty() && output(machine, container, slot, stack) && mayTake(container, slot, stack, direction)) {
                    return stack;
                }
            }
        }
        return ItemStack.EMPTY;
    }

    /**
     * Takes outputs out of the machine through its output face, up to {@code max} items, handing each stack to
     * {@code sink}, which returns what it could not keep; that goes straight back into the slot it came from.
     *
     * @return items taken out and kept by the sink
     */
    public static int extract(ServerLevel level, Container container, Machine machine, int max,
            UnaryOperator<ItemStack> sink) {
        int left = max;
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        for (Direction direction : directions(machine.rule().outputFaceOrDefault())) {
            for (int slot : slotsFor(container, direction)) {
                if (left <= 0) {
                    break;
                }
                if (slot < 0 || slot >= container.getContainerSize() || !seen.add(slot)) {
                    continue;
                }
                ItemStack stack = container.getItem(slot);
                if (stack.isEmpty() || !output(machine, container, slot, stack)
                        || !mayTake(container, slot, stack, direction)) {
                    continue;
                }
                int take = Math.min(left, stack.getCount());
                ItemStack removed = container.removeItem(slot, take);
                if (removed.isEmpty()) {
                    continue;
                }
                ItemStack back = sink.apply(removed.copy());
                int kept = removed.getCount() - (back == null ? 0 : back.getCount());
                if (back != null && !back.isEmpty()) {
                    putBack(level, container, slot, back, machine.pos());
                }
                left -= kept;
            }
        }
        if (left != max) {
            container.setChanged();
        }
        return max - left;
    }

    /** Returns a stack to the slot it was taken from; never voided (a taken slot drops it at the machine). */
    private static void putBack(ServerLevel level, Container container, int slot, ItemStack stack, BlockPos at) {
        ItemStack current = container.getItem(slot);
        if (current.isEmpty()) {
            container.setItem(slot, stack);
        } else if (ItemStack.isSameItemSameComponents(current, stack)
                && current.getCount() + stack.getCount() <= current.getMaxStackSize()) {
            current.grow(stack.getCount());
        } else {
            Block.popResource(level, at, stack);
        }
    }

    // --- the colony cycle's fallback -----------------------------------------------------

    /**
     * The colony cycle's half of tending: every tended machine no Engineer has tended within
     * {@link WorkAccounting#WINDOW_CYCLES} cycles gets the same moves directly, against the same budget. Machines
     * in unloaded chunks are skipped, never loaded. Never in the gallery sandbox.
     */
    public static void tick(ServerLevel level, Colony colony) {
        MinecraftServer server = level.getServer();
        if (ColonyLife.isSandbox(server, colony.colonyId())) {
            return;
        }
        List<Machine> machines = machinesOf(level, colony);
        if (machines.isEmpty()) {
            return;
        }
        long now = level.getGameTime();
        long window = WorkAccounting.window(NeroColoniesConfig.colonyTickInterval());
        int usable = ColonyStorage.usableSlots(level, colony);
        for (Machine machine : machines) {
            if (!level.isLoaded(machine.pos())) {
                continue;
            }
            Slot slot = slot(colony.colonyId(), machine.pos());
            if (!TendingRules.fallbackDue(slot.lastNeran, now, window)) {
                continue;
            }
            Container container = resolve(level, colony, machine);
            if (container == null) {
                continue;
            }
            int moved = 0;
            for (TendingDefinition.Stock stock : machine.rule().stocked()) {
                int budget = budgetLeft(colony.colonyId(), machine, now);
                if (budget <= 0) {
                    break;
                }
                int put = stockOne(level, colony, container, machine, stock, budget, usable);
                spend(colony.colonyId(), machine, now, put);
                moved += put;
            }
            int budget = budgetLeft(colony.colonyId(), machine, now);
            if (budget > 0) {
                int out = extract(level, container, machine, budget,
                        stack -> {
                            int left = ColonyStorage.insert(server, colony.colonyId(), stack, usable);
                            return left <= 0 ? ItemStack.EMPTY : stack.copyWithCount(left);
                        });
                spend(colony.colonyId(), machine, now, out);
                moved += out;
            }
            if (moved > 0) {
                slot.fallbackCycle = cycle(now);
            }
        }
    }

    /** Tops one stocked line up straight from storage; what the machine refuses goes back. Returns items put in. */
    private static int stockOne(ServerLevel level, Colony colony, Container container, Machine machine,
            TendingDefinition.Stock stock, int budget, int usable) {
        MinecraftServer server = level.getServer();
        String face = machine.rule().faceOf(stock);
        int stored = ColonyStorage.count(server, colony.colonyId(), stock.target());
        int inMachine = countIn(container, stock.target(), face);
        int want = TendingRules.toInsert(inMachine, stock.keep(), stored, stock.reserve(), budget, Integer.MAX_VALUE);
        if (want <= 0) {
            return 0;
        }
        ItemStack taken = ColonyStorage.take(server, colony.colonyId(), wanted(container, stock.target(), face), want);
        if (taken.isEmpty()) {
            return 0;
        }
        int room = roomFor(container, taken, face);
        ItemStack rest = room <= 0 ? taken : insert(container, taken, face);
        if (!rest.isEmpty()) {
            int left = ColonyStorage.insert(server, colony.colonyId(), rest, usable);
            if (left > 0) {
                Block.popResource(level, machine.pos(), rest.copyWithCount(left));
            }
        }
        return taken.getCount() - rest.getCount();
    }

    // --- needs ---------------------------------------------------------------------------

    /**
     * What the colony's machines are short of because storage is at its reserve, one line per item or tag,
     * summed over the machines. Reads only machines in loaded chunks.
     */
    public static List<Shortfall> shortfalls(ServerLevel level, Colony colony) {
        List<Machine> machines = machinesOf(level, colony);
        if (machines.isEmpty()) {
            return List.of();
        }
        MinecraftServer server = level.getServer();
        Map<String, ItemTarget> targets = new LinkedHashMap<>();
        Map<String, Integer> wanted = new HashMap<>();
        Map<String, Integer> reserves = new HashMap<>();
        for (Machine machine : machines) {
            Container container = resolve(level, colony, machine);
            if (container == null) {
                continue;
            }
            for (TendingDefinition.Stock stock : machine.rule().stocked()) {
                int inMachine = countIn(container, stock.target(), machine.rule().faceOf(stock));
                int stored = ColonyStorage.count(server, colony.colonyId(), stock.target());
                if (TendingRules.shortfall(inMachine, stock.keep(), stored, stock.reserve()) <= 0) {
                    continue;
                }
                // A line the machine has no room for now (a one-slot machine busy with another input) is not
                // asked for. Only an item line can be tried; a tag line is always asked for.
                if (inMachine == 0 && stock.target().item().isPresent() && roomFor(container,
                        new ItemStack(BuiltInRegistries.ITEM.getValue(stock.target().item().get())),
                        machine.rule().faceOf(stock)) <= 0) {
                    continue;
                }
                String label = stock.target().label();
                targets.putIfAbsent(label, new ItemTarget(stock.target().item(), stock.target().tag(), 1));
                wanted.merge(label, Math.max(0, stock.keep() - inMachine), Integer::sum);
                reserves.merge(label, stock.reserve(), Math::max);
            }
        }
        List<Shortfall> out = new ArrayList<>();
        for (Map.Entry<String, ItemTarget> entry : targets.entrySet()) {
            String label = entry.getKey();
            int needed = reserves.getOrDefault(label, 0) + wanted.getOrDefault(label, 0);
            int have = ColonyStorage.count(server, colony.colonyId(), entry.getValue());
            if (have < needed) {
                out.add(new Shortfall(entry.getValue(), needed, have));
            }
        }
        return out;
    }

    // --- lifecycle -----------------------------------------------------------------------

    /** Forgets a colony's tending memory (the colony was dissolved or forgotten). */
    public static void forget(UUID colonyId) {
        MACHINES.remove(colonyId);
        MEMORY.keySet().removeIf(key -> key.colony().equals(colonyId));
    }

    /** Clears all tending memory. Called when the server stops. */
    public static void clearCaches() {
        MACHINES.clear();
        MEMORY.clear();
    }

    /** The machine a Neran may tend next, from {@code cursor}, or empty. Used by the Engineer. */
    public static Optional<Machine> next(ServerLevel level, Colony colony, int cursor) {
        List<Machine> machines = machinesOf(level, colony);
        if (machines.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(machines.get(Math.floorMod(cursor, machines.size())));
    }

    /** How many tended machines the colony has. */
    public static int count(ServerLevel level, Colony colony) {
        return machinesOf(level, colony).size();
    }
}
