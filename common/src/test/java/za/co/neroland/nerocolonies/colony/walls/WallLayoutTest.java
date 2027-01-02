package za.co.neroland.nerocolonies.colony.walls;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntBinaryOperator;

import net.minecraft.core.BlockPos;

import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.colony.Paths;

/** What a wall is made of: it keeps others out, and everybody inside can get up on it and out of it. */
class WallLayoutTest {

    private static final int SIZE = 40;

    private static Map<Long, Integer> ground(IntBinaryOperator height) {
        Map<Long, Integer> out = new HashMap<>();
        for (int x = -SIZE; x <= SIZE; x++) {
            for (int z = -SIZE; z <= SIZE; z++) {
                out.put(Paths.pack(x, z), height.applyAsInt(x, z));
            }
        }
        return out;
    }

    private static Wall ring(int half, IntBinaryOperator height, Set<Long> ways) {
        List<Long> corners = List.of(Paths.pack(-half, -half), Paths.pack(half, -half), Paths.pack(half, half),
                Paths.pack(-half, half));
        return gated(new Wall(1, true, 1, WallGrade.WOOD, corners, ground(height), List.of()), ways);
    }

    private static Wall gated(Wall wall, Set<Long> ways) {
        List<Wall.Cell> cells = wall.cells();
        List<Long> gates = new ArrayList<>();
        for (int at : WallRules.gates(cells, wall.ring(), wall.ground(), ways)) {
            gates.add(cells.get(at).column(0, 0));
        }
        return wall.withGates(gates);
    }

    /** Every place somebody gets to on foot from a column, taking every stair for a full block. */
    private static Set<Long> walk(Wall wall, WallLayout layout, int fromX, int fromZ, boolean open) {
        Set<Long> solid = new HashSet<>();
        Set<Long> ladder = new HashSet<>();
        for (WallPiece piece : layout.pieces.values()) {
            switch (piece.part()) {
                case LADDER -> ladder.add(piece.pos());
                case LAMP -> { }
                case GATE -> {
                    if (!open) {
                        solid.add(piece.pos());
                    }
                }
                default -> solid.add(piece.pos());
            }
        }
        Map<Long, Integer> ground = wall.ground();
        Deque<Long> todo = new ArrayDeque<>();
        Set<Long> seen = new HashSet<>();
        long start = BlockPos.asLong(fromX, ground.get(Paths.pack(fromX, fromZ)), fromZ);
        todo.add(start);
        seen.add(start);
        while (!todo.isEmpty()) {
            long at = todo.poll();
            int x = BlockPos.getX(at);
            int y = BlockPos.getY(at);
            int z = BlockPos.getZ(at);
            List<long[]> next = new ArrayList<>();
            if (ladder.contains(at)) {
                next.add(new long[] {x, y + 1, z});
                next.add(new long[] {x, y - 1, z});
            }
            for (int[] way : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                for (int dy = 1; dy >= -2; dy--) {
                    next.add(new long[] {x + way[0], y + dy, z + way[1]});
                }
            }
            for (long[] to : next) {
                Integer low = ground.get(Paths.pack((int) to[0], (int) to[2]));
                if (low == null || to[1] < low) {
                    continue;
                }
                long pos = BlockPos.asLong((int) to[0], (int) to[1], (int) to[2]);
                long below = BlockPos.asLong((int) to[0], (int) to[1] - 1, (int) to[2]);
                long head = BlockPos.asLong((int) to[0], (int) to[1] + 1, (int) to[2]);
                boolean stands = to[1] == low || solid.contains(below) || ladder.contains(pos) || ladder.contains(below);
                boolean room = !solid.contains(pos) && !solid.contains(head)
                        && (to[1] <= y || !solid.contains(BlockPos.asLong(x, y + 2, z)))
                        && (to[1] >= y || !solid.contains(BlockPos.asLong((int) to[0], y + 1, (int) to[2])));
                if (stands && room && seen.add(pos)) {
                    todo.add(pos);
                }
            }
        }
        return seen;
    }

    private static void works(Wall wall) {
        WallLayout layout = WallLayout.of(wall);
        long outside = BlockPos.asLong(-SIZE, wall.ground().get(Paths.pack(-SIZE, 0)), 0);
        Set<Long> shut = walk(wall, layout, 0, 0, false);
        assertFalse(shut.contains(outside), "nobody gets past a shut wall");
        assertTrue(walk(wall, layout, 0, 0, true).contains(outside), "the gates let people through");
        for (BlockPos tower : layout.towers) {
            assertTrue(shut.contains(tower.asLong()), "a Guard gets up to the tower at " + tower);
            boolean roof = false;
            for (int a = -1; a <= 1; a++) {
                roof |= shut.contains(tower.offset(a, 4, 0).asLong());
            }
            assertTrue(roof, "and on to its roof");
        }
        for (long post : layout.standing) {
            assertTrue(shut.contains(post), "somebody gets to the post at " + BlockPos.of(post));
        }
        assertFalse(walk(wall, layout, -SIZE, 0, false).contains(layout.towers.get(0).asLong()),
                "nobody climbs in from outside");
    }

    @Test
    void aRingOnFlatGround() {
        Wall wall = ring(24, (x, z) -> 64, Set.of());
        WallLayout layout = WallLayout.of(wall);
        assertEquals(0, layout.gaps);
        assertEquals(4, layout.gates.size(), "one on every side");
        assertTrue(layout.towers.size() >= 4, "towers: " + layout.towers.size());
        for (WallLayout.Gate gate : layout.gates) {
            assertEquals(9, gate.blocks().size());
        }
        works(wall);
    }

    @Test
    void aRingOverHills() {
        works(ring(24, (x, z) -> 64 + (int) Math.round(3 * Math.sin(x / 7.0) + 2 * Math.cos(z / 9.0)), Set.of()));
        works(ring(30, (x, z) -> 64 + Math.floorDiv(x + z, 9), Set.of()));
    }

    @Test
    void aGateStandsWhereAStreetCrosses() {
        Set<Long> ways = new HashSet<>();
        for (int x = 9; x <= 11; x++) {
            for (int z = -SIZE; z <= 0; z++) {
                ways.add(Paths.pack(x, z));
            }
        }
        Wall wall = ring(24, (x, z) -> 64, ways);
        assertTrue(wall.gates().contains(Paths.pack(10, -24)), "the gate is in the middle of the street");
        WallLayout layout = WallLayout.of(wall);
        for (int x = 9; x <= 11; x++) {
            assertFalse(layout.blocked.contains(Paths.pack(x, -24)));
            assertEquals(64, layout.under.get(Paths.pack(x, -24)));
        }
        works(wall);
    }

    @Test
    void landThatIsTakenLeavesAGap() {
        Map<Long, Integer> ground = ground((x, z) -> 64);
        for (int x = 3; x <= 9; x++) {
            for (int z = -27; z <= -21; z++) {
                ground.remove(Paths.pack(x, z));
            }
        }
        WallLayout layout = WallLayout.of(ring(24, (x, z) -> 64, Set.of()).withGround(ground));
        assertEquals(1, layout.gaps);
        for (long pos : layout.pieces.keySet()) {
            assertTrue(ground.containsKey(Paths.pack(BlockPos.getX(pos), BlockPos.getZ(pos))), "on free land only");
        }
    }

    @Test
    void aBetterGradeKeepsEveryBlockInPlace() {
        Wall wall = ring(24, (x, z) -> 64, Set.of());
        assertEquals(WallLayout.of(wall).pieces.keySet(), WallLayout.of(wall.withGrade(WallGrade.ALLOY)).pieces.keySet());
    }

    @Test
    void anOpenWallHasItsInsideTowardsTheBeacon() {
        List<Long> corners = WallRules.line(-20, -10, 20, -10);
        Wall wall = gated(new Wall(1, false, WallRules.hand(corners, 0, 0), WallGrade.STONE, corners,
                ground((x, z) -> 64), List.of()), Set.of());
        WallLayout layout = WallLayout.of(wall);
        assertEquals(1, layout.gates.size());
        for (long post : layout.standing) {
            assertTrue(BlockPos.getZ(post) >= -11 && BlockPos.getZ(post) <= -8, "a post at " + BlockPos.of(post));
        }
    }

    @Test
    void theGallerysWallFitsItsPlotAndCanBeClimbed() {
        Wall wall = WallExhibit.wall(new BlockPos(-10, 64, 4), WallGrade.STONE);
        WallLayout layout = WallLayout.of(wall);
        assertEquals(2, layout.towers.size());
        assertEquals(1, layout.gates.size());
        for (long pos : layout.pieces.keySet()) {
            assertTrue(wall.ground().containsKey(Paths.pack(BlockPos.getX(pos), BlockPos.getZ(pos))), "inside its plot");
        }
        Set<Long> reached = walk(wall, layout, 0, 4, true);
        for (BlockPos tower : layout.towers) {
            assertTrue(reached.contains(tower.asLong()), "the tower at " + tower + " can be climbed");
        }
    }
}
