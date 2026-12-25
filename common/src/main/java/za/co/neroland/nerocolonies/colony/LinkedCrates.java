package za.co.neroland.nerocolonies.colony;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.block.entity.ColonyBeaconBlockEntity;
import za.co.neroland.nerocolonies.block.entity.ColonyDepotBlockEntity;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;

/**
 * Other mods' crates whose contents count as the colony's own (since 1.9.0): a container block in the
 * tag {@code nerocolonies:linked_crates} that touches one of the colony's Storage Crates or Colony
 * Depots, inside the claim or an outpost's.
 *
 * <h2>Touching is the opt-in</h2>
 *
 * <p>A player's private crate elsewhere in the claim is never read. A linked crate keeps its own
 * inventory: the colony counts it and takes from it once its own storage runs out, but never puts
 * anything in, and a linked crate adds no colony storage. The colony reaches it through the face that
 * touches the box, so a crate with that face closed to output is left alone.
 *
 * <h2>Cost and lifetime</h2>
 *
 * <p>Loaded chunks only; nothing here loads one. Which crates touch a box is worked out at most every
 * {@value #REFRESH_TICKS} ticks per colony, on demand, and held in session memory: no position is
 * saved. A crate that was broken or unloaded since is skipped at once. Server thread only.
 */
public final class LinkedCrates {

    /** Container blocks that may be linked. */
    public static final TagKey<Block> TAG = TagKey.create(Registries.BLOCK,
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "linked_crates"));

    /** The most crates one colony links. */
    public static final int MAX_CRATES = 64;

    static final int REFRESH_TICKS = 40;

    private record Crate(BlockEntity block, Container container, Direction face) {
    }

    private record Found(int tick, List<Crate> crates) {
    }

    /** One slot of a linked crate the colony may take from. */
    public record Slot(Container container, int index) {

        public ItemStack stack() {
            return this.container.getItem(this.index);
        }

        /** Takes up to {@code count} items out and returns how many really left the crate. */
        public int take(int count) {
            int taken = this.container.removeItem(this.index, count).getCount();
            if (taken > 0) {
                this.container.setChanged();
            }
            return taken;
        }
    }

    private static final Map<UUID, Found> CACHE = new HashMap<>();

    private LinkedCrates() {
    }

    /** How many crates are linked to a colony right now. */
    public static int count(MinecraftServer server, UUID colonyId) {
        int count = 0;
        for (Crate crate : crates(server, colonyId)) {
            if (!crate.block().isRemoved()) {
                count++;
            }
        }
        return count;
    }

    /** Every filled slot the colony may take from, in a stable order. */
    public static List<Slot> slots(MinecraftServer server, UUID colonyId) {
        List<Crate> crates = crates(server, colonyId);
        if (crates.isEmpty()) {
            return List.of();
        }
        List<Slot> out = new ArrayList<>();
        for (Crate crate : crates) {
            if (!crate.block().isRemoved()) {
                addSlots(crate.container(), crate.face(), out);
            }
        }
        return out;
    }

    /** Adds every filled slot of {@code container} that {@code face} lets out. */
    static void addSlots(Container container, Direction face, List<Slot> out) {
        if (container instanceof WorldlyContainer sided) {
            for (int slot : sided.getSlotsForFace(face)) {
                ItemStack stack = container.getItem(slot);
                if (!stack.isEmpty() && sided.canTakeItemThroughFace(slot, stack, face)) {
                    out.add(new Slot(container, slot));
                }
            }
            return;
        }
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            if (!container.getItem(slot).isEmpty()) {
                out.add(new Slot(container, slot));
            }
        }
    }

    /** How many items matching {@code test} the linked crates hold. */
    public static int count(MinecraftServer server, UUID colonyId, Predicate<ItemStack> test) {
        int total = 0;
        for (Slot slot : slots(server, colonyId)) {
            ItemStack stack = slot.stack();
            if (test.test(stack)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    /** Takes up to {@code max} items matching {@code test} and returns how many really left the crates. */
    public static int take(MinecraftServer server, UUID colonyId, Predicate<ItemStack> test, int max) {
        return max <= 0 ? 0 : take(slots(server, colonyId), test, max);
    }

    static int take(List<Slot> slots, Predicate<ItemStack> test, int max) {
        int taken = 0;
        for (Slot slot : slots) {
            if (taken >= max) {
                break;
            }
            ItemStack stack = slot.stack();
            if (!stack.isEmpty() && test.test(stack)) {
                taken += slot.take(Math.min(max - taken, stack.getCount()));
            }
        }
        return taken;
    }

    /** Forgets everything (server stopped). */
    public static void clearCaches() {
        CACHE.clear();
    }

    private static List<Crate> crates(MinecraftServer server, UUID colonyId) {
        if (!NeroColoniesConfig.LINKED_CRATES.get()) {
            return List.of();
        }
        int now = server.getTickCount();
        Found found = CACHE.get(colonyId);
        if (found == null || now - found.tick() >= REFRESH_TICKS) {
            found = new Found(now, find(server, colonyId));
            CACHE.put(colonyId, found);
        }
        return found.crates();
    }

    private static List<Crate> find(MinecraftServer server, UUID colonyId) {
        List<ColonyStorageBlocks.Box> boxes = ColonyStorageBlocks.get(server).boxes(colonyId);
        if (boxes.isEmpty() || ColonyLife.isSandbox(server, colonyId)) {
            return List.of();
        }
        ColonyState colonies = ColonyState.get(server);
        List<Crate> out = new ArrayList<>();
        Set<Container> seen = new HashSet<>();
        for (ColonyStorageBlocks.Box box : boxes) {
            ServerLevel level = server.getLevel(box.dimension());
            if (level == null || !level.isLoaded(box.pos())) {
                continue;
            }
            for (Direction side : Direction.values()) {
                BlockPos pos = box.pos().relative(side);
                if (!level.isLoaded(pos) || !level.getBlockState(pos).is(TAG)
                        || !ownGround(colonies, colonyId, level, pos)) {
                    continue;
                }
                BlockEntity block = level.getBlockEntity(pos);
                // A depot, crate or beacon is a window onto the colony's own stock: never count it twice.
                if (block instanceof Container container && !(block instanceof ColonyDepotBlockEntity)
                        && !(block instanceof ColonyBeaconBlockEntity) && seen.add(container)) {
                    out.add(new Crate(block, container, side.getOpposite()));
                    if (out.size() >= MAX_CRATES) {
                        return List.copyOf(out);
                    }
                }
            }
        }
        return List.copyOf(out);
    }

    /** Whether {@code pos} is in the colony's claim or in one of its outposts'. */
    private static boolean ownGround(ColonyState colonies, UUID colonyId, ServerLevel level, BlockPos pos) {
        Colony colony = colonies.colonyAt(level.dimension(), pos);
        if (colony != null) {
            return colony.colonyId().equals(colonyId);
        }
        Outpost outpost = colonies.outpostAt(level.dimension(), pos);
        return outpost != null && outpost.parentColonyId().equals(colonyId);
    }
}
