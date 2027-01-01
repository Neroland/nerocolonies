package za.co.neroland.nerocolonies.colony.designs;

import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

import za.co.neroland.nerocolonies.content.BlockStateText;

/**
 * The cottage of the gallery's exhibit of a player's own design, block by block (since 1.16.0): a wooden one, and the
 * brick one it grows into. Made of vanilla blocks, seven by seven blocks wide, with its door to the south.
 */
public final class ExampleHouse {

    /** How wide and deep it is, and how tall. */
    public static final int SIZE = 7;
    public static final int HEIGHT = 8;

    /** Where its door stands. */
    public static final BlockPos DOOR = new BlockPos(3, 1, 6);

    private ExampleHouse() {
    }

    /** The blocks of a level, 1 or 2, from the ground up. */
    public static Map<BlockPos, BlockState> cells(int level) {
        String wall = level > 1 ? "bricks" : "oak_planks";
        Map<BlockPos, String> cells = new LinkedHashMap<>();
        for (int x = 0; x < SIZE; x++) {
            for (int z = 0; z < SIZE; z++) {
                boolean rim = x == 0 || z == 0 || x == SIZE - 1 || z == SIZE - 1;
                cells.put(new BlockPos(x, 0, z), rim ? "cobblestone" : "spruce_planks");
                boolean corner = (x == 0 || x == SIZE - 1) && (z == 0 || z == SIZE - 1);
                for (int y = 1; y <= 3 && rim; y++) {
                    cells.put(new BlockPos(x, y, z), corner ? "stripped_spruce_log" : wall);
                }
            }
        }
        for (int z = 0; z < SIZE; z++) {
            for (int step = 0; step < 3; step++) {
                cells.put(new BlockPos(step, 4 + step, z), "spruce_stairs[facing=east]");
                cells.put(new BlockPos(SIZE - 1 - step, 4 + step, z), "spruce_stairs[facing=west]");
            }
            cells.put(new BlockPos(3, 7, z), "spruce_slab");
        }
        for (int z = 0; z < SIZE; z += SIZE - 1) {
            for (int y = 4; y <= 6; y++) {
                for (int x = y - 3; x <= 9 - y; x++) {
                    cells.put(new BlockPos(x, y, z), wall);
                }
            }
            cells.put(new BlockPos(3, 5, z), "glass_pane[east=true,west=true]");
        }
        for (int z = 2; z <= 4; z++) {
            cells.put(new BlockPos(0, 2, z), "glass_pane[north=true,south=true]");
            cells.put(new BlockPos(6, 2, z), "glass_pane[north=true,south=true]");
        }
        cells.put(new BlockPos(1, 2, 6), "glass_pane[east=true,west=true]");
        cells.put(new BlockPos(5, 2, 6), "glass_pane[east=true,west=true]");
        cells.put(DOOR, "oak_door[facing=north,half=lower]");
        cells.put(DOOR.above(), "oak_door[facing=north,half=upper]");
        bed(cells, 1, 2);
        bed(cells, 5, 2);
        cells.put(new BlockPos(3, 1, 1), "chest[facing=south]");
        cells.put(new BlockPos(1, 1, 5), level > 1 ? "spruce_slab[type=double]" : "spruce_slab[type=top]");
        cells.put(new BlockPos(1, 2, 5), "candle[candles=" + (level > 1 ? 4 : 3) + ",lit=true]");
        cells.put(new BlockPos(3, 6, 3), "lantern[hanging=true]");
        if (level > 1) {
            bed(cells, 5, 4);
            cells.put(new BlockPos(2, 1, 1), "bookshelf");
            cells.put(new BlockPos(4, 1, 1), "bookshelf");
        }
        Map<BlockPos, BlockState> out = new LinkedHashMap<>();
        cells.entrySet().stream().sorted(java.util.Comparator.comparingInt(cell -> cell.getKey().getY()))
                .forEach(cell -> BlockStateText.resolve("minecraft:" + cell.getValue())
                        .ifPresent(state -> out.put(cell.getKey(), state)));
        return out;
    }

    private static void bed(Map<BlockPos, String> cells, int x, int foot) {
        cells.put(new BlockPos(x, 1, foot), "red_bed[facing=north,part=foot]");
        cells.put(new BlockPos(x, 1, foot - 1), "red_bed[facing=north,part=head]");
    }
}
