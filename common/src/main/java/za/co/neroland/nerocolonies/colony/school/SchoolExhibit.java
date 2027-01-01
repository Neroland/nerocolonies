package za.co.neroland.nerocolonies.colony.school;

import java.util.List;
import java.util.function.BiConsumer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import za.co.neroland.nerocolonies.block.SchoolBoardBlock;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.NeranStatus;
import za.co.neroland.nerocolonies.registry.NeroColoniesBlocks;

/**
 * A lesson on show in a gallery or the demo world (since 2.0.0): an open classroom with its board, and a teacher and
 * pupils who stand and sit still. No lesson runs, nobody learns and nothing is stored.
 */
public final class SchoolExhibit {

    /** Blocks along the wall with the board. */
    public static final int WIDTH = 5;
    /** Blocks from that wall to behind the last chairs. */
    public static final int DEPTH = 6;

    /**
     * One classroom.
     *
     * @param corner the floor block at the west end of the wall with the board
     * @param looks the way the pupils look, north or south
     */
    public record Place(BlockPos corner, Direction looks) {

        /** The block {@code x} east of the corner, {@code up} over the floor and {@code back} from the wall. */
        public BlockPos at(int x, int up, int back) {
            return this.corner.offset(x, up, back * -this.looks.getStepZ());
        }

        /** Where the teacher stands. */
        public BlockPos teacher() {
            return at(3, 1, 2);
        }

        /** The chairs. */
        public List<SchoolSites.Seat> seats() {
            return List.of(new SchoolSites.Seat(at(1, 1, 3), this.looks), new SchoolSites.Seat(at(3, 1, 3), this.looks),
                    new SchoolSites.Seat(at(1, 1, 5), this.looks), new SchoolSites.Seat(at(3, 1, 5), this.looks));
        }
    }

    private SchoolExhibit() {
    }

    /** Lays the floor, the wall, the board, the shelves and the chairs. */
    public static void room(Place place, BiConsumer<BlockPos, BlockState> put) {
        Direction back = place.looks().getOpposite();
        for (int x = 0; x < WIDTH; x++) {
            boolean post = x == 0 || x == WIDTH - 1;
            Block wall = post ? Blocks.SPRUCE_LOG : Blocks.OAK_PLANKS;
            for (int depth = 0; depth < DEPTH; depth++) {
                put.accept(place.at(x, 0, depth), Blocks.SPRUCE_PLANKS.defaultBlockState());
            }
            for (int up = 1; up <= 3; up++) {
                put.accept(place.at(x, up, 0), wall.defaultBlockState());
            }
            if (post) {
                put.accept(place.at(x, 1, 1), Blocks.BOOKSHELF.defaultBlockState());
                put.accept(place.at(x, 2, 1), Blocks.LANTERN.defaultBlockState());
            }
        }
        put.accept(place.at(2, 2, 1), NeroColoniesBlocks.SCHOOL_BOARD.get().defaultBlockState()
                .setValue(SchoolBoardBlock.FACING, back));
        for (SchoolSites.Seat seat : place.seats()) {
            put.accept(seat.pos(), Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, back));
        }
    }

    /** Sits {@code neran} on a chair for good. */
    public static void seat(ColonistEntity neran, SchoolSites.Seat seat) {
        neran.setNoAi(true);
        neran.setStatus(NeranStatus.SEATED);
        Vec3 at = SchoolSites.sitting(seat);
        neran.setPos(at.x, at.y, at.z);
        look(neran, seat.looks());
    }

    /** Stands {@code neran} in front of the class for good, teaching. */
    public static void teach(ColonistEntity neran, Place place) {
        neran.setNoAi(true);
        neran.setStatus(NeranStatus.TEACHING);
        look(neran, place.looks().getOpposite());
    }

    private static void look(ColonistEntity neran, Direction way) {
        neran.setYRot(way.toYRot());
        neran.setYBodyRot(way.toYRot());
        neran.setYHeadRot(way.toYRot());
    }
}
