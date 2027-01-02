package za.co.neroland.nerocolonies.gallery;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;

import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import za.co.neroland.nerocolonies.block.ColonyGateBlock;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyApi;
import za.co.neroland.nerocolonies.colony.ColonyConstruction;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyStage;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.colony.Population;
import za.co.neroland.nerocolonies.colony.walls.ColonyWalls;
import za.co.neroland.nerocolonies.colony.walls.WallDesk;
import za.co.neroland.nerocolonies.content.Blueprint;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.registry.NeroColoniesBlocks;
import za.co.neroland.nerolandcore.config.ConfigManager;

/**
 * DEV ONLY: a colony builds a wall around itself, its gates shut at night and open for Nerans, and the alarm bell
 * sends Nerans indoors and Guards up on the wall (since 2.0.0). Run it with
 * {@code ./gradlew :fabric:26.4.1:checkWalls}; the pictures go to {@code build/walls-check}.
 */
@SuppressWarnings("UnstableApiUsage")
public final class WallsClientGameTest implements FabricClientGameTest {

    private static final String LOG = "[walls-check] ";

    private Path out;
    private int y;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("neroland.walls.check")) {
            return; // another client game test run of this source set
        }
        this.out = Path.of(System.getProperty("neroland.walls.outDir"));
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
        overview(context, world);
        context.waitTicks(100);
        config(world, Map.of("maxAutoStructures", "0", "colonyTickIntervalTicks", "20", "wallBlocksPerCycle", "0",
                "breedingEnabled", "false"));
        world.getServer().runOnServer(this::hill);
        UUID id = world.getServer().computeOnServer(this::found);
        context.waitTicks(40);

        // The wall, in wood, over the hill.
        world.getServer().runCommand("gamemode creative @a");
        command(context, "nerocolonies walls around");
        context.waitTicks(20);
        int planned = world.getServer().computeOnServer(server -> view(server, id).waiting());
        check(planned > 800, "a wall around the colony is planned: " + planned + " blocks");
        await(context, world, "Builders lay some of it by hand", 6000, server -> view(server, id).standing() >= 40, id);
        Vec3 builder = world.getServer().computeOnServer(server -> Population.colonistsOf(level(server), colony(server, id))
                .stream().filter(neran -> Identifier.parse("nerocolonies:builder").equals(neran.professionId()))
                .max(java.util.Comparator.comparingDouble(neran -> neran.position().length())).orElseThrow().position());
        world.getServer().runCommand("gamemode spectator @a");
        look(context, world, builder.add(builder.x > 0 ? -5 : 5, 3, builder.z > 0 ? -5 : 5), builder.add(0, 1, 0));
        shot(context, "building");
        overview(context, world);
        config(world, Map.of("wallBlocksPerCycle", "40"));
        await(context, world, "the wooden wall stands", 12000, server -> view(server, id).waiting() == 0
                && view(server, id).standing() > 800, id);
        report(world, id);
        check(world.getServer().computeOnServer(server -> view(server, id).gates() >= 4), "it has a gate on every side");
        check(world.getServer().computeOnServer(server -> view(server, id).towers() >= 4), "and towers");
        overview(context, world);
        context.waitTicks(40);
        shot(context, "town_wood");
        world.getServer().runCommand("gamemode creative @a");
        BlockPos gate = world.getServer().computeOnServer(server -> walls(server, id).gatePlaces().stream()
                .max(java.util.Comparator.comparingInt(BlockPos::getZ)).orElseThrow());
        look(context, world, Vec3.atCenterOf(gate).add(7, 2, 12), Vec3.atCenterOf(gate).add(0, 1, 0));
        shot(context, "gate_wood");
        BlockPos tower = world.getServer().computeOnServer(server -> walls(server, id).towerPlaces().stream()
                .max(java.util.Comparator.comparingInt(pos -> pos.getZ() + pos.getX())).orElseThrow());
        look(context, world, Vec3.atCenterOf(tower).add(-14, 4, -9), Vec3.atCenterOf(tower).add(-4, -1, 0));
        shot(context, "tower_wood");
        world.getServer().runOnServer(server -> level(server).destroyBlock(gate.above(4), false));
        await(context, world, "a broken wall block is laid again", 2400, server -> view(server, id).waiting() == 0
                && !level(server).getBlockState(gate.above(4)).isAir(), id);

        // A farm outside: its Farmers go through the gates, and come home at night.
        world.getServer().runOnServer(server -> raise(server, id, "nerocolonies:homestead_farm", 36, this.y - 1, -6));
        await(context, world, "a Neran goes out to work", 9000, server -> outside(server, id) != null, id);
        Vec3 away = world.getServer().computeOnServer(server -> outside(server, id).position());
        look(context, world, away.add(9, 6, 11), away.add(0, 1, 0));
        shot(context, "outside");
        check(world.getServer().computeOnServer(server -> gates(server, id, true)), "gates stand open by day");
        world.getServer().runCommand("gamemode spectator @a");
        look(context, world, Vec3.atCenterOf(gate).add(7, 2, 12), Vec3.atCenterOf(gate).add(0, 1, 0));
        world.getServer().runCommand("time set 14000");
        await(context, world, "a gate opens for a Neran at night", 6000, server -> walls(server, id).gatePlaces().stream()
                .anyMatch(pos -> level(server).getBlockState(pos).getValue(ColonyGateBlock.OPEN))
                && walls(server, id).gatePlaces().stream().anyMatch(pos -> !level(server).getBlockState(pos)
                        .getValue(ColonyGateBlock.OPEN)), id);
        await(context, world, "everybody is home and every gate is shut", 9000, server -> outside(server, id) == null
                && gates(server, id, false), id);
        world.getServer().runCommand("effect give @a minecraft:night_vision infinite 0 true");
        look(context, world, Vec3.atCenterOf(gate).add(7, 2, 12), Vec3.atCenterOf(gate).add(0, 1, 0));
        shot(context, "gate_night");
        world.getServer().runCommand("gamemode creative @a");
        look(context, world, Vec3.atCenterOf(gate).add(0, 0, 2), Vec3.atCenterOf(gate).add(0, 1, 0));
        await(context, world, "a gate opens for its owner", 200, server -> level(server).getBlockState(gate)
                .getValue(ColonyGateBlock.OPEN), id);
        world.getServer().runCommand("gamemode spectator @a");
        overview(context, world);
        await(context, world, "and shuts behind them", 400, server -> gates(server, id, false), id);

        // Stone. The old blocks come back.
        world.getServer().runCommand("gamemode creative @a");
        world.getServer().runCommand("time set 3000");
        int logs = world.getServer().computeOnServer(server -> stored(server, id, Items.SPRUCE_LOG));
        command(context, "nerocolonies walls upgrade stone");
        await(context, world, "the wall is stone", 12000, server -> view(server, id).waiting() == 0
                && "stone".equals(view(server, id).grade()), id);
        check(world.getServer().computeOnServer(server -> stored(server, id, Items.SPRUCE_LOG)) > logs + 300,
                "the logs are back in storage");
        overview(context, world);
        context.waitTicks(40);
        shot(context, "town_stone");
        look(context, world, Vec3.atCenterOf(gate).add(7, 2, 12), Vec3.atCenterOf(gate).add(0, 1, 0));
        shot(context, "gate_stone");
        look(context, world, Vec3.atCenterOf(tower).add(-14, 4, -9), Vec3.atCenterOf(tower).add(-4, -1, 0));
        shot(context, "tower_stone");

        // The bell, by hand.
        BlockPos bell = new BlockPos(2, this.y, -4);
        world.getServer().runOnServer(server -> {
            place(level(server), player(server), bell, NeroColoniesBlocks.ALARM_BELL.get().defaultBlockState());
            List<ColonistEntity> adults = Population.colonistsOf(level(server), colony(server, id)).stream()
                    .filter(neran -> !neran.isChildNeran()).toList();
            for (int i = 0; i < 4; i++) {
                adults.get(i).setProfession(Identifier.parse("nerocolonies:guard"));
            }
        });
        check(world.getServer().computeOnServer(server -> view(server, id).bells() == 1), "the bell is the colony's");
        look(context, world, Vec3.atCenterOf(bell).add(2.5D, -0.4D, 3), Vec3.atCenterOf(bell));
        shot(context, "bell");
        world.getServer().runCommand("gamemode spectator @a");
        overview(context, world);
        context.waitTicks(200);
        world.getServer().runCommand("gamemode creative @a");
        command(context, "nerocolonies bell ring");
        world.getServer().runCommand("gamemode spectator @a");
        check(world.getServer().computeOnServer(server -> "hand".equals(view(server, id).cause())), "it rings");
        await(context, world, "two Guards stand on the wall", 1100, server -> onWall(server, id).size() >= 2, id);
        check(world.getServer().computeOnServer(server -> gates(server, id, false)), "the gates are shut");
        ring(context, world, id, "everybody else is indoors", server -> indoors(server, id));
        Vec3 guard = world.getServer().computeOnServer(server -> onWall(server, id).isEmpty() ? null
                : onWall(server, id).get(0).position());
        check(guard != null, "a Guard is still up there");
        look(context, world, guard.add(guard.x > 0 ? -6 : 6, 2, guard.z > 0 ? -6 : 6), guard.add(0, 1, 0));
        shot(context, "guards");
        world.getServer().runCommand("gamemode creative @a");
        command(context, "nerocolonies bell clear");
        world.getServer().runCommand("gamemode spectator @a");
        check(world.getServer().computeOnServer(server -> view(server, id).cause().isEmpty()), "all clear");
        await(context, world, "the gates open again", 200, server -> gates(server, id, true), id);
        await(context, world, "and Nerans come out", 2400, server -> !indoors(server, id) && onWall(server, id).isEmpty(), id);

        // The bell, by itself: a pack of husks behind the farm, too far from the wall for the Guards to go for them.
        world.getServer().runCommand("difficulty normal");
        BlockPos east = world.getServer().computeOnServer(server -> walls(server, id).gatePlaces().stream()
                .max(java.util.Comparator.comparingInt(BlockPos::getX)).orElseThrow());
        int far = Math.min(east.getX() + 19, world.getServer().computeOnServer(server -> colony(server, id).claimRadius()) - 1);
        for (int i = 0; i < 4; i++) {
            world.getServer().runCommand(String.format("summon minecraft:husk %d %d %d {NoAI:1b,PersistenceRequired:1b}",
                    far, this.y, 2 * i - 5));
        }
        await(context, world, "the bell rings by itself", 400, server -> "mobs".equals(view(server, id).cause()), id);
        await(context, world, "Guards stand on the wall near the danger", 1500, server -> onWall(server, id).stream()
                .anyMatch(up -> up.blockPosition().distManhattan(east) < 30), id);
        look(context, world, Vec3.atCenterOf(east).add(14, 3, 9), Vec3.atCenterOf(east).add(0, 1, 0));
        shot(context, "alarm");
        world.getServer().runCommand("kill @e[type=minecraft:husk]");
        await(context, world, "the bell gives the all clear", 1200, server -> view(server, id).cause().isEmpty(), id);
        await(context, world, "work goes on", 2400, server -> !indoors(server, id), id);

        // Alloy, and then no wall at all.
        world.getServer().runCommand("gamemode creative @a");
        command(context, "nerocolonies walls upgrade alloy");
        await(context, world, "the wall is alloy", 12000, server -> view(server, id).waiting() == 0
                && "alloy".equals(view(server, id).grade()), id);
        look(context, world, Vec3.atCenterOf(gate).add(7, 2, 12), Vec3.atCenterOf(gate).add(0, 1, 0));
        shot(context, "gate_alloy");
        look(context, world, Vec3.atCenterOf(tower).add(-14, 4, -9), Vec3.atCenterOf(tower).add(-4, -1, 0));
        shot(context, "tower_alloy");
        Item alloy = NeroColoniesBlocks.ALLOY_WALL.get().asItem();
        int walls = world.getServer().computeOnServer(server -> stored(server, id, alloy));
        command(context, "nerocolonies walls remove all");
        await(context, world, "the wall is taken down", 12000, server -> view(server, id).standing() == 0
                && view(server, id).leaving() == 0, id);
        check(world.getServer().computeOnServer(server -> stored(server, id, alloy)) > walls + 300,
                "its blocks are back in storage");
        check(world.getServer().computeOnServer(server -> level(server).getBlockState(gate).isAir()), "nothing is left");
        System.out.println(LOG + "all checks passed");
    }

    /** Waits for something while the bell rings, with the alarm kept up. */
    private void ring(ClientGameTestContext context, TestSingleplayerContext world, UUID id, String what, Until until) {
        for (int i = 0; i < 3; i++) {
            for (int t = 0; t < 1000; t += 5) {
                if (world.getServer().computeOnServer(until::test)) {
                    System.out.println(LOG + what + " after " + (i * 1000 + t) + " ticks");
                    return;
                }
                context.waitTicks(5);
            }
            if (world.getServer().computeOnServer(server -> view(server, id).cause().isEmpty())) {
                world.getServer().runCommand("gamemode creative @a");
                command(context, "nerocolonies bell ring");
                world.getServer().runCommand("gamemode spectator @a");
            }
        }
        report(world, id);
        shot(context, "timed_out");
        throw new AssertionError(LOG + "timed out: " + what);
    }

    private void overview(ClientGameTestContext context, TestSingleplayerContext world) {
        look(context, world, new Vec3(20, this.y + 34, 44), new Vec3(4, this.y, 2));
    }

    // ------------------------------------------------------------------------------------------------------------

    /** A low hill under the western side. */
    private void hill(MinecraftServer server) {
        for (int x = -34; x <= -18; x++) {
            for (int z = -14; z <= 12; z++) {
                int up = Math.min(4, Math.min(Math.min(x + 35, -17 - x), Math.min(z + 15, 13 - z)) / 2);
                for (int i = 0; i < up; i++) {
                    level(server).setBlock(new BlockPos(x, this.y + i, z), (i == up - 1 ? Blocks.GRASS_BLOCK : Blocks.DIRT)
                            .defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
    }

    private UUID found(MinecraftServer server) {
        ServerLevel level = level(server);
        ServerPlayer player = player(server);
        BlockPos beacon = new BlockPos(0, this.y, 0);
        place(level, player, beacon, NeroColoniesBlocks.COLONY_BEACON.get().defaultBlockState());
        UUID id = ColonyApi.colonyAt(level, beacon).colonyId();
        for (int i = 0; i < 10; i++) {
            place(level, player, new BlockPos(3 + i % 5, this.y, 3 + i / 5),
                    NeroColoniesBlocks.STORAGE_CRATE.get().defaultBlockState());
        }
        raise(server, id, "nerocolonies:longhouse", -14, this.y - 1, 8);
        raise(server, id, "nerocolonies:longhouse", 2, this.y - 1, 8);
        raise(server, id, "nerocolonies:longhouse", -14, this.y - 1, -20);
        raise(server, id, "nerocolonies:barracks", 2, this.y - 1, -20);
        raise(server, id, "nerocolonies:canteen", -14, this.y - 1, -5);
        raise(server, id, "nerocolonies:workshop_hall", 11, this.y - 1, -5);
        give(server, id, Items.BREAD, 512);
        for (Item tool : List.of(Items.IRON_AXE, Items.IRON_PICKAXE, Items.IRON_SHOVEL, Items.IRON_HOE, Items.IRON_SWORD)) {
            give(server, id, tool, 8);
        }
        give(server, id, Items.SPRUCE_LOG, 1280);
        give(server, id, Items.SPRUCE_PLANKS, 1536);
        give(server, id, Items.STONE_BRICKS, 2048);
        give(server, id, Items.IRON_INGOT, 256);
        give(server, id, Items.LANTERN, 64);
        give(server, id, Items.LADDER, 128);
        give(server, id, Items.DEEPSLATE_TILES, 1024);
        give(server, id, NeroColoniesBlocks.ALLOY_WALL.get().asItem(), 1536);
        ColonyLife.get(server).life(id).setStage(ColonyStage.SETTLED);
        ColonyLife.get(server).touch();
        settle(server, id);
        return id;
    }

    /** Enough people to make a town. */
    private static void settle(MinecraftServer server, UUID id) {
        Colony colony = colony(server, id);
        while (Population.colonistsOf(level(server), colony).size() < 16) {
            if (Population.spawnFounders(level(server), colony) == 0) {
                break;
            }
            Population.invalidate(id);
        }
    }

    /** Puts a finished building up and files it, as the colony's own Builders would have. */
    private static void raise(MinecraftServer server, UUID id, String name, int x, int floor, int z) {
        Blueprint blueprint = ColonyDefinitions.blueprintsForServer(server).get(Identifier.parse(name));
        if (blueprint == null) {
            throw new AssertionError(LOG + "no blueprint " + name);
        }
        BlockPos origin = new BlockPos(x, floor, z);
        for (BlockPos cell : blueprint.buildOrder()) {
            BlockState state = blueprint.stateAt(cell.getX(), cell.getY(), cell.getZ(), Rotation.NONE);
            if (state != null) {
                level(server).setBlock(origin.offset(cell), state, Block.UPDATE_ALL);
            }
        }
        ColonyConstruction.get(server).plan(id).recordStructure(
                new ColonyConstruction.Structure(blueprint.id(), origin, Rotation.NONE, blueprint.level()));
        ColonyConstruction.get(server).touch();
        za.co.neroland.nerocolonies.colony.ColonyBuildings.invalidate(id);
    }

    private static WallDesk.View view(MinecraftServer server, UUID id) {
        return WallDesk.view(server, colony(server, id));
    }

    private static ColonyWalls.Account walls(MinecraftServer server, UUID id) {
        return ColonyWalls.get(server).peek(id);
    }

    private static boolean gates(MinecraftServer server, UUID id, boolean open) {
        return walls(server, id).gatePlaces().stream().map(pos -> level(server).getBlockState(pos)).allMatch(state ->
                state.getBlock() instanceof ColonyGateBlock && state.getValue(ColonyGateBlock.OPEN) == open);
    }

    /** A Neran on the far side of the eastern wall, or null. */
    private static ColonistEntity outside(MinecraftServer server, UUID id) {
        int east = walls(server, id).gatePlaces().stream().mapToInt(BlockPos::getX).max().orElseThrow();
        return Population.colonistsOf(level(server), colony(server, id)).stream().filter(neran -> neran.getX() > east + 2)
                .findFirst().orElse(null);
    }

    private static List<ColonistEntity> onWall(MinecraftServer server, UUID id) {
        ColonyWalls.Account account = walls(server, id);
        return Population.colonistsOf(level(server), colony(server, id)).stream().filter(neran -> neran.isGuard()
                && account.under().containsKey(za.co.neroland.nerocolonies.colony.Paths.pack(neran.getBlockX(), neran.getBlockZ()))
                && neran.getBlockY() > account.under().get(za.co.neroland.nerocolonies.colony.Paths.pack(neran.getBlockX(),
                        neran.getBlockZ())) + 2).toList();
    }

    private static boolean indoors(MinecraftServer server, UUID id) {
        return Population.colonistsOf(level(server), colony(server, id)).stream().filter(neran -> !neran.isGuard())
                .noneMatch(neran -> level(server).canSeeSky(neran.blockPosition().above()));
    }

    private static void report(TestSingleplayerContext world, UUID id) {
        world.getServer().runOnServer(server -> {
            System.out.println(LOG + view(server, id));
            for (ColonistEntity neran : Population.colonistsOf(level(server), colony(server, id))) {
                System.out.println(LOG + neran.professionId() + " " + neran.status() + " " + neran.blockPosition() + " home "
                        + neran.homePos() + " work " + neran.jobStationPos() + " sky "
                        + level(server).canSeeSky(neran.blockPosition().above()) + " goals " + goals(neran) + " way "
                        + neran.getNavigation().getPath());
            }
        });
    }

    private static void config(TestSingleplayerContext world, Map<String, String> settings) {
        world.getServer().runOnServer(server -> {
            Map<String, String> all = new HashMap<>();
            settings.forEach((key, value) -> all.put("nerocolonies:" + key, value));
            ConfigManager.applyServerValues(all); // for this game only, the file stays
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
        shot(context, "timed_out");
        overview(context, world);
        shot(context, "timed_out_overview");
        throw new AssertionError(LOG + "timed out: " + what);
    }

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().get(0);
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
