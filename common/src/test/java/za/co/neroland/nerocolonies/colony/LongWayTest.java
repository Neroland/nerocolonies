package za.co.neroland.nerocolonies.colony;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import net.minecraft.core.BlockPos;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The long way round a cliff ({@link LongWay}) on made-up ground. */
class LongWayTest {

    private static final BlockPos CENTRE = new BlockPos(0, 64, 0);

    /** North of z = 0 the ground is eight blocks higher; a stairway leads up along it at z = 0, from x = 20 to 28. */
    private static Paths.Ground cliff(boolean stairway) {
        return new Paths.Ground() {
            @Override
            public int heightAt(int x, int z) {
                if (z < 0) {
                    return 72;
                }
                return stairway && z == 0 && x >= 20 ? Math.min(72, 64 + x - 19) : 64;
            }

            @Override
            public boolean isPath(int x, int z) {
                return false;
            }
        };
    }

    @Test
    @DisplayName("the way leads to the stairway and up, never to the foot of the cliff below the target")
    void upTheStairway() {
        BlockPos home = new BlockPos(0, 72, -2);
        List<BlockPos> way = LongWay.find(cliff(true), new BlockPos(0, 64, 3), home, CENTRE, 40);
        assertFalse(way.isEmpty());
        BlockPos end = way.get(way.size() - 1);
        assertEquals(72, end.getY());
        assertTrue(Paths.isGoal(end.getX(), end.getZ(), home.getX(), home.getZ()));
        assertTrue(way.stream().anyMatch(place -> place.getX() >= 20), "over the stairway");
        for (int i = 1; i < way.size(); i++) {
            assertTrue(way.get(i - 1).distManhattan(way.get(i)) <= 2 * LongWay.STRIDE, "places lie close together");
        }
    }

    @Test
    @DisplayName("without a stairway there is no way")
    void noStairway() {
        assertTrue(LongWay.find(cliff(false), new BlockPos(0, 64, 3), new BlockPos(0, 72, -2), CENTRE, 40).isEmpty());
    }
}
