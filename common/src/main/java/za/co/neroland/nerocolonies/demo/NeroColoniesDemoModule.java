package za.co.neroland.nerocolonies.demo;

//? if >=26.3 {
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.Rotation;

import za.co.neroland.nerocolonies.block.MineDeskBlock;
import za.co.neroland.nerocolonies.block.MineSupportBlock;
import za.co.neroland.nerocolonies.colony.mine.MineExhibit;
import za.co.neroland.nerocolonies.colony.school.SchoolExhibit;
import za.co.neroland.nerocolonies.colony.visitors.InnExhibit;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerolandcore.demo.DemoBuildContext;
import za.co.neroland.nerolandcore.demo.DemoFootprint;
import za.co.neroland.nerolandcore.demo.DemoModule;
import za.co.neroland.nerolandcore.demo.DemoRegistry;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.block.OrderBoardBlock;
import za.co.neroland.nerocolonies.block.PickupCounterBlock;
import za.co.neroland.nerocolonies.colony.GalleryExhibit;
import za.co.neroland.nerocolonies.registry.NeroColoniesBlocks;

// NeroColonies' exhibit in a Neroland Core Nero Mods Demo world: one small colony whose buildings face the path
// through the middle of the plot. North: a farm under a windmill, the beacon court below a watchtower, and a canteen,
// with a Trade Dock behind it.
// South: a cottage at each of its three levels, a forge, and a second guard post. Behind the cottages: a fishing pond
// with its hut on a green. The buildings are the mod's own blueprints.
// Fixed offsets only, and nothing about the player is read or stored.
public final class NeroColoniesDemoModule implements DemoModule {

    private static final DemoFootprint FOOTPRINT = DemoFootprint.of(45, 43);

    // The beacon stands at the path's north edge; its claim covers every building.
    private static final int BEACON_X = 22;
    private static final int BEACON_Z = 19;
    private static final int CLAIM_RADIUS = 19;

    // The south buildings are turned around, so their doors face the path.
    private static final int SOUTH_FRONT = 24;

    public static void register() {
        try {
            DemoRegistry.register(new NeroColoniesDemoModule());
        } catch (RuntimeException | LinkageError e) {
            NeroColoniesCommon.LOGGER.warn("[NeroColonies] demo module not registered: {}",
                    e.getClass().getSimpleName());
        }
    }

    @Override
    public String modId() {
        return NeroColoniesCommon.MOD_ID;
    }

    @Override
    public Component displayName() {
        return Component.translatable("demo.nerocolonies.name");
    }

    @Override
    public Identifier icon() {
        return Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "textures/item/colony_planner.png");
    }

    @Override
    public DemoFootprint footprint() {
        return FOOTPRINT;
    }

    @Override
    public List<Component> guide() {
        return List.of(Component.translatable("demo.nerocolonies.guide.1"),
                Component.translatable("demo.nerocolonies.guide.2"),
                Component.translatable("demo.nerocolonies.guide.3"));
    }

    @Override
    public void build(DemoBuildContext ctx) {
        GalleryExhibit colony = GalleryExhibit.found(ctx.level(), ctx.at(BEACON_X, 1, BEACON_Z), CLAIM_RADIUS);
        farm(ctx, colony);
        court(ctx, colony);
        canteen(ctx, colony);
        trade(ctx, colony);
        south(ctx, colony);
        pond(ctx, colony);
        mine(ctx);
        school(ctx, colony);
        inn(ctx, colony);
        stock(colony);
        residents(ctx, colony);
        colony.finish();
    }

    private static void farm(DemoBuildContext ctx, GalleryExhibit colony) {
        floor(ctx, 3, 19, 15, 19);
        // The plot's two water cells are in the floor, so they need ground under them.
        for (int x = 5; x <= 13; x++) {
            for (int z = 10; z <= 18; z++) {
                ctx.set(ctx.at(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState());
            }
        }
        colony.building("windmill", ctx.at(3, 0, 1), Rotation.NONE);
        colony.building("farm_plot_2", ctx.at(5, 0, 10), Rotation.NONE);
        for (int x = 6; x <= 12; x++) {
            for (int z = 11; z <= 17; z++) {
                BlockPos crop = ctx.at(x, 1, z);
                if (ctx.level().getBlockState(crop).isAir()
                        && ctx.level().getBlockState(crop.below()).is(Blocks.FARMLAND)) {
                    int age = z % 3 == 0 ? 5 : CropBlock.MAX_AGE;
                    ctx.set(crop, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, age));
                }
            }
        }
        colony.crate(ctx.at(15, 1, 17));
        sign(ctx, "farm", 9, 4, 19);
    }

    private static void court(DemoBuildContext ctx, GalleryExhibit colony) {
        floor(ctx, 16, 8, 28, 19);
        colony.building("watchtower_2", ctx.at(19, 0, 1), Rotation.NONE);
        colony.building("needs_board_pavilion", ctx.at(16, 0, 10), Rotation.NONE);
        colony.building("gratitude_cache_pavilion", ctx.at(24, 0, 10), Rotation.NONE);
        ctx.set(ctx.at(19, 1, 18), NeroColoniesBlocks.PLANNING_TABLE.get().defaultBlockState());
        ctx.set(ctx.at(27, 1, 18), NeroColoniesBlocks.ORDER_BOARD.get().defaultBlockState()
                .setValue(OrderBoardBlock.FACING, Direction.SOUTH));
        ctx.set(ctx.at(28, 1, 18), NeroColoniesBlocks.PICKUP_COUNTER.get().defaultBlockState()
                .setValue(PickupCounterBlock.FACING, Direction.SOUTH));
        colony.fillCounter(ctx.at(28, 1, 18));
        colony.crate(ctx.at(24, 1, 18));
        colony.crate(ctx.at(25, 1, 18));
        sign(ctx, "orders", 28, 4, 18);
        colony.crate(ctx.at(26, 1, 17));
        sign(ctx, "beacon", BEACON_X, 4, BEACON_Z);
    }

    private static void canteen(DemoBuildContext ctx, GalleryExhibit colony) {
        floor(ctx, 29, 18, 41, 19);
        colony.building("canteen", ctx.at(29, 0, 11), Rotation.NONE);
        colony.crate(ctx.at(31, 1, 18));
        sign(ctx, "canteen", 35, 4, 19);
        machines(ctx, colony);
    }

    // Two furnaces beside the canteen's door with a Machine Tag over each. They are for show: nobody tends them.
    private static void machines(DemoBuildContext ctx, GalleryExhibit colony) {
        int x = 39;
        for (boolean working : new boolean[] {true, false}) {
            ctx.set(ctx.at(x, 1, 18), (working ? Blocks.FURNACE : Blocks.SMOKER).defaultBlockState()
                    .setValue(net.minecraft.world.level.block.AbstractFurnaceBlock.FACING,
                            net.minecraft.core.Direction.SOUTH)
                    .setValue(net.minecraft.world.level.block.AbstractFurnaceBlock.LIT, working));
            colony.machineTag(ctx.at(x, 1, 18), working);
            x += 2;
        }
        sign(ctx, "machines", 40, 4, 19);
    }

    // Behind the canteen: a Trade Dock opening west onto the court, a caravan leaving it and a party setting out.
    private static void trade(DemoBuildContext ctx, GalleryExhibit colony) {
        floor(ctx, 26, 1, 31, 7);
        floor(ctx, 29, 8, 40, 9);
        colony.building("trade_dock", ctx.at(32, 0, 1), Rotation.CLOCKWISE_90);
        colony.loadDock(ctx.at(37, 1, 5));
        colony.travellers(ctx.at(29, 1, 5), 90.0F, false, 2, 3);
        colony.travellers(ctx.at(26, 1, 8), 90.0F, true, 3, 0);
        sign(ctx, "trade", 29, 4, 8);
    }

    private static void south(DemoBuildContext ctx, GalleryExhibit colony) {
        floor(ctx, 3, 23, 29, 23);
        floor(ctx, 31, 23, 41, 23);
        colony.building("neran_cottage", ctx.at(3, 0, SOUTH_FRONT), Rotation.CLOCKWISE_180);
        colony.building("neran_cottage_2", ctx.at(12, 0, SOUTH_FRONT), Rotation.CLOCKWISE_180);
        colony.building("neran_cottage_3", ctx.at(21, 0, SOUTH_FRONT), Rotation.CLOCKWISE_180);
        colony.building("toolsmiths_forge", ctx.at(31, 0, SOUTH_FRONT), Rotation.CLOCKWISE_180);
        // A second guard post behind the row, for the Guard's rounds; its door looks out between the buildings.
        colony.building("watchtower", ctx.at(27, 0, 32), Rotation.CLOCKWISE_180);
        sign(ctx, "homes", 16, 4, 23);
        sign(ctx, "forge", 36, 5, 23);
    }

    // The green behind the south row: a lane from the path, a hut on its west side and a pond the Fisher works at.
    private static void pond(DemoBuildContext ctx, GalleryExhibit colony) {
        fill(ctx, 10, 32, 26, 38, Blocks.GRASS_BLOCK);
        fill(ctx, 34, 32, 41, 38, Blocks.GRASS_BLOCK);
        fill(ctx, 30, 24, 30, 30, Blocks.DIRT_PATH);
        fill(ctx, 10, 31, 41, 31, Blocks.DIRT_PATH);
        fill(ctx, 10, 32, 10, 37, Blocks.DIRT_PATH);
        colony.building("fishing_hut", ctx.at(3, 0, 31), Rotation.COUNTERCLOCKWISE_90);
        for (int x = 12; x <= 18; x++) {
            for (int z = 33; z <= 37; z++) {
                boolean corner = (x == 12 || x == 18) && (z == 33 || z == 37);
                if (!corner) {
                    ctx.set(ctx.at(x, -1, z), Blocks.CLAY.defaultBlockState());
                    ctx.set(ctx.at(x, 0, z), Blocks.WATER.defaultBlockState());
                }
            }
        }
        ctx.set(ctx.at(17, 1, 36), Blocks.LILY_PAD.defaultBlockState());
        ctx.set(ctx.at(16, 1, 34), Blocks.LILY_PAD.defaultBlockState());
        for (int[] cane : new int[][] {{14, 32, 2}, {16, 32, 3}, {17, 32, 2}, {19, 35, 2}}) {
            for (int y = 1; y <= cane[2]; y++) {
                ctx.set(ctx.at(cane[0], y, cane[1]), Blocks.SUGAR_CANE.defaultBlockState());
            }
        }
        for (int[] flower : new int[][] {{12, 38}, {20, 33}}) {
            ctx.set(ctx.at(flower[0], 1, flower[1]), Blocks.DANDELION.defaultBlockState());
        }
        for (int[] flower : new int[][] {{13, 32}, {20, 37}, {26, 37}, {34, 35}}) {
            ctx.set(ctx.at(flower[0], 1, flower[1]), Blocks.CORNFLOWER.defaultBlockState());
        }
        for (int x : new int[] {22, 35}) {
            ctx.set(ctx.at(x, 1, 32), Blocks.SPRUCE_FENCE.defaultBlockState());
            ctx.set(ctx.at(x, 2, 32), Blocks.LANTERN.defaultBlockState());
        }
        colony.crate(ctx.at(10, 1, 38));
        sign(ctx, "pond", 15, 4, 33);
    }

    // On the green east of the pond: a mine's headframe with its lift, a cart on a bit of track, and the desk.
    private static void mine(DemoBuildContext ctx) {
        BlockPos middle = ctx.at(37, 0, 35);
        List<Entity> parts = List.of(MineExhibit.headframe(ctx.level(), middle, true, ctx::set),
                MineExhibit.cart(ctx.level(), ctx.at(36, 0, 38)));
        for (int x = 34; x <= 40; x++) {
            ctx.set(ctx.at(x, 1, 38), NeroColoniesBlocks.MINE_SUPPORT.get().defaultBlockState()
                    .setValue(MineSupportBlock.PART, MineSupportBlock.Part.TRACK));
        }
        parts.forEach(ctx.level()::addFreshEntity);
        ctx.set(ctx.at(40, 1, 33), NeroColoniesBlocks.MINE_DESK.get().defaultBlockState()
                .setValue(MineDeskBlock.FACING, Direction.NORTH));
        sign(ctx, "mine", 40, 4, 32);
    }

    // Between the pond and the guard post: a lesson in an open classroom, with the board to read the colony's pupils from.
    private static void school(DemoBuildContext ctx, GalleryExhibit colony) {
        SchoolExhibit.Place place = new SchoolExhibit.Place(ctx.at(21, 0, 38), Direction.SOUTH);
        SchoolExhibit.room(place, ctx::set);
        BlockPos home = ctx.at(25, 1, SOUTH_FRONT + 2);
        ColonistEntity teacher = colony.neran(14, "teacher", place.teacher(), ctx.at(23, 1, 36), home);
        if (teacher != null) {
            SchoolExhibit.teach(teacher, place);
        }
        for (int i = 0; i < 3; i++) {
            ColonistEntity pupil = colony.neran(15 + i, null, place.seats().get(i).pos(), null, home);
            if (pupil != null) {
                if (i < 2) {
                    pupil.makeChild(ctx.level().getGameTime());
                }
                SchoolExhibit.seat(pupil, place.seats().get(i));
            }
        }
        sign(ctx, "school", 23, 4, 32);
    }

    // South of the pond, at the plot's edge: an Inn's hall with an Innkeeper, the desk and one visitor of each kind.
    private static void inn(DemoBuildContext ctx, GalleryExhibit colony) {
        InnExhibit.Place place = new InnExhibit.Place(ctx.at(11, 0, 42), Direction.SOUTH);
        InnExhibit.room(place, ctx::set);
        ColonistEntity innkeeper = colony.neran(18, "innkeeper", place.innkeeper(), ctx.at(14, 1, 40),
                ctx.at(25, 1, SOUTH_FRONT + 2));
        if (innkeeper != null) {
            InnExhibit.host(innkeeper, place);
        }
        InnExhibit.guests(ctx.level(), place).forEach(ctx.level()::addFreshEntity);
        sign(ctx, "inn", 16, 4, 39);
    }

    private static void fill(DemoBuildContext ctx, int x0, int z0, int x1, int z1, Block block) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                ctx.set(ctx.at(x, 0, z), block.defaultBlockState());
            }
        }
    }

    private static void stock(GalleryExhibit colony) {
        colony.stock("minecraft:wheat", 1280);
        colony.stock("minecraft:wheat_seeds", 128);
        colony.stock("minecraft:oak_planks", 256);
        colony.stock("minecraft:cobblestone", 256);
        colony.stock("minecraft:iron_ingot", 64);
        colony.stock("minecraft:coal", 64);
        colony.gift("nerocolonies:thank_you_note", 1);
        colony.gift("minecraft:bread", 6);
        colony.gift("minecraft:emerald", 3);
    }

    private static void residents(DemoBuildContext ctx, GalleryExhibit colony) {
        BlockPos first = ctx.at(7, 1, SOUTH_FRONT + 2);
        BlockPos second = ctx.at(16, 1, SOUTH_FRONT + 2);
        BlockPos third = ctx.at(25, 1, SOUTH_FRONT + 2);
        BlockPos farmStation = ctx.at(7, 1, 14);
        colony.neran(1, "farmer", ctx.at(9, 1, 17), farmStation, first);
        colony.neran(3, "farmer", ctx.at(11, 1, 13), ctx.at(11, 1, 14), first);
        colony.neran(5, "cook", ctx.at(35, 1, 14), ctx.at(35, 1, 13), second);
        colony.neran(8, "toolsmith", ctx.at(37, 1, 26), ctx.at(38, 1, 26), second);
        colony.neran(10, "guard", ctx.at(22, 1, 9), ctx.at(22, 1, 8), third);
        colony.neran(12, "fisher", ctx.at(10, 1, 34), ctx.at(9, 1, 34), second);
        colony.neran(0, null, ctx.at(12, 1, 23), null, third);
        colony.neran(11, null, ctx.at(21, 1, 23), null, third);
    }

    // The mod's own Habitat Block between a stop's buildings and the path, so each one reads as its own place.
    private static void floor(DemoBuildContext ctx, int x0, int z0, int x1, int z1) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                ctx.set(ctx.at(x, 0, z), NeroColoniesBlocks.HABITAT_BLOCK.get().defaultBlockState());
            }
        }
    }

    private static void sign(DemoBuildContext ctx, String stop, int x, int y, int z) {
        ctx.guide(ctx.at(x, y, z), List.of(Component.translatable("demo.nerocolonies." + stop + ".title"),
                Component.translatable("demo.nerocolonies." + stop + ".try")));
    }
}
//?}
