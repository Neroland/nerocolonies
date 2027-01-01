package za.co.neroland.nerocolonies.colony.streets;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;

import za.co.neroland.nerocolonies.colony.Paths;

/**
 * One block a colony wants to stand, or has standing, as part of its streets.
 *
 * @param part  what it is
 * @param pos   where, as a packed block position
 * @param turn  for a stair, the way it climbs ({@link Turn}); {@link Turn#FLAT} for boards; for track, the
 *              number of its {@link TrackShape}; for a sign or a stop, the way it faces
 * @param about for a sign, the packed position of the building it names, else 0
 */
public record Piece(StreetPart part, long pos, int turn, long about) {

    public static final Codec<Piece> CODEC = RecordCodecBuilder.create(in -> in.group(
            StreetPart.CODEC.fieldOf("part").forGetter(Piece::part),
            Codec.LONG.fieldOf("pos").forGetter(Piece::pos),
            Codec.INT.optionalFieldOf("turn", Turn.FLAT).forGetter(Piece::turn),
            Codec.LONG.optionalFieldOf("about", 0L).forGetter(Piece::about)
    ).apply(in, Piece::new));

    /** As {@link #about} of a {@link StreetPart#DECK}: it is laid in stone, as part of a stairway. */
    public static final long STONE = 1L;

    public Piece(StreetPart part, long pos, int turn) {
        this(part, pos, turn, 0L);
    }

    public BlockPos at() {
        return BlockPos.of(this.pos);
    }

    /** The packed column this block stands in. */
    public long column() {
        return Paths.pack(BlockPos.getX(this.pos), BlockPos.getZ(this.pos));
    }

    /** Whether this block is a stair or a ramp. */
    public boolean climbs() {
        return switch (this.part) {
            case STEP -> true;
            case DECK -> this.turn != Turn.FLAT;
            case TRACK -> TrackShape.byNumber(this.turn).ramp();
            default -> false;
        };
    }

    public boolean stone() {
        return this.part == StreetPart.DECK && this.about == STONE;
    }
}
