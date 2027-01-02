package za.co.neroland.nerocolonies.colony.streets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.function.IntBinaryOperator;

import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.colony.Paths;

/** The tram's line, its car's place, its next stop and when a ride is worth it. */
class TramRulesTest {

    private static List<TramRules.Cell> way(IntBinaryOperator land, int gx, int gz, int came) {
        return TramRules.route(new TramRules.Ground() {
            @Override
            public int heightAt(int x, int z) {
                return land.applyAsInt(x, z);
            }

            @Override
            public boolean isWay(int x, int z) {
                return true;
            }
        }, 0, 0, gx, gz, came, Set.of(), -8, -8, 40, 40, 20000);
    }

    @Test
    void theLineTurnsAsLittleAsItCan() {
        List<TramRules.Rail> line = TramRules.lay(way((x, z) -> 64, 12, 9, Turn.FLAT));
        assertEquals(22, line.size());
        long corners = line.stream().filter(rail -> !rail.shape().ramp() && rail.shape().ordinal() > 1).count();
        assertEquals(1, corners);
    }

    @Test
    void rampsStandBeforeEveryRise() {
        List<TramRules.Rail> line = TramRules.lay(way((x, z) -> x < 5 ? 64 : x < 9 ? 65 : 64, 14, 0, Turn.FLAT));
        assertFalse(line.isEmpty());
        assertEquals(TrackShape.UP_EAST, line.get(4).shape());
        assertEquals(TrackShape.UP_WEST, line.get(9).shape());
        joined(line);
    }

    @Test
    void aLineNeverTurnsBackAtAStop() {
        List<TramRules.Cell> way = way((x, z) -> 64, -6, 0, Turn.EAST);
        assertFalse(way.isEmpty());
        assertTrue(way.get(1).x() >= 0);
    }

    private static void joined(List<TramRules.Rail> line) {
        for (int i = 1; i < line.size(); i++) {
            TramRules.Rail a = line.get(i - 1);
            TramRules.Rail b = line.get(i);
            int turn = Turn.between(a.x(), a.z(), b.x(), b.z());
            assertEquals(a.edge(turn), b.edge(Turn.opposite(turn)), "rails do not meet at " + i);
        }
    }

    @Test
    void theCarMovesWithoutJumps() {
        List<TramRules.Rail> line = TramRules.lay(way((x, z) -> x + z < 9 ? 64 : 65, 12, 9, Turn.FLAT));
        joined(line);
        double[] before = TramRules.point(line, -2.0D);
        for (double s = -2.0D; s <= line.size() + 1.0D; s += 0.05D) {
            double[] now = TramRules.point(line, s);
            double far = Math.sqrt(Math.pow(now[0] - before[0], 2) + Math.pow(now[1] - before[1], 2)
                    + Math.pow(now[2] - before[2], 2));
            assertTrue(far < 0.09D, "a jump of " + far + " at " + s);
            before = now;
        }
    }

    @Test
    void theCarRestsWhenNobodyWantsIt() {
        assertEquals(0, TramRules.next(1, 1, new boolean[4], false));
        assertEquals(1, TramRules.next(1, 1, new boolean[] {true, false, false, true}, false));
        assertEquals(-1, TramRules.next(1, 1, new boolean[] {true, false, false, false}, false));
        assertEquals(-1, TramRules.next(3, 1, new boolean[4], true));
        assertEquals(1, TramRules.next(0, -1, new boolean[4], true));
        assertEquals(0, TramRules.next(0, 1, new boolean[1], true));
    }

    @Test
    void aRideMustBeQuicker() {
        assertTrue(TramRules.saved(90, 3, 0, 84, 0, 3) > 0);
        assertTrue(TramRules.saved(20, 3, 60, 14, 0, 3) < 0);
        assertTrue(TramRules.saved(40, 20, 0, 40, 0, 20) < 0);
    }

    @Test
    void shapesTurnWithTheirBuilding() {
        for (TrackShape shape : TrackShape.values()) {
            assertEquals(shape, shape.clockwise().clockwise().clockwise().clockwise());
            assertEquals(shape, TrackShape.byNumber(shape.ordinal()));
        }
        assertEquals(TrackShape.EAST_WEST, TrackShape.NORTH_SOUTH.clockwise());
        assertEquals(TrackShape.UP_WEST, TrackShape.UP_SOUTH.clockwise());
        assertEquals(Paths.UNUSABLE, Integer.MIN_VALUE);
    }
}
