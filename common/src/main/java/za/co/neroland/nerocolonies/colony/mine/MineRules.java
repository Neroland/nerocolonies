package za.co.neroland.nerocolonies.colony.mine;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.mine.MineLayout.Cell;
import za.co.neroland.nerocolonies.colony.mine.MineLayout.Fitting;
import za.co.neroland.nerocolonies.colony.mine.MineLayout.Section;
import za.co.neroland.nerocolonies.colony.mine.MineWorld.Kind;

/**
 * How a Deep Mine is dug, one cell at a time (since 2.0.0). No world in here: everything goes through
 * {@link MineWorld}.
 *
 * <p>The one promise: a cell is opened only once every cell around it is either part of the mine already or a
 * solid block. Water, lava, caves and loose sand above are closed with a plain block from storage first, so
 * nothing ever runs, falls or walks in. Ore in the walls is taken and replaced in the same move.
 */
public final class MineRules {

    /** Most ore blocks taken out of the walls of one section. */
    public static final int ORES_PER_SECTION = 12;
    /** Open cells behind a wall that make it worth telling about. */
    static final int CAVE_SIZE = 12;
    /** How far beside a find its wall may be opened when the way straight ahead is blocked. */
    private static final int BESIDE_FIND = 5;
    /** Two finds closer than this are one. */
    static final int SAME_FIND = 12;
    static final int MAX_FINDS = 16;
    private static final int[][] SIDES = {{0, 1, 0}, {0, -1, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}};

    /** What the next step of work is, or why there is none. */
    public enum State {
        SURFACE, SHAFT, LEVEL,
        /** The level asked for is dug out. */
        DONE,
        /** The shaft met something it may not dig. */
        BLOCKED
    }

    /** How a step went. */
    public enum Result {
        WORKED,
        /** Nothing to do there; no work spent. */
        PASSED, NO_FILL, NO_SUPPORT, NO_LIGHT, NO_TOOL,
        /** Something is in the way for now: not loaded, or somebody stands there. */
        WAIT, FINISHED
    }

    /** What is worked on next: the cell, and how deep the Miners stand for it. */
    public record Job(State state, int depth, @Nullable Cell cell) {
    }

    private MineRules() {
    }

    // --- what comes next ------------------------------------------------------

    /** What the mine does next. The level asked for is added to the mine when its turn comes. */
    public static Job job(Mine mine, int segments) {
        List<Fitting> surface = MineLayout.surface();
        if (mine.surface < surface.size()) {
            return new Job(State.SURFACE, 0, surface.get(mine.surface).cell());
        }
        if (mine.shaftDepth() < mine.depth) {
            if (mine.shaftBlocked) {
                return new Job(State.BLOCKED, 0, null);
            }
            List<Integer> stops = mine.stops();
            return new Job(State.SHAFT, stops.get(stops.size() - 1),
                    target(MineLayout.shaft(mine.shaftSection), mine.shaftStep));
        }
        Mine.Level level = mine.level(mine.depth);
        if (level == null) {
            return mine.levels.size() >= MineLayout.MAX_LEVELS ? new Job(State.BLOCKED, 0, null)
                    : new Job(State.LEVEL, mine.depth, MineLayout.level(mine.depth, 0).get(0).cells().get(0));
        }
        if (level.givenUp()) {
            return new Job(State.BLOCKED, 0, null);
        }
        List<Section> sections = MineLayout.level(mine.depth, segments);
        for (int i = level.section; i < sections.size(); i++) {
            Section section = sections.get(i);
            if (!skipped(level, section)) {
                return new Job(State.LEVEL, mine.depth, target(section, i == level.section ? level.step : 0));
            }
        }
        return new Job(State.DONE, mine.depth, null);
    }

    private static Cell target(Section section, int step) {
        int cells = section.cells().size();
        if (step < cells) {
            return section.cells().get(step);
        }
        int part = Math.min(step - cells, section.fittings().size() - 1);
        return part < 0 ? section.cells().get(cells - 1) : section.fittings().get(part).cell();
    }

    private static boolean skipped(Mine.Level level, Section section) {
        return section.direction() >= 0 && section.index() >= level.endSegment(section.direction());
    }

    // --- one step -------------------------------------------------------------

    /**
     * Does the next step.
     *
     * @param mined every cell of the mine that is open, kept up to date here (see {@link #mined})
     * @param reach how far into the walls the Miners look for the ore the colony wants
     */
    public static Result step(Mine mine, MineWorld world, Set<Long> mined, int segments, int reach) {
        List<Fitting> surface = MineLayout.surface();
        if (mine.surface < surface.size()) {
            Result result = fit(world, surface.get(mine.surface));
            if (result == Result.WORKED) {
                mine.surface++;
            }
            return result;
        }
        if (mine.shaftDepth() < mine.depth) {
            return shaftStep(mine, world, mined, reach);
        }
        Mine.Level level = mine.level(mine.depth);
        if (level == null) {
            if (mine.levels.size() >= MineLayout.MAX_LEVELS) {
                return Result.FINISHED;
            }
            level = new Mine.Level(mine.depth);
            mine.levels.add(level);
        }
        return levelStep(mine, level, world, mined, segments, reach);
    }

    private static Result shaftStep(Mine mine, MineWorld world, Set<Long> mined, int reach) {
        if (mine.shaftBlocked) {
            return Result.FINISHED;
        }
        int needed = MineLayout.toolsNeeded((mine.shaftSection + 1) * MineLayout.STEP);
        if (mine.tools < needed) {
            if (!world.payTool()) {
                return Result.NO_TOOL;
            }
            mine.tools++;
        }
        Section section = MineLayout.shaft(mine.shaftSection);
        int[] step = {mine.shaftStep};
        Result result = sectionStep(mine, section, step, world, mined, reach);
        mine.shaftStep = step[0];
        if (result == Result.FINISHED) {
            mine.shaftBlocked = true;
        } else if (mine.shaftStep >= section.steps()) {
            mine.shaftSection++;
            mine.shaftStep = 0;
        }
        return result;
    }

    private static Result levelStep(Mine mine, Mine.Level level, MineWorld world, Set<Long> mined, int segments,
            int reach) {
        List<Section> sections = MineLayout.level(level.depth, segments);
        if (level.givenUp()) {
            return Result.FINISHED;
        }
        while (level.section < sections.size() && skipped(level, sections.get(level.section))) {
            level.section++;
            level.step = 0;
        }
        if (level.section >= sections.size()) {
            return Result.FINISHED;
        }
        Section section = sections.get(level.section);
        int direction = section.direction();
        if (level.step == 0 && direction >= 0 && !section.cells().stream().allMatch(world::allowed)) {
            level.ends[direction] = section.index() * 1000;
            return Result.PASSED;
        }
        int[] step = {level.step};
        Result result = sectionStep(mine, section, step, world, mined, reach);
        level.step = step[0];
        if (result == Result.FINISHED) {
            if (direction < 0) {
                java.util.Arrays.fill(level.ends, 0); // no room for a station here: the level is given up
                return Result.FINISHED;
            }
            level.ends[direction] = section.index() * 1000 + Math.min(999, level.step);
            level.section++;
            level.step = 0;
            return Result.PASSED;
        }
        if (level.step >= section.steps()) {
            level.section++;
            level.step = 0;
        }
        return result;
    }

    /** One step of a section. FINISHED means it met something that ends it. */
    private static Result sectionStep(Mine mine, Section section, int[] step, MineWorld world, Set<Long> mined,
            int reach) {
        int cells = section.cells().size();
        if (step[0] < cells) {
            Cell cell = section.cells().get(step[0]);
            Result result = openCell(world, mined, cell, section.direction());
            if (result == Result.WORKED || result == Result.PASSED) {
                mined.add(cell.key());
                step[0]++;
                if (result == Result.WORKED) {
                    mine.dug++;
                }
            }
            return result;
        }
        int part = step[0] - cells;
        if (part < section.fittings().size()) {
            Result result = fit(world, section.fittings().get(part));
            if (result == Result.WORKED) {
                step[0]++;
            }
            return result;
        }
        int taken = takeOres(world, mined, section, reach);
        mine.dug += taken;
        step[0]++;
        return taken > 0 ? Result.WORKED : Result.PASSED;
    }

    private static Result fit(MineWorld world, Fitting fitting) {
        return switch (world.fit(fitting)) {
            case BUILT -> Result.WORKED;
            case NO_SUPPORT -> Result.NO_SUPPORT;
            case NO_LIGHT -> Result.NO_LIGHT;
        };
    }

    /**
     * Opens one cell after closing everything around it that is not solid.
     *
     * @return WORKED, PASSED (it was open and safe already), NO_FILL, WAIT, or FINISHED when it may not be dug
     */
    static Result openCell(MineWorld world, Set<Long> mined, Cell cell, int direction) {
        Kind kind = world.kind(cell);
        if (kind == Kind.UNKNOWN) {
            return Result.WAIT;
        }
        if (kind == Kind.CRYSTAL) {
            world.found(Mine.Found.CRYSTAL, cell, Math.max(0, direction));
            return Result.FINISHED;
        }
        if (kind == Kind.FIXED || kind == Kind.OPEN && world.livedIn(cell)) {
            return Result.FINISHED;
        }
        List<Cell> close = new ArrayList<>();
        Cell cave = null;
        for (int[] side : SIDES) {
            Cell next = cell.plus(side[0], side[1], side[2]);
            if (next.y() > 0 || mined.contains(next.key())) {
                continue; // the sky over the shaft, or the mine itself
            }
            switch (world.kind(next)) {
                case UNKNOWN -> {
                    return Result.WAIT;
                }
                case FLUID -> {
                    if (world.livedIn(next)) {
                        return Result.FINISHED;
                    }
                    close.add(next);
                }
                case FALLING -> {
                    if (side[1] > 0) {
                        close.add(next);
                    }
                }
                case OPEN -> {
                    if (world.livedIn(next)) {
                        return Result.FINISHED;
                    }
                    close.add(next);
                    if (side[1] == 0 || side[1] > 0 && cave == null) {
                        cave = next; // never one below the floor: opening it would leave a hole to fall in
                    }
                }
                default -> {
                }
            }
        }
        if (!close.isEmpty() && world.fill(close.size()) < close.size()) {
            return Result.NO_FILL;
        }
        if (cave != null && roomBehind(world, mined, cave)) {
            world.found(Mine.Found.CAVE, cave, way(cell, cave, direction));
        }
        for (Cell hole : close) {
            world.close(hole);
        }
        if (kind == Kind.OPEN && close.isEmpty()) {
            return Result.PASSED;
        }
        world.open(cell);
        return Result.WORKED;
    }

    /** The direction that leads from one cell to the one beside it. */
    private static int way(Cell from, Cell to, int otherwise) {
        for (int dir = 0; dir < MineLayout.DIRECTIONS; dir++) {
            if (to.x() - from.x() == MineLayout.dirX(dir) && to.z() - from.z() == MineLayout.dirZ(dir)) {
                return dir;
            }
        }
        return Math.max(0, otherwise);
    }

    /** Whether the hole is a cave and not just a gap: enough open cells hang together behind it. */
    static boolean roomBehind(MineWorld world, Set<Long> mined, Cell start) {
        Set<Long> seen = new HashSet<>();
        ArrayDeque<Cell> queue = new ArrayDeque<>();
        queue.add(start);
        seen.add(start.key());
        int open = 0;
        while (!queue.isEmpty() && open < CAVE_SIZE) {
            Cell cell = queue.poll();
            open++;
            for (int[] side : SIDES) {
                Cell next = cell.plus(side[0], side[1], side[2]);
                if (!mined.contains(next.key()) && seen.add(next.key()) && world.kind(next) == Kind.OPEN) {
                    queue.add(next);
                }
            }
        }
        return open >= CAVE_SIZE;
    }

    /**
     * Takes ore out of the walls: any ore that shows, and the ore the colony wants a little further in. Each one is
     * replaced with a plain block at once, so the walls stay closed.
     *
     * @return how many were taken
     */
    private static int takeOres(MineWorld world, Set<Long> mined, Section section, int reach) {
        Set<Long> own = new HashSet<>();
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;
        for (Cell cell : section.cells()) {
            own.add(cell.key());
            minX = Math.min(minX, cell.x());
            minY = Math.min(minY, cell.y());
            minZ = Math.min(minZ, cell.z());
            maxX = Math.max(maxX, cell.x());
            maxY = Math.max(maxY, cell.y());
            maxZ = Math.max(maxZ, cell.z());
        }
        int taken = 0;
        for (int y = maxY + reach; y >= minY - reach; y--) {
            for (int x = minX - reach; x <= maxX + reach; x++) {
                for (int z = minZ - reach; z <= maxZ + reach; z++) {
                    Cell cell = new Cell(x, y, z);
                    if (y > 0 || mined.contains(cell.key())) {
                        continue;
                    }
                    Kind kind = world.kind(cell);
                    if (kind != Kind.WANTED && kind != Kind.ORE || !world.allowed(cell)
                            || kind == Kind.ORE && !touches(own, cell)) {
                        continue;
                    }
                    if (taken >= ORES_PER_SECTION || world.fill(1) < 1) {
                        return taken;
                    }
                    world.open(cell);
                    world.close(cell);
                    taken++;
                }
            }
        }
        return taken;
    }

    private static boolean touches(Set<Long> own, Cell cell) {
        for (int[] side : SIDES) {
            if (own.contains(cell.plus(side[0], side[1], side[2]).key())) {
                return true;
            }
        }
        return false;
    }

    // --- what is open ---------------------------------------------------------

    /** Every cell the mine has opened so far, worked out again from how far the work got. */
    public static Set<Long> mined(Mine mine, int segments) {
        Set<Long> out = new HashSet<>();
        for (int i = 0; i <= mine.shaftSection; i++) {
            add(out, MineLayout.shaft(i).cells(), i < mine.shaftSection ? Integer.MAX_VALUE : mine.shaftStep);
        }
        for (Mine.Level level : mine.levels) {
            List<Section> sections = MineLayout.level(level.depth, segments);
            for (int i = 0; i < sections.size() && i <= level.section; i++) {
                Section section = sections.get(i);
                int most = i < level.section ? Integer.MAX_VALUE : level.step;
                if (section.direction() >= 0 && section.index() >= level.endSegment(section.direction())) {
                    most = section.index() > level.endSegment(section.direction()) ? 0
                            : level.ends[section.direction()] % 1000;
                }
                add(out, section.cells(), most);
            }
        }
        return out;
    }

    private static void add(Set<Long> out, List<Cell> cells, int most) {
        for (int i = 0; i < cells.size() && i < most; i++) {
            out.add(cells.get(i).key());
        }
    }

    // --- finds ----------------------------------------------------------------

    /**
     * Notes a find unless the same one is known.
     *
     * @return the find when it is new
     */
    static Mine.@Nullable Find note(Mine mine, Mine.Found found, Cell cell, int direction) {
        int depth = (int) Math.ceil((1 - cell.y()) / (double) MineLayout.STEP) * MineLayout.STEP;
        for (int i = 0; i < mine.finds.size(); i++) {
            Mine.Find known = mine.finds.get(i);
            if (known.found() == found && Math.abs(known.cell().x() - cell.x()) <= SAME_FIND
                    && Math.abs(known.cell().y() - cell.y()) <= SAME_FIND
                    && Math.abs(known.cell().z() - cell.z()) <= SAME_FIND) {
                if (!known.opened() && !doorHeight(mine, known.cell()) && doorHeight(mine, cell)) {
                    mine.finds.set(i, known.at(cell, direction)); // a wall is easier to walk through than a roof
                }
                return null;
            }
        }
        if (mine.finds.size() >= MAX_FINDS) {
            int old = -1;
            for (int i = 0; i < mine.finds.size() && old < 0; i++) {
                old = mine.finds.get(i).opened() ? i : -1;
            }
            mine.finds.remove(Math.max(0, old));
        }
        Mine.Find find = new Mine.Find(mine.nextFind++, found, depth, cell, direction, false);
        mine.finds.add(find);
        return find;
    }

    /** Whether somebody standing on a level can step through this cell. */
    private static boolean doorHeight(Mine mine, Cell cell) {
        for (Mine.Level level : mine.levels) {
            int above = cell.y() + level.depth;
            if (above == 1 || above == 2) {
                return true;
            }
        }
        return false;
    }

    /** How a wish to open a find went. */
    public enum Opening {
        OPENED, FLUID, BLOCKED, WAIT,
        /** It was met from the shaft, where nobody can step out. A level at its depth is needed first. */
        NO_LEVEL
    }

    /**
     * Opens the wall in front of a find: two blocks high and up to four deep, until there is open space. Nothing is
     * touched when a fluid, a protected block or somebody's room is in the way. Where the way straight ahead is
     * blocked (a tunnel has gone on through the cave, or a post stands there) the nearest good spot beside it is used.
     */
    public static Opening openFind(Mine mine, MineWorld world, Set<Long> mined, Mine.Find find) {
        int feet = find.cell().y();
        boolean reached = false;
        for (Mine.Level level : mine.levels) {
            int above = find.cell().y() + level.depth;
            if (level.reachable() && above >= 1 && above <= 4) {
                reached = true;
                feet = above <= 3 ? 1 - level.depth : feet;
            }
        }
        if (!reached) {
            return Opening.NO_LEVEL;
        }
        List<Cell> out = new ArrayList<>();
        Opening first = passage(world, mined, new Cell(find.cell().x(), feet, find.cell().z()), find.direction(), out);
        Opening result = first;
        for (int ring = 0; ring <= BESIDE_FIND && result == Opening.BLOCKED; ring++) {
            for (int x = -ring; x <= ring && result == Opening.BLOCKED; x++) {
                for (int z = -ring; z <= ring && result == Opening.BLOCKED; z++) {
                    Cell from = new Cell(find.cell().x() + x, feet, find.cell().z() + z);
                    if (Math.max(Math.abs(x), Math.abs(z)) != ring || !mined.contains(from.key())
                            || world.kind(from) != Kind.OPEN) {
                        continue;
                    }
                    for (int direction = 0; direction < 4 && result != Opening.OPENED; direction++) {
                        result = passage(world, mined, from, direction, out);
                    }
                    result = result == Opening.OPENED ? result : Opening.BLOCKED;
                }
            }
        }
        if (result != Opening.OPENED) {
            return first;
        }
        out.forEach(world::open);
        mine.finds.replaceAll(old -> old.id() == find.id() ? old.asOpened() : old);
        return Opening.OPENED;
    }

    /** Whether one can get through from here, and the blocks that have to go for it. */
    private static Opening passage(MineWorld world, Set<Long> mined, Cell from, int direction, List<Cell> out) {
        out.clear();
        boolean through = false;
        for (int i = 0; i < 5 && !through; i++) {
            for (int y = 1; y >= 0; y--) {
                Cell cell = new Cell(from.x() + MineLayout.dirX(direction) * i, from.y() + y,
                        from.z() + MineLayout.dirZ(direction) * i);
                Kind kind = world.kind(cell);
                if (kind == Kind.UNKNOWN) {
                    return Opening.WAIT;
                }
                if (kind == Kind.FLUID) {
                    return Opening.FLUID;
                }
                if (kind == Kind.OPEN) {
                    through |= !mined.contains(cell.key());
                    continue;
                }
                if (kind == Kind.FIXED || !world.allowed(cell)) {
                    return Opening.BLOCKED;
                }
                for (int[] side : SIDES) {
                    if (world.kind(cell.plus(side[0], side[1], side[2])) == Kind.FLUID) {
                        return Opening.FLUID;
                    }
                }
                out.add(cell);
            }
        }
        return through ? Opening.OPENED : Opening.BLOCKED;
    }
}
