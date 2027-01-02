package za.co.neroland.nerocolonies.colony.walls;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.LongStream;

import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;

/**
 * One block a colony wants to stand, or has standing, as part of a wall.
 *
 * @param pos  where, as a packed block position
 * @param turn for a stair, the way it climbs; for a gate, the way into the colony; for a ladder, the way it faces
 */
public record WallPiece(WallPart part, long pos, int turn, WallGrade grade) {

    /** Saved as two numbers a block, because a long wall has thousands. */
    static final Codec<Map<Long, WallPiece>> MAP_CODEC = Codec.LONG_STREAM.xmap(WallPiece::read, WallPiece::write);

    public BlockPos at() {
        return BlockPos.of(this.pos);
    }

    private long packed() {
        return this.part.ordinal() | (long) (this.turn & 3) << 8 | (long) this.grade.ordinal() << 16;
    }

    private static Map<Long, WallPiece> read(LongStream stream) {
        long[] numbers = stream.toArray();
        Map<Long, WallPiece> out = new LinkedHashMap<>();
        for (int i = 0; i + 1 < numbers.length; i += 2) {
            long about = numbers[i + 1];
            out.put(numbers[i], new WallPiece(WallPart.byNumber((int) (about & 255)), numbers[i],
                    (int) (about >> 8) & 3, WallGrade.byNumber((int) (about >> 16) & 255)));
        }
        return out;
    }

    private static LongStream write(Map<Long, WallPiece> pieces) {
        Collection<WallPiece> all = pieces.values();
        long[] numbers = new long[all.size() * 2];
        int i = 0;
        for (WallPiece piece : all) {
            numbers[i++] = piece.pos();
            numbers[i++] = piece.packed();
        }
        return LongStream.of(numbers);
    }
}
