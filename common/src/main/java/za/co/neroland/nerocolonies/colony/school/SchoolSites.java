package za.co.neroland.nerocolonies.colony.school;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;

import za.co.neroland.nerocolonies.block.SchoolBoardBlock;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyBuildings;
import za.co.neroland.nerocolonies.registry.NeroColoniesBlocks;

/**
 * Finds the classroom in a School that stands (since 2.0.0): its board, where the teacher stands in front of it,
 * and the chairs. A chair is any stair on the ground floor that faces the board, so a School built by hand or as a
 * design of one's own works too. Only reads loaded chunks.
 */
public final class SchoolSites {

    /** A chair: where somebody sits, and the way they look. */
    public record Seat(BlockPos pos, Direction looks) {
    }

    /**
     * A classroom.
     *
     * @param level   the School's level, 1 to 3
     * @param board   the board's block, and the way its writing looks
     * @param teacher where the teacher stands
     * @param seats   the chairs, nearest to the board first
     */
    public record Room(int level, BlockPos board, Direction front, BlockPos teacher, List<Seat> seats) {

        /** The middle of the class, for the teacher to look at. */
        public BlockPos middle() {
            return this.seats.isEmpty() ? this.teacher.relative(this.front, 3)
                    : this.seats.get(this.seats.size() / 2).pos();
        }
    }

    private SchoolSites() {
    }

    /** The level of the colony's best finished School, 0 without one. */
    public static int level(ServerLevel level, Colony colony) {
        int best = 0;
        for (ColonyBuildings.Placed placed : ColonyBuildings.withRole(level, colony, ColonyBuildings.ROLE_SCHOOL)) {
            best = Math.max(best, Math.max(placed.structure().level(), placed.blueprint().level()));
        }
        return Math.min(3, best);
    }

    /** The classroom of the best School that is loaded and has a board, or null. */
    @Nullable
    static Room find(ServerLevel level, Colony colony) {
        Room best = null;
        for (ColonyBuildings.Placed placed : ColonyBuildings.withRole(level, colony, ColonyBuildings.ROLE_SCHOOL)) {
            BlockPos origin = placed.structure().origin();
            Room room = room(level, origin, placed.blueprint().width(placed.structure().rotation()),
                    placed.blueprint().depth(placed.structure().rotation()),
                    Math.min(3, Math.max(placed.structure().level(), placed.blueprint().level())));
            if (room != null && (best == null || room.level() > best.level())) {
                best = room;
            }
        }
        return best;
    }

    /** The classroom in a box on the ground at {@code origin}, or null without a board. */
    @Nullable
    static Room room(ServerLevel level, BlockPos origin, int width, int depth, int schoolLevel) {
        List<BlockPos> boards = new ArrayList<>();
        List<BlockPos> stairs = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(origin.above(), origin.offset(width - 1, 3, depth - 1))) {
            if (!level.isLoaded(pos)) {
                return null;
            }
            BlockState state = level.getBlockState(pos);
            if (state.is(NeroColoniesBlocks.SCHOOL_BOARD.get())) {
                boards.add(pos.immutable());
            } else if (pos.getY() == origin.getY() + 1 && state.getBlock() instanceof StairBlock
                    && state.getValue(StairBlock.HALF) == Half.BOTTOM && level.getBlockState(pos.above()).isAir()) {
                stairs.add(pos.immutable());
            }
        }
        if (boards.isEmpty()) {
            return null;
        }
        boards.sort(Comparator.naturalOrder());
        BlockPos board = boards.get(boards.size() / 2); // the middle one of a row
        Direction front = level.getBlockState(board).getValue(SchoolBoardBlock.FACING);
        List<Seat> seats = new ArrayList<>();
        for (BlockPos chair : stairs) {
            Direction looks = level.getBlockState(chair).getValue(StairBlock.FACING).getOpposite();
            if (looks == front.getOpposite()) {
                seats.add(new Seat(chair, looks));
            }
        }
        seats.sort(Comparator.comparingDouble(seat -> seat.pos().distSqr(board)));
        BlockPos teacher = new BlockPos(board.getX(), origin.getY() + 1, board.getZ()).relative(front);
        return new Room(schoolLevel, board, front, teacher, List.copyOf(seats));
    }
}
