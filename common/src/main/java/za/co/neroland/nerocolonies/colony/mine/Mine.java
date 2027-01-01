package za.co.neroland.nerocolonies.colony.mine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.mine.MineLayout.Cell;
import za.co.neroland.nerocolonies.data.LenientCodecs;

/**
 * One colony's Deep Mine as it is saved (since 2.0.0): where its shaft is, what the colony chose, and how far the
 * work got. Everything else follows from {@link MineLayout}. No player in it.
 */
public final class Mine {

    /** What Miners can break into. */
    public enum Found {
        CAVE, CRYSTAL;

        static final Codec<Found> CODEC = Codec.STRING.xmap(
                text -> "crystal".equals(text) ? CRYSTAL : CAVE, Found::id);

        public String id() {
            return this == CRYSTAL ? "crystal" : "cave";
        }
    }

    /** A cave or crystal pocket behind a closed wall. {@code direction}: the way from the tunnel into it. */
    public record Find(int id, Found found, int depth, Cell cell, int direction, boolean opened) {

        static final Codec<Find> CODEC = RecordCodecBuilder.create(in -> in.group(
                Codec.INT.fieldOf("id").forGetter(Find::id),
                Found.CODEC.fieldOf("found").forGetter(Find::found),
                Codec.INT.fieldOf("depth").forGetter(Find::depth),
                Codec.INT.fieldOf("x").forGetter(f -> f.cell().x()),
                Codec.INT.fieldOf("y").forGetter(f -> f.cell().y()),
                Codec.INT.fieldOf("z").forGetter(f -> f.cell().z()),
                Codec.INT.optionalFieldOf("direction", 0).forGetter(Find::direction),
                Codec.BOOL.optionalFieldOf("opened", false).forGetter(Find::opened)
        ).apply(in, (id, found, depth, x, y, z, direction, opened) ->
                new Find(id, found, depth, new Cell(x, y, z), direction & 3, opened)));

        Find asOpened() {
            return new Find(this.id, this.found, this.depth, this.cell, this.direction, true);
        }

        Find at(Cell better, int way) {
            return new Find(this.id, this.found, this.depth, better, way, this.opened);
        }
    }

    /** How far one level is dug. */
    public static final class Level {

        static final Codec<Level> CODEC = RecordCodecBuilder.create(in -> in.group(
                Codec.INT.fieldOf("depth").forGetter(l -> l.depth),
                Codec.INT.optionalFieldOf("section", 0).forGetter(l -> l.section),
                Codec.INT.optionalFieldOf("step", 0).forGetter(l -> l.step),
                Codec.INT.listOf().optionalFieldOf("ends", List.of()).forGetter(l -> Arrays.stream(l.ends).boxed()
                        .toList())
        ).apply(in, Level::new));

        final int depth;
        int section;
        int step;
        /** Where a tunnel had to stop, by direction: segment times 1000 plus the cells dug there, or -1. */
        final int[] ends = {-1, -1, -1, -1};

        Level(int depth) {
            this(depth, 0, 0, List.of());
        }

        private Level(int depth, int section, int step, List<Integer> ends) {
            this.depth = depth;
            this.section = Math.max(0, section);
            this.step = Math.max(0, step);
            for (int i = 0; i < this.ends.length && i < ends.size(); i++) {
                this.ends[i] = ends.get(i);
            }
        }

        public int depth() {
            return this.depth;
        }

        /** Whether the station can be stood in. */
        public boolean reachable() {
            return this.section > 0;
        }

        /** Whether not even the station could be dug. */
        boolean givenUp() {
            return this.section == 0 && Arrays.stream(this.ends).allMatch(end -> end == 0);
        }

        /** Pieces of a tunnel that are finished, with their track. */
        public int laid(int direction) {
            int done = (this.section - 1 - direction + MineLayout.DIRECTIONS - 1) / MineLayout.DIRECTIONS;
            return this.section == 0 ? 0 : Math.min(done, endSegment(direction));
        }

        int endSegment(int direction) {
            return this.ends[direction] < 0 ? Integer.MAX_VALUE : this.ends[direction] / 1000;
        }

        /** Finished work, from 0 to 100. */
        public int percent(int segments) {
            int all = 1 + segments * MineLayout.DIRECTIONS;
            return Math.min(100, this.section * 100 / all);
        }
    }

    static final Codec<Mine> CODEC = RecordCodecBuilder.create(in -> in.group(
            Colony.UUID_CODEC.fieldOf("colony").forGetter(Mine::colony),
            BlockPos.CODEC.fieldOf("shaft").forGetter(Mine::shaft),
            Codec.INT.fieldOf("depth").forGetter(m -> m.depth),
            Identifier.CODEC.optionalFieldOf("ore").forGetter(m -> Optional.ofNullable(m.ore)),
            Codec.BOOL.optionalFieldOf("digging", true).forGetter(m -> m.digging),
            Codec.INT.optionalFieldOf("surface", 0).forGetter(m -> m.surface),
            Codec.INT.optionalFieldOf("shaft_section", 0).forGetter(m -> m.shaftSection),
            Codec.INT.optionalFieldOf("shaft_step", 0).forGetter(m -> m.shaftStep),
            Codec.BOOL.optionalFieldOf("shaft_blocked", false).forGetter(m -> m.shaftBlocked),
            Codec.INT.optionalFieldOf("tools", 0).forGetter(m -> m.tools),
            LenientCodecs.list(Level.CODEC, "mine level").optionalFieldOf("levels", List.of())
                    .forGetter(m -> m.levels),
            LenientCodecs.list(Find.CODEC, "mine find").optionalFieldOf("finds", List.of())
                    .forGetter(m -> m.finds),
            Codec.INT.optionalFieldOf("next_find", 1).forGetter(m -> m.nextFind),
            Codec.LONG.optionalFieldOf("dug", 0L).forGetter(m -> m.dug),
            Codec.INT.optionalFieldOf("owed", 0).forGetter(m -> m.owed)
    ).apply(in, Mine::new));

    private final UUID colony;
    private final BlockPos shaft;
    int depth;
    @Nullable
    Identifier ore;
    boolean digging;
    /** Parts of the headframe that stand. */
    int surface;
    int shaftSection;
    int shaftStep;
    /** Whether the shaft met something it may not dig. */
    boolean shaftBlocked;
    int tools;
    final List<Level> levels;
    final List<Find> finds;
    int nextFind;
    long dug;
    /** Work the Miners were due while the mine was not loaded. */
    int owed;

    Mine(UUID colony, BlockPos shaft, int depth) {
        this(colony, shaft, depth, Optional.empty(), true, 0, 0, 0, false, 0, List.of(), List.of(), 1, 0L, 0);
    }

    private Mine(UUID colony, BlockPos shaft, int depth, Optional<Identifier> ore, boolean digging, int surface,
            int shaftSection, int shaftStep, boolean shaftBlocked, int tools, List<Level> levels, List<Find> finds,
            int nextFind, long dug, int owed) {
        this.colony = colony;
        this.shaft = shaft.immutable();
        this.depth = depth;
        this.ore = ore.orElse(null);
        this.digging = digging;
        this.surface = Math.max(0, surface);
        this.shaftSection = Math.max(0, shaftSection);
        this.shaftStep = Math.max(0, shaftStep);
        this.shaftBlocked = shaftBlocked;
        this.tools = Math.max(0, tools);
        this.levels = new ArrayList<>(levels);
        this.finds = new ArrayList<>(finds);
        this.nextFind = Math.max(1, nextFind);
        this.dug = Math.max(0L, dug);
        this.owed = Math.max(0, owed);
    }

    public UUID colony() {
        return this.colony;
    }

    /** The ground block in the middle of the shaft's mouth. */
    public BlockPos shaft() {
        return this.shaft;
    }

    public int depth() {
        return this.depth;
    }

    @Nullable
    public Identifier ore() {
        return this.ore;
    }

    public boolean digging() {
        return this.digging;
    }

    public List<Level> levels() {
        return List.copyOf(this.levels);
    }

    public List<Find> finds() {
        return List.copyOf(this.finds);
    }

    public long dug() {
        return this.dug;
    }

    /** How far down the shaft is open, also through a piece that is not done. */
    public int deepest() {
        List<Integer> stops = stops();
        return Math.max(shaftDepth(), stops.get(stops.size() - 1));
    }

    /** How deep the shaft is open, in blocks. */
    public int shaftDepth() {
        return this.shaftSection * MineLayout.STEP;
    }

    @Nullable
    public Level level(int atDepth) {
        for (Level level : this.levels) {
            if (level.depth == atDepth) {
                return level;
            }
        }
        return null;
    }

    @Nullable
    public Find find(int id) {
        return this.finds.stream().filter(find -> find.id() == id).findFirst().orElse(null);
    }

    /** The world position of a cell. */
    public BlockPos pos(Cell cell) {
        return this.shaft.offset(cell.x(), cell.y(), cell.z());
    }

    public Cell cell(BlockPos pos) {
        return new Cell(pos.getX() - this.shaft.getX(), pos.getY() - this.shaft.getY(),
                pos.getZ() - this.shaft.getZ());
    }

    /**
     * Where the lift can stop, as depths from the surface down: the surface, every level with a station, and the
     * bottom of a shaft that is still being dug (a whole row below it is open).
     */
    public List<Integer> stops() {
        List<Integer> out = new ArrayList<>();
        out.add(0);
        for (Level level : this.levels) {
            if (level.reachable()) {
                out.add(level.depth);
            }
        }
        if (shaftDepth() >= this.depth && !out.contains(this.depth)) {
            out.add(this.depth); // the Miners dig its station from the lift
        }
        int bottom = this.shaftSection * MineLayout.STEP + openRows();
        if (bottom >= 3 && !out.contains(bottom)) {
            out.add(bottom);
        }
        out.sort(Integer::compare);
        return out;
    }

    /** Rows of the shaft piece under way that are open from wall to wall. */
    private int openRows() {
        if (this.shaftStep == 0) {
            return 0;
        }
        List<Cell> cells = MineLayout.shaft(this.shaftSection).cells();
        int top = -this.shaftSection * MineLayout.STEP;
        int lowest = this.shaftStep >= cells.size() ? top - MineLayout.STEP : cells.get(this.shaftStep).y();
        return top - lowest;
    }
}
