package za.co.neroland.nerocolonies.colony.walls;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.core.BlockPos;

import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.colony.Paths;

class WallRulesTest {

    private static final WallRules.Box CLAIM = new WallRules.Box(-30, -30, 30, 30);

    private static Set<Long> fence(int half) {
        Set<Long> out = new HashSet<>();
        for (int i = -half; i <= half; i++) {
            out.add(Paths.pack(i, -half));
            out.add(Paths.pack(i, half));
            out.add(Paths.pack(-half, i));
            out.add(Paths.pack(half, i));
        }
        return out;
    }

    @Test
    void aRingGoesRoundWhatIsBuiltAndStaysInTheClaim() {
        List<Long> ring = WallRules.ring(0, 0, 64, List.of(new WallRules.Box(10, -5, 22, 5)));
        assertEquals(List.of(Paths.pack(-12, -12), Paths.pack(28, -12), Paths.pack(28, 12), Paths.pack(-12, 12)), ring);
        for (long corner : WallRules.ring(0, 0, 32, List.of(new WallRules.Box(-60, -60, 60, 60)))) {
            assertEquals(29, Math.abs(Paths.unpackX(corner)));
            assertEquals(29, Math.abs(Paths.unpackZ(corner)));
        }
        assertEquals(List.of(), WallRules.ring(0, 0, 8, List.of()));
    }

    @Test
    void aLineIsStraightOrHasOneCorner() {
        assertEquals(2, WallRules.line(0, 0, 20, 2).size());
        assertEquals(List.of(Paths.pack(0, 0), Paths.pack(20, 0), Paths.pack(20, 9)), WallRules.line(0, 0, 20, 9));
    }

    @Test
    void theInsideIsWhereTheBeaconIs() {
        assertEquals(1, WallRules.hand(WallRules.line(-10, -10, 10, -10), 0, 0));
        assertEquals(-1, WallRules.hand(WallRules.line(10, -10, -10, -10), 0, 0));
    }

    @Test
    void whatAWallCutsOffIsFound() {
        WallRules.Box outside = new WallRules.Box(20, 0, 24, 4);
        WallRules.Box inside = new WallRules.Box(3, 3, 6, 6);
        Set<Long> fence = fence(12);
        assertEquals(List.of(outside), WallRules.cutOff(CLAIM, fence, 0, 0, List.of(outside, inside)));
        assertTrue(WallRules.shutIn(CLAIM, fence, 0, 0));
        assertFalse(WallRules.shutIn(CLAIM, fence, 20, 20));
        fence.remove(Paths.pack(12, 5));
        assertEquals(List.of(), WallRules.cutOff(CLAIM, fence, 0, 0, List.of(outside, inside)));
        assertFalse(WallRules.shutIn(CLAIM, fence, 0, 0));
    }

    @Test
    void guardsTakeThePostsNearestToTheDangerAndSpreadOut() {
        List<Long> wall = new java.util.ArrayList<>();
        for (int x = 0; x < 20; x++) {
            wall.add(BlockPos.asLong(x, 68, 0));
        }
        List<Long> posts = WallRules.posts(wall, 0, -10, 3);
        assertEquals(List.of(0, 3, 6), posts.stream().map(BlockPos::getX).toList());
        assertEquals(List.of(), WallRules.posts(List.of(), 0, 0, 3));
    }

    @Test
    void guardsGoToTheFootOfTheStepsFirst() {
        List<Long> stairs = List.of(BlockPos.asLong(0, 66, 0), BlockPos.asLong(1, 65, 0), BlockPos.asLong(2, 64, 0),
                BlockPos.asLong(20, 65, 0), BlockPos.asLong(21, 64, 0));
        List<Long> feet = WallRules.feet(stairs);
        assertEquals(List.of(BlockPos.asLong(2, 64, 0), BlockPos.asLong(21, 64, 0)), feet);
        assertEquals(BlockPos.asLong(21, 64, 0), WallRules.shortestWay(feet, BlockPos.asLong(12, 64, 5), BlockPos.asLong(18, 67, 0)));
        assertEquals(null, WallRules.shortestWay(List.of(), 0L, 0L));
    }
}
