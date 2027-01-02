package za.co.neroland.nerocolonies.colony.mine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

import com.mojang.serialization.JsonOps;

import net.minecraft.core.BlockPos;

import za.co.neroland.nerocolonies.colony.mine.MineLayout.Cell;
import za.co.neroland.nerocolonies.colony.mine.MineLayout.Fitting;
import za.co.neroland.nerocolonies.colony.mine.MineRules.Result;
import za.co.neroland.nerocolonies.colony.mine.MineRules.State;

/** Digs whole mines on a grid of numbers. */
class MineRulesTest {

    /** A world of one rule, with what was changed on top. Blocks are counted, so none may appear or vanish. */
    private static final class Grid implements MineWorld {

        private final Function<Cell, Kind> ground;
        private final Map<Long, Kind> changed = new HashMap<>();
        private final Set<Long> fittings = new HashSet<>();
        final Mine mine;
        int fill = 200;
        int opened;
        int closed;
        int tools = 9;
        int supports = Integer.MAX_VALUE;
        int claim = 1000;
        Cell lived;

        Grid(Mine mine, Function<Cell, Kind> ground) {
            this.mine = mine;
            this.ground = ground;
        }

        @Override
        public Kind kind(Cell cell) {
            return this.changed.getOrDefault(cell.key(), this.ground.apply(cell));
        }

        @Override
        public boolean livedIn(Cell cell) {
            return cell.equals(this.lived);
        }

        @Override
        public boolean allowed(Cell cell) {
            return Math.abs(cell.x()) < this.claim && Math.abs(cell.z()) < this.claim;
        }

        @Override
        public int fill(int most) {
            return Math.min(most, this.fill);
        }

        @Override
        public void close(Cell cell) {
            assertTrue(this.fill > 0);
            this.fill--;
            this.closed++;
            this.changed.put(cell.key(), Kind.SOLID);
        }

        @Override
        public void open(Cell cell) {
            Kind kind = kind(cell);
            assertFalse(kind == Kind.FIXED || kind == Kind.CRYSTAL || kind == Kind.UNKNOWN, "dug " + kind);
            if (kind == Kind.SOLID) {
                this.fill++;
                this.opened++;
            }
            this.changed.put(cell.key(), Kind.OPEN);
        }

        @Override
        public Fit fit(Fitting fitting) {
            if (this.supports <= 0) {
                return Fit.NO_SUPPORT;
            }
            this.supports--;
            this.fittings.add(fitting.cell().key());
            return Fit.BUILT;
        }

        @Override
        public boolean payTool() {
            return this.tools-- > 0;
        }

        @Override
        public void found(Mine.Found found, Cell cell, int direction) {
            MineRules.note(this.mine, found, cell, direction);
        }
    }

    private static Mine mine(int depth) {
        return new Mine(new UUID(1, 2), new BlockPos(0, 64, 0), depth);
    }

    private static MineWorld.Kind solid(Cell cell) {
        return cell.y() > 0 ? MineWorld.Kind.OPEN : MineWorld.Kind.SOLID;
    }

    private static int dig(Mine mine, Grid grid, int segments, boolean check) {
        Set<Long> mined = MineRules.mined(mine, segments);
        int steps = 0;
        while (MineRules.job(mine, segments).state().ordinal() < State.DONE.ordinal()) {
            Result result = MineRules.step(mine, grid, mined, segments, 3);
            if (result == Result.FINISHED) {
                break;
            }
            assertTrue(result == Result.WORKED || result == Result.PASSED, result + " after " + steps);
            assertTrue(++steps < 20_000);
            if (check && steps % 7 == 0) {
                tight(grid, mined);
            }
        }
        tight(grid, mined);
        assertEquals(mined, MineRules.mined(mine, segments), "what is open can be worked out again");
        return steps;
    }

    /** Nothing but solid ground around every open cell, and no loose sand over one. */
    private static void tight(Grid grid, Set<Long> mined) {
        for (int y = 0; y > -60; y--) {
            for (int x = -45; x <= 45; x++) {
                for (int z = -45; z <= 45; z++) {
                    Cell cell = new Cell(x, y, z);
                    if (!mined.contains(cell.key())) {
                        continue;
                    }
                    for (int[] side : new int[][] {{0, 1, 0}, {0, -1, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1},
                            {0, 0, -1}}) {
                        Cell next = cell.plus(side[0], side[1], side[2]);
                        if (next.y() > 0 || mined.contains(next.key())) {
                            continue;
                        }
                        MineWorld.Kind kind = grid.kind(next);
                        assertFalse(kind == MineWorld.Kind.OPEN || kind == MineWorld.Kind.FLUID
                                || kind == MineWorld.Kind.FALLING && side[1] > 0, kind + " at " + next);
                    }
                }
            }
        }
    }

    @Test
    void solidGroundGivesTheWholeLevel() {
        Mine mine = mine(24);
        Grid grid = new Grid(mine, MineRulesTest::solid);
        dig(mine, grid, 4, false);
        assertEquals(State.DONE, MineRules.job(mine, 4).state());
        assertEquals(List.of(0, 24), mine.stops());
        assertEquals(0, grid.closed);
        assertEquals(grid.opened, mine.dug());
        assertTrue(mine.finds().isEmpty());
        // A better Mine Head only adds to the end.
        assertEquals(State.LEVEL, MineRules.job(mine, 6).state());
        dig(mine, grid, 6, false);
        // A deeper level uses the same shaft.
        mine.depth = 40;
        dig(mine, grid, 6, false);
        assertEquals(List.of(0, 24, 40), mine.stops());
    }

    @Test
    void nothingEverGetsInWhateverTheGround() {
        for (long seed = 0; seed < 12; seed++) {
            long salt = seed;
            Function<Cell, MineWorld.Kind> ground = cell -> {
                if (cell.y() > 0) {
                    return MineWorld.Kind.OPEN;
                }
                // Blobs of four blocks, so there are real caves and lakes.
                long blob = (cell.x() >> 2) * 73856093L ^ (cell.y() >> 2) * 19349663L ^ (cell.z() >> 2) * 83492791L;
                int roll = new Random(blob * 31 + salt).nextInt(100);
                return roll < 12 ? MineWorld.Kind.FLUID : roll < 26 ? MineWorld.Kind.OPEN
                        : roll < 38 ? MineWorld.Kind.FALLING : roll < 44 ? MineWorld.Kind.WANTED
                        : roll < 48 ? MineWorld.Kind.ORE : roll < 49 && cell.y() < -12 ? MineWorld.Kind.CRYSTAL
                        : roll < 50 && cell.y() < -12 ? MineWorld.Kind.FIXED : MineWorld.Kind.SOLID;
            };
            Mine mine = mine(24);
            Grid grid = new Grid(mine, ground);
            grid.fill = 100_000;
            dig(mine, grid, 4, seed < 3);
        }
    }

    @Test
    void waitsForWhatItNeeds() {
        Mine mine = mine(16);
        Grid grid = new Grid(mine, cell -> cell.y() > 0 ? MineWorld.Kind.OPEN
                : cell.x() == 2 && cell.y() == -2 ? MineWorld.Kind.FLUID : MineWorld.Kind.SOLID);
        grid.supports = 0;
        Set<Long> mined = MineRules.mined(mine, 4);
        assertEquals(Result.NO_SUPPORT, MineRules.step(mine, grid, mined, 4, 1));
        grid.supports = 1000;
        grid.fill = 0;
        Result result;
        do {
            result = MineRules.step(mine, grid, mined, 4, 1);
            grid.fill = 0;
        } while (result == Result.WORKED);
        assertEquals(Result.NO_FILL, result);
        grid.fill = 3;
        assertEquals(Result.WORKED, MineRules.step(mine, grid, mined, 4, 1));
    }

    @Test
    void deepShaftsNeedGoodTools() {
        Mine mine = mine(64);
        Grid grid = new Grid(mine, MineRulesTest::solid);
        grid.tools = 0;
        Set<Long> mined = MineRules.mined(mine, 9);
        Result result;
        do {
            result = MineRules.step(mine, grid, mined, 9, 1);
        } while (result == Result.WORKED || result == Result.PASSED);
        assertEquals(Result.NO_TOOL, result);
        assertEquals(48, mine.shaftDepth());
    }

    @Test
    void closesACaveAndOpensItWhenAsked() {
        Mine mine = mine(16);
        // A hall behind the end of the front tunnel's first segment.
        Grid grid = new Grid(mine, cell -> cell.y() > 0 || cell.z() >= 4 && cell.z() <= 9 && cell.x() >= 2
                && cell.x() <= 8 && cell.y() >= -15 && cell.y() <= -11 ? MineWorld.Kind.OPEN : MineWorld.Kind.SOLID);
        dig(mine, grid, 4, false);
        assertEquals(1, mine.finds().size());
        Mine.Find find = mine.finds().get(0);
        assertEquals(Mine.Found.CAVE, find.found());
        assertEquals(16, find.depth());
        assertEquals(MineRules.Opening.OPENED,
                MineRules.openFind(mine, grid, MineRules.mined(mine, 4), find));
        Mine.Find opened = mine.find(find.id());
        assertNotNull(opened);
        assertTrue(opened.opened());
    }

    /** A tunnel that goes on through a cave leaves posts where the cave was met. */
    @Test
    void opensACaveBesideATunnelThatWentThroughIt() {
        Mine mine = mine(16);
        Grid grid = new Grid(mine, cell -> cell.y() > 0 || cell.x() >= 9 && cell.x() <= 16 && Math.abs(cell.z()) <= 4
                && cell.y() >= -15 && cell.y() <= -11 ? MineWorld.Kind.OPEN : MineWorld.Kind.SOLID);
        dig(mine, grid, 4, false);
        grid.fittings.forEach(key -> grid.changed.put(key, MineWorld.Kind.FIXED));
        Mine.Find find = mine.finds().get(0);
        int opened = grid.opened;
        assertEquals(MineRules.Opening.OPENED, MineRules.openFind(mine, grid, MineRules.mined(mine, 4), find));
        assertTrue(grid.opened > opened && grid.opened <= opened + 8);
    }

    @Test
    void keepsOutOfRoomsAndForeignGround() {
        Mine mine = mine(16);
        Grid grid = new Grid(mine, cell -> cell.y() > 0 || cell.equals(new Cell(5, -14, 0)) ? MineWorld.Kind.OPEN
                : MineWorld.Kind.SOLID);
        grid.lived = new Cell(5, -14, 0);
        grid.claim = 9;
        dig(mine, grid, 4, false);
        assertEquals(State.DONE, MineRules.job(mine, 4).state());
        assertEquals(0, mine.level(16).endSegment(2));
        assertEquals(1, mine.level(16).endSegment(0));
        assertEquals(0, grid.closed);
    }

    @Test
    void savesAndLoads() {
        Mine mine = mine(24);
        Grid grid = new Grid(mine, MineRulesTest::solid);
        Set<Long> mined = MineRules.mined(mine, 4);
        for (int i = 0; i < 700; i++) {
            MineRules.step(mine, grid, mined, 4, 1);
        }
        MineRules.note(mine, Mine.Found.CRYSTAL, new Cell(4, -20, 9), 2);
        var json = Mine.CODEC.encodeStart(JsonOps.INSTANCE, mine).getOrThrow();
        Mine back = Mine.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        assertEquals(MineRules.mined(mine, 4), MineRules.mined(back, 4));
        assertEquals(MineRules.job(mine, 4), MineRules.job(back, 4));
        assertEquals(mine.finds(), back.finds());
        assertEquals(mine.dug(), back.dug());
    }
}
