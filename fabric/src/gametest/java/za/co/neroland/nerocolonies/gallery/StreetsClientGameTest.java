package za.co.neroland.nerocolonies.gallery;

import java.nio.file.Path;
import java.util.Comparator;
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
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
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
import za.co.neroland.nerocolonies.colony.streets.StreetPart;
import za.co.neroland.nerocolonies.colony.streets.Trams;
import za.co.neroland.nerocolonies.content.Blueprint;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.TramEntity;
import za.co.neroland.nerocolonies.registry.NeroColoniesBlocks;
import za.co.neroland.nerolandcore.config.ConfigManager;

/**
 * DEV ONLY: a colony on both sides of a canal and up a hill builds a bridge, stairs, streets and a tram line (since
 * 2.0.0), and Nerans and the player use them. Run it with {@code ./gradlew :fabric:26.4.1:checkStreets}; the
 * pictures go to {@code build/streets-check}.
 */
@SuppressWarnings("UnstableApiUsage")
public final class StreetsClientGameTest implements FabricClientGameTest {

    private static final String LOG = "[streets-check] ";

    private Path out;
    private int y;
    /** Whether day and night take turns while the check waits, so that Nerans walk between home and work. */
    private boolean commute;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("neroland.streets.check")) {
            return; // another client game test run of this source set
        }
        this.out = Path.of(System.getProperty("neroland.streets.outDir"));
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
        look(context, world, new Vec3(8, this.y + 34, 44), new Vec3(4, this.y, 0));
        context.waitTicks(100);
        // A quick colony that puts up no buildings of its own and sees a path as busy early.
        config(world, Map.of("maxAutoStructures", "0", "colonyTickIntervalTicks", "20", "busyPathSteps", "4",
                "streetBlocksPerCycle", "24", "pathCellsPerCycle", "24", "breedingEnabled", "false"));
        world.getServer().runOnServer(this::landscape);
        UUID id = world.getServer().computeOnServer(this::found);
        context.waitTicks(40);

        // Paths, and with them the bridge over the canal and the stairs up the hill.
        await(context, world, "every path is laid", 6000, server -> {
            ColonyPaths.Network network = ColonyPaths.get(server).peek(id);
            StreetDesk.View view = view(server, id);
            return network != null && network.laid().size() > 40 && view != null && view.bridges() > 0
                    && places(server, id, StreetPart.DECK).stream().anyMatch(pos -> pos.getX() < 0)
                    && view.waiting() == 0;
        }, id);
        report(world, id);
        check(places(world, id, StreetPart.DECK).size() >= 18, "a bridge three blocks wide crosses the canal");
        check(!places(world, id, StreetPart.RAIL).isEmpty(), "it has railings");
        look(context, world, new Vec3(8, this.y + 34, 44), new Vec3(4, this.y, 0));
        shot(context, "town_paths");
        BlockPos deck = middle(places(world, id, StreetPart.DECK).stream().filter(pos -> pos.getX() >= 13).toList());
        look(context, world, Vec3.atCenterOf(deck).add(-2, 4, 12), Vec3.atCenterOf(deck));
        shot(context, "bridge");
        BlockPos stair = middle(places(world, id, StreetPart.DECK).stream().filter(pos -> pos.getX() < 0).toList());
        look(context, world, Vec3.atCenterOf(stair).add(9, 4, 8), Vec3.atCenterOf(stair));
        shot(context, "stairs");

        // Streets where many walk, and the tram line of a Thriving colony.
        world.getServer().runOnServer(server -> {
            stock(server, id);
            settle(server, id);
            ColonyLife.get(server).life(id).setStage(ColonyStage.THRIVING);
            ColonyLife.get(server).touch();
        });
        this.commute = true;
        await(context, world, "busy paths become streets", 12000, server -> view(server, id).wide()
                + view(server, id).street() > 30, id);
        this.commute = false;
        world.getServer().runCommand("time set 3000");
        report(world, id);
        command(context, String.format("nerocolonies streets draw %d %d %d %d %d %d", -12, this.y, 8, 10, this.y, 8));
        command(context, String.format("nerocolonies streets draw %d %d %d %d %d %d", 10, this.y, 8, 40, this.y, 8));
        await(context, world, "a drawn street with lamps and signs", 9000, server -> view(server, id).street() > 20
                && view(server, id).lamps() >= 3 && view(server, id).signs() >= 1, id);
        report(world, id);
        look(context, world, new Vec3(8, this.y + 34, 44), new Vec3(4, this.y, 0));
        context.waitTicks(40);
        shot(context, "town_streets");
        look(context, world, new Vec3(-14, this.y + 2, 9), new Vec3(4, this.y, 7));
        shot(context, "street");
        BlockPos lamp = places(world, id, StreetPart.LAMP).get(0);
        look(context, world, Vec3.atCenterOf(lamp).add(3, 1, 4), Vec3.atCenterOf(lamp).add(0, 1, 0));
        shot(context, "lamp");
        List<BlockPos> signs = places(world, id, StreetPart.SIGN);
        for (int i = 0; i < Math.min(2, signs.size()); i++) {
            BlockPos sign = signs.get(i);
            Vec3 front = world.getServer().computeOnServer(server -> Vec3.directionFromRotation(0,
                    level(server).getBlockState(sign).getValue(net.minecraft.world.level.block.StandingSignBlock.ROTATION)
                            * 22.5F));
            look(context, world, Vec3.atCenterOf(sign).add(front.scale(2.2D)).add(0.4D, -0.6D, 0),
                    Vec3.atCenterOf(sign).add(0, 0.3D, 0));
            shot(context, "sign_" + (i + 1));
        }

        // A kerb that is dug up is laid again.
        BlockPos kerb = lamp.below(); // the hardest one: a lamp post stands on it
        world.getServer().runOnServer(server -> {
            level(server).destroyBlock(kerb, false);
            level(server).destroyBlock(lamp.above(2), false);
        });
        await(context, world, "a dug-up kerb is laid again", 1200, server -> !level(server).getBlockState(kerb).isAir(), id);
        await(context, world, "a broken street lamp is mended", 1200,
                server -> level(server).getBlockState(lamp.above(2)).is(net.minecraft.world.level.block.Blocks.LANTERN), id);

        // The tram.
        await(context, world, "a tram line of the colony's own", 9000, server -> Trams.running(id), id);
        report(world, id);
        int stops = world.getServer().computeOnServer(server -> view(server, id).stops());
        check(stops >= 2, "the colony chose its stops");
        command(context, String.format("nerocolonies tram stop %d %d %d", 38, this.y, 8));
        command(context, String.format("nerocolonies tram stop %d %d %d", -10, this.y, 8));
        context.waitTicks(200);
        await(context, world, "the line runs with the player's stops", 9000, server -> Trams.running(id)
                && view(server, id).stops() > stops && Trams.car(id) != null, id);
        report(world, id);
        check(world.getServer().computeOnServer(server -> view(server, id).track() == view(server, id).track()
                && places(server, id, StreetPart.TRACK).stream().allMatch(pos -> level(server).getBlockState(pos)
                        .is(NeroColoniesBlocks.TRAM_TRACK.get()))), "all of its track stands");
        look(context, world, new Vec3(8, this.y + 34, 44), new Vec3(4, this.y, 0));
        context.waitTicks(40);
        shot(context, "town_tram");
        Vec3[] car = car(world, id);
        look(context, world, car[0].add(car[1].yRot((float) Math.PI / 4).scale(6.5D)).add(0, 1.2D, 0), car[0].add(0, 1, 0));
        shot(context, "tram_front");
        look(context, world, car[0].add(car[1].yRot((float) Math.PI / 2).scale(-5)).add(0, 1.8D, 0), car[0].add(0, 1, 0));
        shot(context, "tram_side");
        BlockPos stop = world.getServer().computeOnServer(server -> places(server, id, StreetPart.STOP).get(0));
        look(context, world, Vec3.atCenterOf(stop).add(4, 1, 4), Vec3.atCenterOf(stop));
        shot(context, "tram_stop");

        // Nerans ride when it is quicker.
        config(world, Map.of("colonyTickIntervalTicks", "100"));
        this.commute = true;
        await(context, world, "Nerans ride the tram", 12000, server -> Trams.car(id) != null && Trams.car(id)
                .getPassengers().stream().anyMatch(rider -> rider instanceof ColonistEntity), id);
        this.commute = false;
        world.getServer().runCommand("time set 3000");
        follow(context, world, id, "tram_nerans");
        int nerans = world.getServer().computeOnServer(server -> nerans(server, id));

        // Nobody is lost when everybody is far away and comes back.
        world.getServer().runCommand("tp @a 3000 100 3000");
        context.waitTicks(200);
        look(context, world, new Vec3(8, this.y + 34, 44), new Vec3(4, this.y, 0));
        context.waitTicks(200);
        await(context, world, "the tram is back with one car", 1200, server -> Trams.car(id) != null
                && level(server).getEntitiesOfClass(TramEntity.class, everywhere()).size() == 1, id);
        check(world.getServer().computeOnServer(server -> nerans(server, id)) >= nerans, "every Neran is still there");

        // The player rides, and the line is taken up under them.
        await(context, world, "the player gets on", 2400, server -> {
            TramEntity tram = Trams.car(id);
            if (tram != null && tram.boarding() && tram.hasRoom()) {
                player(server).getAbilities().flying = false;
                player(server).onUpdateAbilities();
                player(server).teleportTo(tram.getX(), tram.getY() + 0.5D, tram.getZ() + 1.5D);
                Trams.boardPlayer(player(server), tram);
            }
            return player(server).getVehicle() instanceof TramEntity;
        }, id);
        Vec3 from = world.getServer().computeOnServer(server -> player(server).position());
        await(context, world, "the tram takes the player along", 1200, server -> player(server).position()
                .distanceTo(from) > 12, id);
        Vec3 ahead = car(world, id)[1];
        context.runOnClient(mc -> {
            mc.player.setYRot((float) Math.toDegrees(Math.atan2(-ahead.x, ahead.z)));
            mc.player.setXRot(8.0F);
        });
        context.waitTicks(5);
        shot(context, "tram_ride");
        command(context, "nerocolonies tram clear");
        context.waitTicks(20);
        check(world.getServer().computeOnServer(server -> player(server).getVehicle() == null
                && level(server).noCollision(player(server))), "the player is set down beside the track");
        check(world.getServer().computeOnServer(server -> level(server).getEntitiesOfClass(TramEntity.class, everywhere())
                .isEmpty()), "the car is gone with its line");
        check(world.getServer().computeOnServer(server -> nerans(server, id)) >= nerans, "and no Neran went with it");
        await(context, world, "the track is taken up", 6000, server -> places(server, id, StreetPart.TRACK).isEmpty(), id);

        // A handcart. The goods lie within a Porter's round (24 blocks). The player only watches, and picks nothing up.
        world.getServer().runCommand("gamemode spectator @a");
        this.commute = false;
        world.getServer().runCommand("time set 1000");
        world.getServer().runOnServer(server -> {
            ColonistEntity porter = Population.colonistsOf(level(server), colony(server, id)).stream()
                    .filter(neran -> !neran.isChildNeran()).findFirst().orElseThrow();
            porter.setProfession(Identifier.parse("nerocolonies:porter"));
        });
        int before = world.getServer().computeOnServer(server -> total(server, id, Items.COPPER_INGOT));
        world.getServer().runOnServer(server -> {
            for (int i = 0; i < 8; i++) {
                ItemEntity loose = new ItemEntity(level(server), -14 + i * 0.5D, this.y + 1, 8.5D, new ItemStack(Items.COPPER_INGOT, 64));
                loose.setUnlimitedLifetime();
                level(server).addFreshEntity(loose);
            }
        });
        await(context, world, "a Porter pushes a handcart", 6000, server -> cart(server, id) != null, id);
        Vec3 porter = world.getServer().computeOnServer(server -> cart(server, id).position());
        look(context, world, porter.add(3.5D, 0.6D, 3.5D), porter.add(0, 0.8D, 0));
        for (int i = 0; i < 3; i++) {
            Vec3 now = world.getServer().computeOnServer(server -> cart(server, id) == null ? null
                    : cart(server, id).position());
            if (now != null) {
                look(context, world, now.add(3.0D, 0.6D, 3.0D), now.add(0, 0.8D, 0));
            }
            shot(context, "handcart_" + (i + 1));
        }
        await(context, world, "every ingot is in storage once", 6000, server -> stored(server, id, Items.COPPER_INGOT)
                == before + 512 && total(server, id, Items.COPPER_INGOT) == before + 512, id);

        world.getServer().runCommand("gamemode creative @a");

        // Streets by night.
        world.getServer().runCommand("time set 15500");
        look(context, world, new Vec3(-14, this.y + 4, 16), new Vec3(6, this.y, 5));
        context.waitTicks(40);
        shot(context, "street_night");
        context.runOnClient(mc -> mc.gui.hud.toggle());
        command(context, "nerocolonies streets");
        context.waitTicks(10);
        shot(context, "streets_command");
        System.out.println(LOG + "all checks passed");
    }

    // ------------------------------------------------------------------------------------------------------------

    /** A canal across the whole claim and a hill four blocks high. */
    private void landscape(MinecraftServer server) {
        ServerLevel level = level(server);
        for (int z = -60; z <= 60; z++) {
            for (int x = 14; x <= 19; x++) {
                for (int down = 1; down <= 3; down++) {
                    level.setBlock(new BlockPos(x, this.y - down, z), Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
        for (int x = -42; x <= -18; x++) {
            for (int z = -38; z <= -14; z++) {
                for (int up = 0; up < 4; up++) {
                    level.setBlock(new BlockPos(x, this.y + up, z), (up == 3 ? Blocks.GRASS_BLOCK : Blocks.DIRT)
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
        for (int i = 0; i < 8; i++) {
            place(level, player, new BlockPos(3 + i % 4, this.y, 3 + i / 4),
                    NeroColoniesBlocks.STORAGE_CRATE.get().defaultBlockState());
        }
        raise(server, id, "nerocolonies:longhouse", -36, this.y + 3, -34);
        raise(server, id, "nerocolonies:longhouse", -36, this.y - 1, 14);
        raise(server, id, "nerocolonies:longhouse", 26, this.y - 1, 14);
        raise(server, id, "nerocolonies:longhouse", 26, this.y - 1, -24);
        raise(server, id, "nerocolonies:canteen", 26, this.y - 1, -8);
        raise(server, id, "nerocolonies:workshop_hall", 26, this.y - 1, 26);
        raise(server, id, "nerocolonies:haulers_depot", -36, this.y - 1, -4);
        raise(server, id, "nerocolonies:homestead_farm", -36, this.y - 1, 28);
        raise(server, id, "nerocolonies:research_cabin", -22, this.y - 1, 30);
        raise(server, id, "nerocolonies:planning_hall", -36, this.y + 3, -24);
        raise(server, id, "nerocolonies:well_plaza", -10, this.y - 1, -24);
        raise(server, id, "nerocolonies:market_square", -12, this.y - 1, 24);
        stock(server, id);
        ColonyLife.get(server).life(id).setStage(ColonyStage.SETTLED);
        ColonyLife.get(server).touch();
        return id;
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

    private static StreetDesk.View view(MinecraftServer server, UUID id) {
        return StreetDesk.view(server, colony(server, id));
    }

    private static List<BlockPos> places(MinecraftServer server, UUID id, StreetPart part) {
        ColonyStreets.Account account = ColonyStreets.get(server).peek(id);
        return account == null ? List.of() : account.places(part);
    }

    private static List<BlockPos> places(TestSingleplayerContext world, UUID id, StreetPart part) {
        return world.getServer().computeOnServer(server -> places(server, id, part));
    }

    private static BlockPos middle(List<BlockPos> places) {
        if (places.isEmpty()) {
            throw new AssertionError(LOG + "nothing stands there");
        }
        double x = places.stream().mapToInt(BlockPos::getX).average().orElseThrow();
        double z = places.stream().mapToInt(BlockPos::getZ).average().orElseThrow();
        return places.stream().min(Comparator.comparingDouble(pos -> Math.abs(pos.getX() - x) + Math.abs(pos.getZ() - z)))
                .orElseThrow();
    }

    /** Where the tram is, and the way it looks. */
    private static Vec3[] car(TestSingleplayerContext world, UUID id) {
        return world.getServer().computeOnServer(server -> new Vec3[] {Trams.car(id).position(),
                Vec3.directionFromRotation(0, Trams.car(id).getYRot())});
    }

    /** Takes pictures of the tram while it drives. */
    private void follow(ClientGameTestContext context, TestSingleplayerContext world, UUID id, String name) {
        for (int i = 0; i < 4; i++) {
            Vec3[] car = car(world, id);
            look(context, world, car[0].add(5, 1.5D, 5), car[0].add(0, 1, 0));
            shot(context, name + "_" + (i + 1));
            context.waitTicks(40);
        }
    }

    private static int nerans(MinecraftServer server, UUID id) {
        return Population.colonistsOf(level(server), colony(server, id)).size();
    }

    private static ColonistEntity cart(MinecraftServer server, UUID id) {
        return Population.colonistsOf(level(server), colony(server, id)).stream().filter(ColonistEntity::handcart)
                .findFirst().orElse(null);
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
            if (this.commute && i % 500 == 0) {
                world.getServer().runCommand("time set " + (i / 500 % 2 == 0 ? 13000 : 1000));
            }
            context.waitTicks(5);
        }
        shot(context, "timed_out");
        look(context, world, new Vec3(26, this.y + 4, 8), new Vec3(18, this.y, 0));
        shot(context, "timed_out_bridge");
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
