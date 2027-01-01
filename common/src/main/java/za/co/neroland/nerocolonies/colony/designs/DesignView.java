package za.co.neroland.nerocolonies.colony.designs;

import java.util.List;

import net.minecraft.resources.Identifier;

import org.jetbrains.annotations.Nullable;

/**
 * What the Design Book shows (since 1.16.0): the colony's designs, what the reader has marked, and the drawing that
 * is not in the catalogue yet. Blocks, sizes and counts; never a player and never a place.
 *
 * @param name     the colony's name
 * @param manage   whether the reader may add and delete designs
 * @param enabled  whether the server allows own designs
 * @param limit    most designs of a colony
 * @param largest  the widest a design may be
 * @param highest  the tallest a design may be
 * @param marks    what is marked; null while nothing is
 * @param setup    what the next design is going to be
 * @param draft    the drawing that was read; null while there is none
 * @param chosen   the number of the design whose materials {@code bill} lists, or 0 for the drawing's
 * @param level    the level {@code bill} is for
 */
public record DesignView(String name, boolean manage, boolean enabled, int limit, int largest, int highest,
        List<Row> designs, @Nullable Marks marks, Setup setup, @Nullable Draft draft, long chosen, int level,
        List<Material> bill, List<Identifier> trades, List<String> files) {

    /** A design in the catalogue. {@code trade} is empty unless it is a workplace. */
    public record Row(long number, String name, Design.Purpose purpose, String trade, List<Size> levels,
            int standing) {
    }

    /** The size of one level and how many blocks it has. */
    public record Size(int width, int height, int depth, int blocks) {
    }

    /** The marked box, and which way its front looks: 0 south, 1 west, 2 north, 3 east, -1 not marked. */
    public record Marks(int width, int height, int depth, int front) {
    }

    /** What is filled in for the next design; {@code after} is the design it becomes a level of, or 0. */
    public record Setup(String name, Design.Purpose purpose, String trade, long after) {
    }

    /** A drawing that was read but not added. */
    public record Draft(List<Size> levels, int leftOut, List<Problem> problems) {
    }

    /** Something that is wrong with level {@code level} of the drawing. */
    public record Problem(int level, DesignProblem problem, int count) {
    }

    /** An item, how many it takes and how many the colony has. */
    public record Material(Identifier item, int count, int have) {
    }
}
