package za.co.neroland.nerocolonies.colony.walls;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;

import za.co.neroland.nerocolonies.colony.Paths;
import za.co.neroland.nerocolonies.colony.streets.Turn;

/**
 * A wall as it was drawn: where it runs, on what ground and with which gates. {@link WallLayout} works out every
 * block from it, always the same ones, so the blocks themselves need no plan of their own.
 *
 * @param ring    whether it runs all the way round and the last corner joins the first
 * @param hand    +1 when the inside is on the right of the way the line runs, -1 when it is on the left
 * @param corners the corner columns in order ({@link Paths#pack}); the sides run along the grid
 * @param ground  for every usable column near the line, the first free height above the ground, as it was when
 *                the wall was drawn. A column that is missing is left open
 * @param gates   the middle columns of the gates
 */
public record Wall(int id, boolean ring, int hand, WallGrade grade, List<Long> corners, Map<Long, Integer> ground,
        List<Long> gates) {

    private static final Codec<List<Long>> LONGS = Codec.LONG_STREAM.xmap(in -> in.boxed().toList(),
            out -> out.stream().mapToLong(Long::longValue));

    private static final Codec<Map<Long, Integer>> GROUND = LONGS.xmap(Wall::unpack, Wall::pack);

    static final Codec<Wall> CODEC = RecordCodecBuilder.create(in -> in.group(
            Codec.INT.fieldOf("id").forGetter(Wall::id),
            Codec.BOOL.optionalFieldOf("ring", false).forGetter(Wall::ring),
            Codec.INT.optionalFieldOf("hand", 1).forGetter(Wall::hand),
            Codec.INT.xmap(WallGrade::byNumber, WallGrade::ordinal).optionalFieldOf("grade", WallGrade.WOOD)
                    .forGetter(Wall::grade),
            LONGS.fieldOf("corners").forGetter(Wall::corners),
            GROUND.fieldOf("ground").forGetter(Wall::ground),
            LONGS.optionalFieldOf("gates", List.of()).forGetter(Wall::gates)
    ).apply(in, Wall::new));

    /** One column on the line of the wall. */
    public record Cell(int x, int z, int turn, int inner, boolean corner) {

        long column(int along, int in) {
            return Paths.pack(this.x + Turn.dx(this.turn) * along + Turn.dx(this.inner) * in,
                    this.z + Turn.dz(this.turn) * along + Turn.dz(this.inner) * in);
        }
    }

    private static Map<Long, Integer> unpack(List<Long> packed) {
        Map<Long, Integer> out = new HashMap<>();
        for (long pos : packed) {
            out.put(Paths.pack(BlockPos.getX(pos), BlockPos.getZ(pos)), BlockPos.getY(pos));
        }
        return out;
    }

    private static List<Long> pack(Map<Long, Integer> ground) {
        List<Long> out = new ArrayList<>(ground.size());
        for (Long column : new TreeSet<>(ground.keySet())) {
            out.add(BlockPos.asLong(Paths.unpackX(column), ground.get(column), Paths.unpackZ(column)));
        }
        return out;
    }

    Wall withGrade(WallGrade to) {
        return new Wall(this.id, this.ring, this.hand, to, this.corners, this.ground, this.gates);
    }

    Wall withGates(List<Long> to) {
        return new Wall(this.id, this.ring, this.hand, this.grade, this.corners, this.ground, List.copyOf(to));
    }

    Wall withGround(Map<Long, Integer> to) {
        return new Wall(this.id, this.ring, this.hand, this.grade, this.corners, to, this.gates);
    }

    /** The columns of the line in order. A corner belongs to the side that starts there. */
    public List<Cell> cells() {
        List<Cell> out = new ArrayList<>();
        int sides = this.ring ? this.corners.size() : this.corners.size() - 1;
        int turn = 0;
        for (int side = 0; side < sides; side++) {
            long from = this.corners.get(side);
            long to = this.corners.get((side + 1) % this.corners.size());
            int x = Paths.unpackX(from);
            int z = Paths.unpackZ(from);
            turn = Turn.between(x, z, Paths.unpackX(to), Paths.unpackZ(to));
            int length = Math.max(Math.abs(Paths.unpackX(to) - x), Math.abs(Paths.unpackZ(to) - z));
            for (int step = 0; step < length; step++) {
                out.add(new Cell(x + Turn.dx(turn) * step, z + Turn.dz(turn) * step, turn, turn + this.hand & 3,
                        step == 0));
            }
        }
        if (!this.ring && !this.corners.isEmpty()) {
            long last = this.corners.get(this.corners.size() - 1);
            out.add(new Cell(Paths.unpackX(last), Paths.unpackZ(last), turn, turn + this.hand & 3, true));
        }
        return out;
    }
}
