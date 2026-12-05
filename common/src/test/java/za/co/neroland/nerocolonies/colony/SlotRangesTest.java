package za.co.neroland.nerocolonies.colony;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Covers {@link SlotRanges}, the face slot lists of the growing storage window. */
class SlotRangesTest {

    @Test
    @DisplayName("A run lists its indices and is shared between calls")
    void runIsCached() {
        assertArrayEquals(new int[] {64, 65, 66}, SlotRanges.of(64, 3));
        assertSame(SlotRanges.of(10, 500), SlotRanges.of(10, 500));
        assertEquals(0, SlotRanges.of(5, 0).length);
    }

    @Test
    @DisplayName("A head and a run join in order")
    void concat() {
        assertArrayEquals(new int[] {0, 1, 64, 65}, SlotRanges.concat(new int[] {0, 1}, 64, 2));
        assertArrayEquals(new int[] {3}, SlotRanges.concat(new int[] {3}, 64, 0));
    }
}
