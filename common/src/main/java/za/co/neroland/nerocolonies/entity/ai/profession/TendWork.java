package za.co.neroland.nerocolonies.entity.ai.profession;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.colony.MachineTending;
import za.co.neroland.nerocolonies.content.ProfessionDefinition;
import za.co.neroland.nerocolonies.content.TendingDefinition;
import za.co.neroland.nerocolonies.content.TendingRules;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.NeranStatus;

/**
 * The <b>Engineer</b> (since 1.0.0): keeps the colony's tended machines running ({@link MachineTending}).
 *
 * <p>One machine at a time, in turn: the Engineer takes exactly the inputs and fuel the machine is short of from
 * colony storage (only what storage holds above each line's reserve, never more than the machine's budget left
 * this cycle), walks them to the machine, puts them in through the faces the machine offers, takes out what the
 * machine made, and walks that to a Storage Crate or Colony Depot as goods on foot ({@link GoodsWork}). Whatever
 * the machine would not take goes back with the outputs. A machine that is gone, moved out of reach, or not
 * reached in time is given up and anything carried goes back to storage. When the work goal stops, the load is
 * stored directly. Goods only ever move.
 *
 * <p>Tending marks the machine as tended from the moment the Engineer sets off, so the colony cycle's fallback
 * leaves it alone; a machine the fallback served this cycle is left until the next.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> nothing player-shaped. Items and block positions in the colony's claim.
 */
final class TendWork {

    /** Most machines looked at in one call when none of them needs anything. */
    private static final int SCAN = 4;

    private TendWork() {
    }

    static boolean work(ServerLevel level, ColonistEntity neran, Colony colony, ProfessionDefinition profession,
            BlockPos anchor) {
        WorkMemory memory = neran.workMemory();
        long now = level.getGameTime();
        if (memory.tendMachine != null) {
            return visit(level, neran, colony, memory, now);
        }
        Boolean trip = GoodsWork.carryOn(level, neran, colony, true); // outputs and leftovers to a box
        if (trip != null) {
            return trip;
        }
        int machines = MachineTending.count(level, colony);
        for (int i = 0; i < Math.min(machines, SCAN); i++) {
            MachineTending.Machine machine = MachineTending.next(level, colony, memory.tendCursor++).orElse(null);
            if (machine != null && setOff(level, neran, colony, machine, now)) {
                return visit(level, neran, colony, memory, now);
            }
        }
        return WorkSupport.atPost(neran, anchor, profession.workRadius());
    }

    /**
     * Picks up what one machine is short of and sets off for it, if it needs anything (an input or fuel, or an
     * output to take out).
     */
    private static boolean setOff(ServerLevel level, ColonistEntity neran, Colony colony,
            MachineTending.Machine machine, long now) {
        if (!MachineTending.engineerMay(colony.colonyId(), machine, now)) {
            return false;
        }
        Container container = MachineTending.resolve(level, colony, machine);
        int budget = MachineTending.budgetLeft(colony.colonyId(), machine, now);
        if (container == null || budget <= 0) {
            return false;
        }
        MinecraftServer server = level.getServer();
        int planned = 0;
        for (TendingDefinition.Stock stock : machine.rule().stocked()) {
            int left = budget - planned;
            if (left <= 0) {
                break;
            }
            String face = machine.rule().faceOf(stock);
            int want = TendingRules.toInsert(MachineTending.countIn(container, stock.target(), face), stock.keep(),
                    ColonyStorage.count(server, colony.colonyId(), stock.target()), stock.reserve(), left,
                    Integer.MAX_VALUE);
            if (want <= 0) {
                continue;
            }
            ItemStack taken = ColonyStorage.take(server, colony.colonyId(),
                    MachineTending.wanted(container, stock.target(), face), want);
            if (taken.isEmpty()) {
                continue;
            }
            // Only what the machine has room for right now (a one-slot machine holding another input takes none
            // of this one): the rest goes straight back, so the Engineer never walks a load the machine refuses.
            int room = MachineTending.roomFor(container, taken, face);
            if (room < taken.getCount()) {
                WorkSupport.store(level, colony, taken.split(taken.getCount() - Math.max(0, room)),
                        neran.blockPosition());
                if (taken.isEmpty()) {
                    continue;
                }
            }
            ItemStack rest = neran.inventory().addItem(taken.copy());
            if (!rest.isEmpty()) {
                WorkSupport.store(level, colony, rest, neran.blockPosition()); // no room in the pocket: back it goes
            }
            planned += taken.getCount() - rest.getCount();
        }
        if (planned <= 0 && !MachineTending.hasOutput(container, machine)) {
            return false;
        }
        WorkMemory memory = neran.workMemory();
        MachineTending.markNeran(colony.colonyId(), machine, now);
        memory.tendMachine = machine.pos();
        memory.tendStall = 0;
        memory.tendLast = null;
        memory.carryStartedAt = now;
        if (planned > 0) {
            memory.carry = WorkMemory.Carry.GOODS; // a stopped work goal stores it straight back
            neran.setStatus(NeranStatus.HAULING);
            WorkSupport.showCarried(neran);
        }
        return true;
    }

    /** Walks to the machine; on arrival puts the inputs in and takes the outputs out. */
    private static boolean visit(ServerLevel level, ColonistEntity neran, Colony colony, WorkMemory memory,
            long now) {
        BlockPos pos = memory.tendMachine;
        MachineTending.Machine machine = pos == null ? null : MachineTending.machineAt(level, colony, pos);
        Container container = machine == null ? null : MachineTending.resolve(level, colony, machine);
        BlockPos here = neran.blockPosition();
        if (here.equals(memory.tendLast)) {
            memory.tendStall++;
        } else {
            memory.tendStall = 0;
            memory.tendLast = here.immutable();
        }
        if (machine == null || container == null || pos == null
                || CarryRules.giveUp(memory.carryStartedAt, now, memory.tendStall)) {
            endVisit(neran, memory); // what is carried is walked back as goods
            return false;
        }
        if (!WorkSupport.reach(neran, pos)) {
            return false;
        }
        MachineTending.markNeran(colony.colonyId(), machine, now);
        int moved = putIn(neran, colony, machine, container, now);
        int budget = MachineTending.budgetLeft(colony.colonyId(), machine, now);
        if (budget > 0) {
            int out = MachineTending.extract(level, container, machine, budget,
                    stack -> neran.inventory().addItem(stack));
            MachineTending.spend(colony.colonyId(), machine, now, out);
            moved += out;
        }
        if (moved > 0) {
            WorkSupport.strike(neran, pos);
            memory.markProductive(now);
        }
        endVisit(neran, memory);
        return true;
    }

    /** Puts every carried input or fuel the machine still wants in through its face. Returns items put in. */
    private static int putIn(ColonistEntity neran, Colony colony, MachineTending.Machine machine,
            Container container, long now) {
        int moved = 0;
        for (int i = 0; i < neran.inventory().getContainerSize(); i++) {
            ItemStack stack = neran.inventory().getItem(i);
            if (stack.isEmpty() || WorkSupport.isOwnTool(neran, stack)) {
                continue;
            }
            TendingDefinition.Stock stock = stockFor(machine.rule(), stack);
            int budget = MachineTending.budgetLeft(colony.colonyId(), machine, now);
            if (stock == null || budget <= 0) {
                continue;
            }
            String face = machine.rule().faceOf(stock);
            int want = Math.min(Math.min(stock.keep() - MachineTending.countIn(container, stock.target(), face),
                    budget), stack.getCount());
            if (want <= 0) {
                continue;
            }
            ItemStack rest = MachineTending.insert(container, stack.copyWithCount(want), face);
            int put = want - rest.getCount();
            if (put > 0) {
                stack.shrink(put);
                neran.inventory().setItem(i, stack.isEmpty() ? ItemStack.EMPTY : stack);
                MachineTending.spend(colony.colonyId(), machine, now, put);
                moved += put;
            }
        }
        return moved;
    }

    @Nullable
    private static TendingDefinition.Stock stockFor(TendingDefinition.Machine rule, ItemStack stack) {
        for (TendingDefinition.Stock stock : rule.stocked()) {
            if (stock.target().matches(stack)) {
                return stock;
            }
        }
        return null;
    }

    /** Ends a visit: anything still carried becomes goods on foot for the next call to walk to a box. */
    private static void endVisit(ColonistEntity neran, WorkMemory memory) {
        memory.tendMachine = null;
        memory.tendStall = 0;
        memory.tendLast = null;
        if (WorkSupport.carrying(neran)) {
            memory.carry = WorkMemory.Carry.GOODS;
            memory.goodsTrip = false;
            WorkSupport.showCarried(neran);
        } else {
            if (memory.carry == WorkMemory.Carry.GOODS) {
                memory.carry = WorkMemory.Carry.NONE;
            }
            neran.updateHeldTool();
        }
        neran.setStatus(NeranStatus.WORKING);
    }
}
