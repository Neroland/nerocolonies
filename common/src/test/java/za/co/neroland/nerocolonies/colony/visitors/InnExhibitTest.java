package za.co.neroland.nerocolonies.colony.visitors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The Inn on show: everybody stands on the floor, apart, whichever way the hall looks. */
class InnExhibitTest {

    @Test
    @DisplayName("Innkeeper and guests stand on the floor and apart")
    void places() {
        for (Direction looks : new Direction[] {Direction.NORTH, Direction.SOUTH}) {
            InnExhibit.Place place = new InnExhibit.Place(BlockPos.ZERO, looks);
            Map<BlockPos, String> taken = new HashMap<>();
            taken.put(place.innkeeper(), "innkeeper");
            for (VisitorKind kind : VisitorKind.values()) {
                BlockPos at = place.guest(kind);
                assertNull(taken.put(at, kind.id()), "one place each");
                assertEquals(1, at.getY());
                int back = at.getZ() * -looks.getStepZ();
                assertTrue(back > 2 && back < InnExhibit.DEPTH && at.getX() >= 0 && at.getX() < InnExhibit.WIDTH);
            }
        }
    }
}
