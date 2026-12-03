package za.co.neroland.nerocolonies.colony;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The repair queue: capped, each cell once, in survey order. */
class RepairQueueTest {

    @Test
    @DisplayName("cells are queued once, in order, with their building's corner")
    void offer() {
        RepairQueue queue = new RepairQueue(4);
        assertTrue(queue.offer(10L, 100L));
        assertTrue(queue.offer(11L, 100L));
        assertFalse(queue.offer(10L, 200L), "already queued");
        assertEquals(2, queue.size());
        assertEquals(100L, queue.originOf(10L));
        assertNull(queue.originOf(99L));
        assertEquals(List.of(10L, 11L), queue.all());
    }

    @Test
    @DisplayName("the queue never grows past its cap")
    void cap() {
        RepairQueue queue = new RepairQueue(2);
        assertTrue(queue.offer(1L, 0L));
        assertTrue(queue.offer(2L, 0L));
        assertTrue(queue.isFull());
        assertFalse(queue.offer(3L, 0L));
        assertEquals(2, queue.size());
        assertTrue(new RepairQueue(-3).isFull(), "a negative cap holds nothing");
        assertEquals(512, ColonyRepairs.MAX_QUEUE);
    }

    @Test
    @DisplayName("a deferred cell goes to the back; removed cells leave; first(n) reads the front")
    void order() {
        RepairQueue queue = new RepairQueue(8);
        queue.offer(1L, 0L);
        queue.offer(2L, 0L);
        queue.offer(3L, 0L);
        assertTrue(queue.moveToBack(1L));
        assertFalse(queue.moveToBack(9L));
        assertEquals(List.of(2L, 3L, 1L), queue.all());
        assertEquals(List.of(2L, 3L), queue.first(2));
        assertEquals(List.of(), queue.first(0));
        assertTrue(queue.remove(3L));
        assertFalse(queue.remove(3L));
        assertEquals(List.of(2L, 1L), queue.all());
        queue.clear();
        assertTrue(queue.isEmpty());
    }
}
