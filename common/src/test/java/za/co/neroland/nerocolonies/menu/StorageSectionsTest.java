package za.co.neroland.nerocolonies.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

/** A crate opens on its own slots; the other boxes, modules and leftovers follow in order. */
class StorageSectionsTest {

    private static final int CAP = 270;

    @Test
    void opensOnTheBoxThatWasOpened() {
        // crate, depot, crate; 27 + 27 + 27 = 81 unlocked
        StorageSections.Layout layout = StorageSections.plan(List.of(true, false, true), 2, 81, 0, CAP);
        assertEquals(3, layout.sections().size());
        assertEquals(2, layout.home());
        assertEquals(new StorageSections.Section(0, 27, StorageSections.KIND_CRATE, 1), layout.get(0));
        assertEquals(new StorageSections.Section(27, 27, StorageSections.KIND_DEPOT, 1), layout.get(1));
        assertEquals(new StorageSections.Section(54, 27, StorageSections.KIND_CRATE, 2), layout.get(2));
    }

    @Test
    void modulesAndLeftoversFollow() {
        // one crate plus 4 modules (36 slots), and goods stranded up to slot 80
        StorageSections.Layout layout = StorageSections.plan(List.of(true), 0, 63, 80, CAP);
        assertEquals(4, layout.sections().size());
        assertEquals(new StorageSections.Section(27, 27, StorageSections.KIND_MODULES, 1), layout.get(1));
        assertEquals(new StorageSections.Section(54, 9, StorageSections.KIND_MODULES, 2), layout.get(2));
        assertEquals(new StorageSections.Section(63, 17, StorageSections.KIND_OVERFLOW, 1), layout.get(3));
    }

    @Test
    void capAndUnknownBox() {
        // eleven crates is 297 slots: the last is cut to what the cap leaves
        List<Boolean> crates = java.util.Collections.nCopies(11, true);
        StorageSections.Layout layout = StorageSections.plan(crates, -1, CAP, 0, CAP);
        assertEquals(10, layout.sections().size());
        assertEquals(0, layout.home());
        assertEquals(27, layout.get(9).size());
    }

    @Test
    void nothingToShow() {
        StorageSections.Layout layout = StorageSections.plan(List.of(), -1, 0, 0, CAP);
        assertEquals(1, layout.sections().size());
        assertEquals(0, layout.get(0).size());
    }

    @Test
    void sandboxWithoutBoxes() {
        StorageSections.Layout layout = StorageSections.plan(List.of(), -1, 27, 0, CAP);
        assertEquals(new StorageSections.Section(0, 27, StorageSections.KIND_DEPOT, 1), layout.get(0));
    }

    @Test
    void depotOpensOnThreeFullRows() {
        // 1.0.0 gave a depot 18 slots, so only two rows of its chest-shaped screen took items.
        StorageSections.Layout layout = StorageSections.plan(List.of(false), 0, 27, 0, CAP);
        StorageSections.Section depot = layout.get(layout.home());
        assertEquals(StorageSections.KIND_DEPOT, depot.kind());
        assertEquals(3 * 9, depot.size());
    }

    @Test
    void manyCratesEachGetASection() {
        // no fixed total since 1.2.0: fifty crates are fifty sections, the opened one marked
        List<Boolean> crates = java.util.Collections.nCopies(50, true);
        int slots = 50 * 27;
        StorageSections.Layout layout = StorageSections.plan(crates, 42, slots, 0, slots);
        assertEquals(50, layout.sections().size());
        assertEquals(42, layout.home());
        assertEquals(42 * 27, layout.get(42).offset());
        assertEquals(43, layout.get(42).number());
    }
}
