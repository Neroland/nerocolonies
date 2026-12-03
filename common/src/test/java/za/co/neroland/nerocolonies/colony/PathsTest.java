package za.co.neroland.nerocolonies.colony;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The path router ({@link Paths}) on a fake grid: no world, no Minecraft. */
class PathsTest {

    /** A flat grid of height 64 with blocked columns, per-column heights and laid paths. */
    private static final class Grid implements Paths.Ground {

        final Map<Long, Integer> heights = new HashMap<>();
        final Set<Long> blocked = new HashSet<>();
        final Set<Long> paths = new HashSet<>();
        int calls;

        Grid block(int x, int z) {
            this.blocked.add(Paths.pack(x, z));
            return this;
        }

        Grid height(int x, int z, int height) {
            this.heights.put(Paths.pack(x, z), height);
            return this;
        }

        Grid path(int x, int z) {
            this.paths.add(Paths.pack(x, z));
            return this;
        }

        @Override
        public int heightAt(int x, int z) {
            this.calls++;
            long key = Paths.pack(x, z);
            if (this.blocked.contains(key)) {
                return Paths.UNUSABLE;
            }
            return this.heights.getOrDefault(key, 64);
        }

        @Override
        public boolean isPath(int x, int z) {
            return this.paths.contains(Paths.pack(x, z));
        }
    }

    private static List<Paths.Column> route(Grid grid, int sx, int sz) {
        // Beacon at the origin, claim square of radius 20.
        return Paths.route(grid, sx, sz, 0, 0, -20, -20, 20, 20);
    }

    private static void assertConnected(List<Paths.Column> route) {
        for (int i = 1; i < route.size(); i++) {
            Paths.Column a = route.get(i - 1);
            Paths.Column b = route.get(i);
            assertEquals(1, Math.abs(a.x() - b.x()) + Math.abs(a.z() - b.z()), "4-neighbour steps only");
        }
    }

    @Test
    @DisplayName("A straight route on flat ground runs from the door to the beacon's ring")
    void straightRoute() {
        List<Paths.Column> route = route(new Grid(), 10, 0);
        assertEquals(new Paths.Column(10, 0), route.get(0));
        Paths.Column end = route.get(route.size() - 1);
        assertEquals(new Paths.Column(2, 0), end);
        assertEquals(9, route.size());
        assertConnected(route);
        for (Paths.Column column : route) {
            assertEquals(0, column.z());
        }
    }

    @Test
    @DisplayName("The goal is near the beacon but never its own column")
    void goal() {
        assertTrue(Paths.isGoal(2, 2, 0, 0));
        assertTrue(Paths.isGoal(-1, 0, 0, 0));
        assertFalse(Paths.isGoal(0, 0, 0, 0));
        assertFalse(Paths.isGoal(3, 0, 0, 0));
    }

    @Test
    @DisplayName("A route goes round a wall")
    void aroundObstacle() {
        Grid grid = new Grid();
        for (int z = -5; z <= 5; z++) {
            grid.block(6, z);
        }
        List<Paths.Column> route = route(grid, 10, 0);
        assertFalse(route.isEmpty());
        assertConnected(route);
        for (Paths.Column column : route) {
            assertFalse(grid.blocked.contains(column.pack()), "never through a blocked column");
        }
        assertTrue(Paths.isGoal(route.get(route.size() - 1).x(), route.get(route.size() - 1).z(), 0, 0));
    }

    @Test
    @DisplayName("A 2-high step is never taken; a ring of them leaves no route")
    void refusesTallStep() {
        Grid grid = new Grid();
        // The door stands on a plateau two blocks up: every way off it is a 2-high step.
        for (int x = 8; x <= 12; x++) {
            for (int z = -2; z <= 2; z++) {
                grid.height(x, z, 66);
            }
        }
        assertTrue(route(grid, 10, 0).isEmpty());

        // A ramp of one-block steps makes it walkable.
        grid.height(7, 0, 65);
        List<Paths.Column> route = route(grid, 10, 0);
        assertFalse(route.isEmpty());
        assertTrue(route.contains(new Paths.Column(7, 0)));
        int previous = grid.heightAt(route.get(0).x(), route.get(0).z());
        for (Paths.Column column : route) {
            int height = grid.heightAt(column.x(), column.z());
            assertTrue(Math.abs(height - previous) <= 1);
            previous = height;
        }
    }

    @Test
    @DisplayName("A route joins an existing path when that is cheaper")
    void mergesOntoPath() {
        Grid grid = new Grid();
        // A laid street along z = 3 from x = 12 to x = 1, turning into the beacon's ring at (1, 2). Straight
        // across costs 10 ordinary cells; three cells out to the street and along it is cheaper.
        for (int x = 1; x <= 12; x++) {
            grid.path(x, 3);
        }
        grid.path(1, 2);
        List<Paths.Column> route = route(grid, 12, 0);
        assertConnected(route);
        long onPath = route.stream().filter(c -> grid.isPath(c.x(), c.z())).count();
        assertTrue(onPath >= 8, "the route uses the street rather than cutting across: " + route);
    }

    @Test
    @DisplayName("The node cap stops a search that would run too long")
    void respectsNodeCap() {
        Grid grid = new Grid();
        List<Paths.Column> capped = Paths.route(grid, 18, 18, 0, 0, -20, -20, 20, 20, 5);
        assertTrue(capped.isEmpty());
        assertFalse(Paths.route(grid, 18, 18, 0, 0, -20, -20, 20, 20, 20_000).isEmpty());
    }

    @Test
    @DisplayName("The route stays inside the bounds")
    void staysInBounds() {
        Grid grid = new Grid();
        for (int z = -20; z <= 20; z++) {
            if (z != 20) {
                grid.block(6, z);
            }
        }
        List<Paths.Column> route = Paths.route(grid, 10, 0, 0, 0, -20, -20, 20, 20);
        assertFalse(route.isEmpty());
        for (Paths.Column column : route) {
            assertTrue(Math.abs(column.x()) <= 20 && Math.abs(column.z()) <= 20);
        }
        // Without the gap at z = 20 the wall spans the bounds and nothing gets through.
        grid.block(6, 20);
        assertTrue(Paths.route(grid, 10, 0, 0, 0, -20, -20, 20, 20).isEmpty());
    }

    @Test
    @DisplayName("Routing is deterministic")
    void deterministic() {
        Grid first = new Grid().block(5, 0).block(5, 1).block(5, -1).height(8, 4, 65);
        Grid second = new Grid().block(5, 0).block(5, 1).block(5, -1).height(8, 4, 65);
        List<Paths.Column> a = route(first, 12, 7);
        List<Paths.Column> b = route(second, 12, 7);
        assertEquals(a, b);
        assertEquals(a, route(first, 12, 7));
    }

    @Test
    @DisplayName("Packing a column round-trips negative coordinates")
    void packRoundTrip() {
        long packed = Paths.pack(-30_000_000, 29_999_999);
        assertEquals(-30_000_000, Paths.unpackX(packed));
        assertEquals(29_999_999, Paths.unpackZ(packed));
    }
}
