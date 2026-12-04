package za.co.neroland.nerocolonies.menu;

import java.util.ArrayList;
import java.util.List;

import za.co.neroland.nerocolonies.colony.ColonyStorageBlocks;

/**
 * Splits a colony's one shared stock into the boxes it is kept in, so a Storage Crate opens like a
 * chest: on its own {@value #CRATE_ROWS_SLOTS} slots, with arrows to look into the colony's other
 * crates and depots. Since 1.0.0.
 *
 * <p>The goods are still one stock per colony; a section is just the run of slots one box adds, in
 * the order the colony recorded its boxes. Boxes are followed by the room the beacon's capacity
 * modules add, and by anything left in slots that are no longer unlocked (take-only), each cut into
 * pieces of at most {@value #CRATE_ROWS_SLOTS}. Pure; unit-tested.
 */
public final class StorageSections {

    /** The largest section: one Storage Crate, three rows of nine. */
    public static final int CRATE_ROWS_SLOTS = ColonyStorageBlocks.CRATE_SLOTS;

    public static final int KIND_CRATE = 0;
    public static final int KIND_DEPOT = 1;
    public static final int KIND_MODULES = 2;
    public static final int KIND_OVERFLOW = 3;

    /**
     * One section.
     *
     * @param offset where it starts in the colony's stock
     * @param size   how many slots it shows, at most {@value #CRATE_ROWS_SLOTS}
     * @param kind   one of the {@code KIND_} constants
     * @param number its 1-based number among sections of the same kind
     */
    public record Section(int offset, int size, int kind, int number) {
    }

    /** The sections, and which one the opened box is (or 0). */
    public record Layout(List<Section> sections, int home) {

        public Section get(int index) {
            return this.sections.get(Math.max(0, Math.min(index, this.sections.size() - 1)));
        }
    }

    private StorageSections() {
    }

    /**
     * Plans the sections.
     *
     * @param boxes     each recorded box, {@code true} for a crate, in the colony's order
     * @param here      the opened box's position in {@code boxes}, or -1
     * @param usable    the colony's unlocked slots
     * @param occupied  one past the last slot of the stock that holds something
     * @param capacity  the stock's full size
     */
    public static Layout plan(List<Boolean> boxes, int here, int usable, int occupied, int capacity) {
        List<Section> out = new ArrayList<>();
        int open = Math.max(0, Math.min(usable, capacity));
        int offset = 0;
        int crates = 0;
        int depots = 0;
        int home = 0;
        for (int i = 0; i < boxes.size() && offset < open; i++) {
            boolean crate = boxes.get(i);
            int size = Math.min(crate ? CRATE_ROWS_SLOTS : ColonyStorageBlocks.DEPOT_SLOTS, open - offset);
            if (i == here) {
                home = out.size();
            }
            out.add(new Section(offset, size, crate ? KIND_CRATE : KIND_DEPOT, crate ? ++crates : ++depots));
            offset += size;
        }
        if (boxes.isEmpty() && open > 0) {
            // No recorded box but unlocked room (the gallery's sandbox colony): show it as one depot's
            // worth at a time.
            int number = 0;
            while (offset < open) {
                int size = Math.min(ColonyStorageBlocks.DEPOT_SLOTS, open - offset);
                out.add(new Section(offset, size, KIND_DEPOT, ++number));
                offset += size;
            }
        }
        offset = chunk(out, offset, open, KIND_MODULES);
        chunk(out, Math.max(offset, open), Math.max(0, Math.min(occupied, capacity)), KIND_OVERFLOW);
        if (out.isEmpty()) {
            out.add(new Section(0, 0, KIND_CRATE, 1));
        }
        return new Layout(List.copyOf(out), home);
    }

    private static int chunk(List<Section> out, int from, int to, int kind) {
        int offset = from;
        int number = 0;
        while (offset < to) {
            int size = Math.min(CRATE_ROWS_SLOTS, to - offset);
            out.add(new Section(offset, size, kind, ++number));
            offset += size;
        }
        return offset;
    }
}
