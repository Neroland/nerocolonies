package za.co.neroland.nerocolonies.colony;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;

import org.junit.jupiter.api.Test;

class BorderLayoutTest {

    @Test
    void marksLieOnTheEdgeAndNearThePlayer() {
        List<BorderLayout.Column> marks = BorderLayout.near(100, -50, 49, 149, -1);
        assertTrue(marks.size() > 30);
        for (BorderLayout.Column mark : marks) {
            assertEquals(49, Math.max(Math.abs(mark.x() - 100), Math.abs(mark.z() + 50)));
            assertTrue(Math.abs(mark.x() - 149) <= BorderLayout.VIEW && Math.abs(mark.z() + 1) <= BorderLayout.VIEW);
        }
        assertEquals(marks.size(), new HashSet<>(marks).size());
        assertEquals(1, marks.stream().filter(BorderLayout.Column::corner).count());
    }

    @Test
    void aSmallClaimShowsAllFourCorners() {
        assertEquals(4, BorderLayout.near(0, 0, 16, 0, 0).stream().filter(BorderLayout.Column::corner).count());
    }

    @Test
    void nothingFarFromTheEdge() {
        assertTrue(BorderLayout.near(0, 0, 128, 0, 0).isEmpty());
    }
}
