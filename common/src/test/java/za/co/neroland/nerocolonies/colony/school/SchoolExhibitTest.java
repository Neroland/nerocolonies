package za.co.neroland.nerocolonies.colony.school;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The classroom on show: its chairs stand on its floor, apart, and face the board, either way round. */
class SchoolExhibitTest {

    @Test
    @DisplayName("Chairs, teacher and board fit, whichever way the class looks")
    void places() {
        for (Direction looks : new Direction[] {Direction.NORTH, Direction.SOUTH}) {
            SchoolExhibit.Place place = new SchoolExhibit.Place(BlockPos.ZERO, looks);
            Set<BlockPos> taken = new HashSet<>();
            taken.add(place.teacher());
            for (SchoolSites.Seat seat : place.seats()) {
                assertEquals(looks, seat.looks());
                assertTrue(taken.add(seat.pos()), "one chair for one pupil");
                assertEquals(1, seat.pos().getY());
                assertTrue(seat.pos().getX() > 0 && seat.pos().getX() < SchoolExhibit.WIDTH - 1);
                int back = seat.pos().getZ() * -looks.getStepZ();
                assertTrue(back > 2 && back < SchoolExhibit.DEPTH);
                assertFalse(taken.contains(seat.pos().relative(looks)) && back == 4, "room to sit down");
            }
        }
    }
}
