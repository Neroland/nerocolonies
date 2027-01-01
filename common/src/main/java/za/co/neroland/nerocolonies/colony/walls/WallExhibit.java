package za.co.neroland.nerocolonies.colony.walls;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.state.BlockState;

import za.co.neroland.nerocolonies.block.ColonyGateBlock;
import za.co.neroland.nerocolonies.colony.Paths;

/** A stretch of wall with two towers and a gate for the gallery (since 2.0.0). No colony looks after it. */
public final class WallExhibit {

    /** How far one stretch reaches from west to east, towers included. */
    public static final int LENGTH = 20;
    /** How deep it is, from the stairs on its north side to the outside of its towers. */
    public static final int DEPTH = 6;
    private static final int TOWER = 2;

    private WallExhibit() {
    }

    /** The wall of a grade (its gate leaves room for the stairs at the western tower) whose north-west corner on the ground is {@code corner}; its inside looks north. */
    static Wall wall(BlockPos corner, WallGrade grade) {
        int z = corner.getZ() + DEPTH - 1 - TOWER;
        int from = corner.getX() + TOWER;
        int to = corner.getX() + LENGTH - 1 - TOWER;
        Map<Long, Integer> ground = new HashMap<>();
        for (int x = 0; x < LENGTH; x++) {
            for (int dz = 0; dz < DEPTH; dz++) {
                ground.put(Paths.pack(corner.getX() + x, corner.getZ() + dz), corner.getY());
            }
        }
        List<Long> corners = WallRules.line(from, z, to, z);
        Wall wall = new Wall(1, false, WallRules.hand(corners, from, z - 20), grade, corners, ground, List.of());
        return wall.withGates(List.of(Paths.pack(from + 9, z)));
    }

    /** Puts one stretch up. */
    public static void build(MinecraftServer server, UUID colony, BlockPos corner, WallGrade grade, boolean shut,
            BiConsumer<BlockPos, BlockState> put) {
        for (WallPiece piece : WallLayout.of(wall(corner, grade)).pieces.values()) {
            BlockState state = WallWork.stateFor(server, colony, piece);
            if (piece.part() == WallPart.GATE) {
                state = state.setValue(ColonyGateBlock.OPEN, !shut);
            }
            put.accept(piece.at(), state);
        }
    }

    /** Where a Guard stands in the western tower. */
    public static BlockPos tower(BlockPos corner) {
        return WallLayout.of(wall(corner, WallGrade.WOOD)).towers.get(0);
    }
}
