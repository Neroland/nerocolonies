package za.co.neroland.nerocolonies.gallery;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;

import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyApi;
import za.co.neroland.nerocolonies.colony.ColonyConstruction;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyPaths;
import za.co.neroland.nerocolonies.colony.ColonyStage;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.colony.Population;
import za.co.neroland.nerocolonies.colony.streets.ColonyStreets;
import za.co.neroland.nerocolonies.colony.streets.StreetDesk;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.registry.NeroColoniesBlocks;
import za.co.neroland.nerolandcore.config.ConfigManager;

/**
 * DEV ONLY: a colony on a hill builds down into the valley around it, and one at the foot of a cliff builds up on
 * top of it once it can climb (since 2.0.0). Run it with {@code ./gradlew :fabric:26.4.1:checkHeights}; the
 * pictures go to {@code build/heights-check}.
 */
@SuppressWarnings("UnstableApiUsage")
public final class HeightsClientGameTest implements FabricClientGameTest {

    private static final String LOG = "[heights-check] ";

    private Path out;
    private int y;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("neroland.heights.check")) {
            return; // another client game test run of this source set
        }
        this.out = Path.of(System.getProperty("neroland.heights.outDir"));
        try (TestSingleplayerContext world = context.worldBuilder().adjustSettings(settings -> {
            settings.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
            settings.setAllowCommands(true);
        }).create()) {
            world.getConnection().waitForChunksRender();
            context.getInput().resizeWindow(1920, 1080);
            context.runOnClient(mc -> {
                mc.options.renderDistance().set(10);
                mc.options.broadcastOptions();
                if (!mc.gui.hud.isHidden()) {
                    mc.gui.hud.toggle();
                }
            });
            play(context, world);
        }
    }

    private void play(ClientGameTestContext context, TestSingleplayerContext world) {
        world.getServer().runCommand("time set 3000");
        world.getServer().runCommand("gamerule spawn_mobs false");
        world.getServer().runCommand("gamerule advance_time false");
        world.getServer().runOnServer(server -> this.y = level(server).getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0));
        look(context, world, new Vec3(0, this.y + 40, 60), new Vec3(0, this.y, 0));
        context.waitTicks(100);
        config(world, Map.of("colonyTickIntervalTicks", "20", "constructionBlocksPerCycle", "32", "pathCellsPerCycle", "24",
                "streetBlocksPerCycle", "24", "breedingEnabled", "false", "maxAutoStructures", "3"));

        // A hill nine blocks high with the beacon on it: all the level ground lies below.
        world.getServer().runOnServer(server -> {
            for (int up = 0; up < 9; up++) {
                layer(server, 0, 15 - up, this.y + up);
            }
        });
        UUID hill = world.getServer().computeOnServer(server -> found(server, 0, this.y + 9));
        await(context, world, "a colony on a hill builds in the valley", 4000,
                server -> standing(server, hill, this.y) >= 3, hill);
        await(context, world, "paths lead up the hill", 6000, server -> laid(server, hill) > 20, hill);
        await(context, world, "goods come up the hill", 6000, server -> stored(server, hill, Items.DIRT) > 0
                || stored(server, hill, Items.COBBLED_DEEPSLATE) > 0, hill);
        report(world, hill);
        look(context, world, new Vec3(38, this.y + 15, 18), new Vec3(4, this.y + 2, -6));
        shot(context, "hill");

        // A cliff eight blocks high all round: nobody gets up there without a stairway.
        world.getServer().runCommand("tp @a 400 " + (this.y + 40) + " 60");
        context.waitTicks(100);
        config(world, Map.of("bridgesEnabled", "false"));
        for (int up = 0; up < 8; up++) {
            int at = this.y + up;
            world.getServer().runCommand(String.format("fill 350 %d -50 383 %d 50 %s", at, at, up == 7 ? "grass_block" : "dirt"));
            world.getServer().runCommand(String.format("fill 417 %d -50 450 %d 50 %s", at, at, up == 7 ? "grass_block" : "dirt"));
            world.getServer().runCommand(String.format("fill 384 %d -50 416 %d -17 %s", at, at, up == 7 ? "grass_block" : "dirt"));
            world.getServer().runCommand(String.format("fill 384 %d 17 416 %d 50 %s", at, at, up == 7 ? "grass_block" : "dirt"));
        }
        // Water on the ground between, so that nothing can be built near the beacon.
        for (int[] pond : new int[][] {{389, -14, 411, -9}, {389, 9, 411, 14}, {386, -8, 391, 8}, {409, -8, 414, 8}}) {
            world.getServer().runCommand(String.format("fill %d %d %d %d %d %d water", pond[0], this.y - 1, pond[1], pond[2],
                    this.y - 1, pond[3]));
        }
        UUID valley = world.getServer().computeOnServer(server -> found(server, 400, this.y));
        context.waitTicks(200);
        double slowest = 0;
        for (int i = 0; i < 12; i++) {
            context.waitTicks(100);
            slowest = Math.max(slowest, slowest(world));
        }
        check(slowest < 150, "the search for a way keeps the game smooth, slowest tick " + slowest + " ms");
        check(world.getServer().computeOnServer(server -> highest(server, valley) < this.y + 4),
                "nothing is built on a cliff nobody can climb");
        config(world, Map.of("bridgesEnabled", "true"));
        await(context, world, "a colony below a cliff builds on top of it", 12000,
                server -> standing(server, valley, this.y + 8) >= 1, valley);
        await(context, world, "a stairway leads up", 6000, server -> StreetDesk.view(server, colony(server, valley)).bridges()
                > 0 && StreetDesk.view(server, colony(server, valley)).waiting() == 0, valley);
        report(world, valley);
        // From the other side of the valley, whichever side they built on.
        BlockPos house = world.getServer().computeOnServer(server -> ColonyConstruction.get(server).plan(valley).structures()
                .stream().filter(s -> s.origin().getY() == this.y + 8).findFirst().orElseThrow().origin());
        Vec3 way = new Vec3(house.getX() - 400, 0, house.getZ()).normalize();
        look(context, world, new Vec3(400 - way.x * 12, this.y + 13, -way.z * 12), new Vec3(house.getX(), this.y + 6, house.getZ()));
        shot(context, "cliff");
        // From the foot of the cliff right below home the stairway is round the corner.
        world.getServer().runOnServer(server -> Population.colonistsOf(level(server), colony(server, valley)).forEach(neran -> {
            BlockPos home = neran.homePos() == null ? new BlockPos(385, this.y, 15) : neran.homePos();
            neran.teleportTo(Math.clamp(home.getX(), 385, 415) + 0.5D, this.y, Math.clamp(home.getZ(), -15, 15) + 0.5D);
        }));
        world.getServer().runCommand("time set 13500"); // bedtime, and the beds are up there
        await(context, world, "a Neran walks up", 6000, server -> Population.colonistsOf(level(server), colony(server, valley))
                .stream().anyMatch(neran -> neran.getBlockY() >= this.y + 8 && neran.onGround()), valley);
        System.out.println(LOG + "all checks passed");
    }

    // ------------------------------------------------------------------------------------------------------------

    private void layer(MinecraftServer server, int middle, int radius, int at) {
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                level(server).setBlock(new BlockPos(middle + x, at, z), Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    private UUID found(MinecraftServer server, int x, int at) {
        ServerLevel level = level(server);
        ServerPlayer player = player(server);
        BlockPos beacon = new BlockPos(x, at, 0);
        place(level, player, beacon, NeroColoniesBlocks.COLONY_BEACON.get().defaultBlockState());
        UUID id = ColonyApi.colonyAt(level, beacon).colonyId();
        for (int i = 0; i < 8; i++) {
            place(level, player, new BlockPos(x + 2 + i % 4, at, 2 + i / 4),
                    NeroColoniesBlocks.STORAGE_CRATE.get().defaultBlockState());
        }
        stock(server, id);
        give(server, id, Items.IRON_AXE, 4);
        give(server, id, Items.IRON_PICKAXE, 4);
        give(server, id, Items.IRON_SHOVEL, 4);
        settle(server, id);
        ColonyLife.get(server).life(id).setStage(ColonyStage.SETTLED);
        ColonyLife.get(server).touch();
        return id;
    }

    /** How many finished buildings have their floor at this height. */
    private static long standing(MinecraftServer server, UUID id, int floor) {
        return ColonyConstruction.get(server).plan(id).structures().stream().filter(s -> s.origin().getY() == floor).count();
    }

    private static int highest(MinecraftServer server, UUID id) {
        BlockPos active = ColonyConstruction.get(server).plan(id).origin();
        return Math.max(active == null ? -64 : active.getY(), ColonyConstruction.get(server).plan(id).structures()
                .stream().mapToInt(s -> s.origin().getY()).max().orElse(-64));
    }

    private static int laid(MinecraftServer server, UUID id) {
        ColonyPaths.Network network = ColonyPaths.get(server).peek(id);
        return network == null ? 0 : network.laid().size();
    }

    /** The slowest of the last hundred ticks, in milliseconds. */
    private static double slowest(TestSingleplayerContext world) {
        return world.getServer().computeOnServer(server -> java.util.Arrays.stream(server.getTickTimesNanos()).max()
                .orElse(0) / 1e6);
    }

    private static void stock(MinecraftServer server, UUID id) {
        give(server, id, Items.BREAD, 512);
        give(server, id, Items.COBBLESTONE, 1024);
        give(server, id, Items.STONE_BRICKS, 256);
        give(server, id, Items.OAK_PLANKS, 768);
        give(server, id, Items.OAK_LOG, 128);
        give(server, id, Items.IRON_INGOT, 256);
        give(server, id, Items.LANTERN, 32);
        give(server, id, Items.GRAVEL, 512);
    }

    /** Enough people to make a town. */
    private static void settle(MinecraftServer server, UUID id) {
        Colony colony = colony(server, id);
        while (Population.colonistsOf(level(server), colony).size() < 12) {
            if (Population.spawnFounders(level(server), colony) == 0) {
                break;
            }
            Population.invalidate(id);
        }
    }

    private static StreetDesk.View view(MinecraftServer server, UUID id) {
        return StreetDesk.view(server, colony(server, id));
    }

    private static int nerans(MinecraftServer server, UUID id) {
        return Population.colonistsOf(level(server), colony(server, id)).size();
    }

    private static AABB everywhere() {
        return new AABB(-80, -64, -80, 80, 320, 80);
    }

    /** What there is of an item in storage, in everybody's hands and on the ground. */
    private static int total(MinecraftServer server, UUID id, Item item) {
        int count = stored(server, id, item);
        for (ColonistEntity neran : Population.colonistsOf(level(server), colony(server, id))) {
            count += neran.inventory().countItem(item);
        }
        for (ItemEntity loose : level(server).getEntitiesOfClass(ItemEntity.class, everywhere())) {
            count += loose.getItem().is(item) ? loose.getItem().getCount() : 0;
        }
        return count;
    }

    private static void config(TestSingleplayerContext world, Map<String, String> settings) {
        world.getServer().runOnServer(server -> {
            Map<String, String> all = new HashMap<>();
            settings.forEach((key, value) -> all.put("nerocolonies:" + key, value));
            ConfigManager.applyServerValues(all); // for this game only, the file stays
        });
    }

    private static void report(TestSingleplayerContext world, UUID id) {
        world.getServer().runOnServer(server -> {
            System.out.println(LOG + view(server, id));
            ColonyPaths.Network network = ColonyPaths.get(server).peek(id);
            System.out.println(LOG + "laid path cells " + (network == null ? 0 : network.laid().size())
                    + ", under construction " + (ColonyConstruction.get(server).peek(id).active() != null) + ", blocked by "
                    + za.co.neroland.nerocolonies.colony.Construction.workBlocker(colony(server, id)) + ", "
                    + nerans(server, id) + " Nerans");
            System.out.println(LOG + "ingots stored " + stored(server, id, Items.COPPER_INGOT) + " of " + total(server, id,
                    Items.COPPER_INGOT));
            Population.colonistsOf(level(server), colony(server, id)).forEach(neran -> System.out.println(LOG + "a Neran at "
                    + neran.blockPosition() + ", home " + neran.homePos() + ", " + neran.status()));
            ColonyConstruction.get(server).plan(id).structures().forEach(s -> System.out.println(LOG + s.blueprint()
                    + " at " + s.origin()));
            System.out.println(LOG + "building " + ColonyConstruction.get(server).plan(id).active() + " at "
                    + ColonyConstruction.get(server).plan(id).origin());
            ColonyStreets.Account account = ColonyStreets.get(server).peek(id);
            if (account != null) {
                account.waitingPieces().stream().limit(8).forEach(piece -> System.out.println(LOG + "waiting " + piece.part()
                        + " turn " + piece.turn() + " at " + piece.at() + " where there is " + level(server).getBlockState(piece.at())));
            }
            for (ColonistEntity neran : Population.colonistsOf(level(server), colony(server, id))) {
                if (neran.isInWater()) {
                    System.out.println(LOG + "in the water, way " + neran.getNavigation().getPath() + " stuck "
                            + neran.getNavigation().isStuck() + " home " + neran.homePos() + " speed " + neran.getDeltaMovement()
                            + " at " + neran.position() + " " + neran.status() + " " + neran.phase() + " active " + neran.aiActive()
                            + " age " + neran.tickCount + " pose " + neran.getPose() + " riding " + neran.getVehicle() + " goals " + goals(neran)
                            + " new way " + neran.getNavigation().createPath(neran.homePos(), 1));
                }
            }
        });
    }

    private static String goals(ColonistEntity neran) {
        try {
            java.lang.reflect.Field field = net.minecraft.world.entity.Mob.class.getDeclaredField("goalSelector");
            field.setAccessible(true);
            return ((net.minecraft.world.entity.ai.goal.GoalSelector) field.get(neran)).getAvailableGoals().stream()
                    .filter(net.minecraft.world.entity.ai.goal.WrappedGoal::isRunning).map(g -> g.getGoal().getClass().getSimpleName())
                    .toList().toString();
        } catch (ReflectiveOperationException e) {
            return e.toString();
        }
    }

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().get(0);
    }

    private static int stored(MinecraftServer server, UUID id, Item item) {
        return ColonyStorage.stacks(server, id).stream().filter(s -> s.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    private interface Until {
        boolean test(MinecraftServer server);
    }

    private void await(ClientGameTestContext context, TestSingleplayerContext world, String what, int ticks,
            Until until, UUID id) {
        for (int i = 0; i < ticks; i += 5) {
            if (world.getServer().computeOnServer(until::test)) {
                System.out.println(LOG + what + " after " + i + " ticks");
                return;
            }
            context.waitTicks(5);
        }
        report(world, id);
        world.getServer().runOnServer(server -> {
            for (ColonistEntity neran : Population.colonistsOf(level(server), colony(server, id))) {
                System.out.println(LOG + neran.professionId() + " " + neran.status() + " " + neran.blockPosition() + " "
                        + za.co.neroland.nerocolonies.entity.ai.WorkGoal.whyNot(neran, true) + " at work for " + neran.jobStationPos() + " target "
                        + neran.workMemory().activeTarget(level(server).getGameTime()) + " way " + neran.getNavigation().getPath()
                        + " holds " + neran.inventory().getItems() + " goals " + goals(neran));
            }
        });
        world.getServer().runOnServer(server -> level(server).getEntitiesOfClass(ItemEntity.class, everywhere())
                .forEach(item -> System.out.println(LOG + item.getItem() + " lies at " + item.position())));
        shot(context, "timed_out");
        throw new AssertionError(LOG + "timed out: " + what);
    }

    private static void give(MinecraftServer server, UUID id, Item item, int count) {
        for (int left = count; left > 0;) {
            ItemStack stack = new ItemStack(item);
            stack.setCount(Math.min(left, stack.getMaxStackSize()));
            left -= stack.getCount();
            ColonyStorage.insertAnywhere(server, id, stack);
        }
    }

    private static void place(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
        Block block = state.getBlock();
        level.setBlockAndUpdate(pos, state);
        block.setPlacedBy(level, pos, state, player, new ItemStack(block));
    }

    private static ServerLevel level(MinecraftServer server) {
        return server.overworld();
    }

    private static Colony colony(MinecraftServer server, UUID id) {
        return za.co.neroland.nerocolonies.colony.ColonyState.get(server).colony(id);
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(LOG + what);
        }
        System.out.println(LOG + "ok: " + what);
    }

    private static void command(ClientGameTestContext context, String command) {
        context.runOnClient(mc -> mc.player.connection.sendCommand(command));
        context.waitTicks(5);
    }

    private static void look(ClientGameTestContext context, TestSingleplayerContext world, Vec3 at, Vec3 to) {
        Vec3 way = to.subtract(at.add(0, 1.62D, 0));
        double yaw = Math.toDegrees(Math.atan2(-way.x, way.z));
        double pitch = -Math.toDegrees(Math.atan2(way.y, Math.sqrt(way.x * way.x + way.z * way.z)));
        context.runOnClient(mc -> {
            mc.player.getAbilities().flying = true;
            mc.player.onUpdateAbilities();
        });
        world.getServer().runCommand(String.format(java.util.Locale.ROOT, "tp @a %.2f %.2f %.2f %.1f %.1f", at.x, at.y,
                at.z, yaw, pitch));
        context.waitTicks(10);
    }

    private void shot(ClientGameTestContext context, String name) {
        context.getInput().setCursorPos(2, 2); // no hover text in the picture
        context.waitTicks(2);
        context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix().withSize(1920, 1080)
                .withDestinationDir(this.out));
    }
}
