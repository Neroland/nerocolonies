package za.co.neroland.nerocolonies.entity.ai.profession;

import net.minecraft.core.BlockPos;

import org.jetbrains.annotations.Nullable;

/**
 * What a Neran saved by an older build still means. Those saves have a profession id and a
 * workplace, and none of the session fields added later (task, gather count, break progress).
 * Missing keys are empty defaults. A saved adult with a trade still needs the work goal.
 *
 * <p>Pure, so a fixture of the old NBT shape can be checked without a world.
 */
public final class WorkLoad {

    private WorkLoad() {
    }

    /**
     * @param profession the saved profession id, or empty when the key was absent
     * @param child      the saved child flag; absent on old saves, which means adult
     * @param hasStation whether StationX was stored
     */
    public record Legacy(String profession, boolean child, boolean hasStation, int x, int y, int z) {
    }

    /** Whether this saved Neran should be given the work goal when it loads. */
    public static boolean needsWorkGoal(Legacy saved) {
        return saved != null && !saved.child() && saved.profession() != null && !saved.profession().isBlank();
    }

    /** The saved workplace, or null when the old save had none. */
    @Nullable
    public static BlockPos station(Legacy saved) {
        if (saved == null || !saved.hasStation()) {
            return null;
        }
        return new BlockPos(saved.x(), saved.y(), saved.z());
    }
}
