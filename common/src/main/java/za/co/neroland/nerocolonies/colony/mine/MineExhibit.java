package za.co.neroland.nerocolonies.colony.mine;

import java.util.function.BiConsumer;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import za.co.neroland.nerocolonies.entity.MineLiftEntity;
import za.co.neroland.nerocolonies.entity.OreCartEntity;

/**
 * A Deep Mine's headframe and a piece of tunnel, standing on the floor of a gallery or the demo world (since
 * 2.0.0). Nothing is dug and no mine is opened: blocks from {@link MineLayout}, and a lift and a cart that
 * stand still.
 */
public final class MineExhibit {

    /** Blocks from the middle of the headframe to its edge. */
    public static final int REACH = MineLayout.STATION;
    /** Blocks from the middle of the headframe to the far end of the tunnel piece. */
    public static final int TUNNEL = MineLayout.STATION + 2 * MineLayout.SEGMENT;

    private MineExhibit() {
    }

    /**
     * The headframe over {@code floor}, the floor block in its middle. Its open side looks south, or north.
     *
     * @return the lift in it, ready to be added to the world
     */
    public static Entity headframe(ServerLevel level, BlockPos floor, boolean north,
            BiConsumer<BlockPos, BlockState> put) {
        for (MineLayout.Fitting fitting : MineLayout.surface()) {
            MineLayout.Cell cell = fitting.cell();
            put.accept(floor.offset(cell.x(), cell.y(), north ? -cell.z() : cell.z()), ServerMineWorld.state(fitting));
        }
        return MineLiftEntity.exhibit(level, floor);
    }

    /** Two pieces of supported tunnel with their track, going east from the headframe over {@code floor}. */
    public static void tunnel(BlockPos floor, BiConsumer<BlockPos, BlockState> put) {
        for (MineLayout.Section section : MineLayout.level(0, 2)) {
            if (section.direction() == 2) {
                for (MineLayout.Fitting fitting : section.fittings()) {
                    MineLayout.Cell cell = fitting.cell();
                    put.accept(floor.offset(cell.x(), cell.y(), cell.z()), ServerMineWorld.state(fitting));
                }
            }
        }
    }

    /** A loaded cart standing on the track over the floor block, which runs east and west. */
    public static Entity cart(ServerLevel level, BlockPos floor) {
        return OreCartEntity.standing(level, new Vec3(floor.getX() + 0.5D, floor.getY() + 1.0D, floor.getZ() + 0.5D),
                90.0F, true);
    }
}
