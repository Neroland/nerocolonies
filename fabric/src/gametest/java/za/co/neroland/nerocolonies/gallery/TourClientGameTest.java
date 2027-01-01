package za.co.neroland.nerocolonies.gallery;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;

import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.client.ClientTour;
import za.co.neroland.nerocolonies.client.screen.ColonyBeaconScreen;
import za.co.neroland.nerocolonies.client.screen.TourScreen;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyApi;
import za.co.neroland.nerocolonies.colony.ColonyBuildings;
import za.co.neroland.nerocolonies.colony.ColonyConstruction;
import za.co.neroland.nerocolonies.colony.ColonyGallery;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.colony.Population;
import za.co.neroland.nerocolonies.colony.tour.Tours;
import za.co.neroland.nerocolonies.content.Blueprint;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.NeranStatus;
import za.co.neroland.nerocolonies.entity.TourMarkerEntity;
import za.co.neroland.nerocolonies.progression.ColonyGates;
import za.co.neroland.nerocolonies.registry.NeroColoniesBlocks;
import za.co.neroland.nerolandcore.progression.ProgressionGates;

/**
 * DEV ONLY: a real tour. A player asks at the beacon, a guide walks ahead, waits when the player falls behind, points at
 * every building and says what it does and what it needs; then a tour of one trade, one without a guide, one that the
 * alarm ends and one in the gallery. Run it with {@code ./gradlew :fabric:26.4.1:checkTour}; the pictures go to
 * {@code build/tour-check}.
 */
@SuppressWarnings("UnstableApiUsage")
public final class TourClientGameTest implements FabricClientGameTest {

    private static final String LOG = "[tour-check] ";

    private Path out;
    private int y;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("neroland.tour.check")) {
            return; // another client game test run of this source set
        }
        this.out = Path.of(System.getProperty("neroland.tour.outDir"));
        try (TestSingleplayerContext world = context.worldBuilder().adjustSettings(settings -> {
            settings.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
            settings.setAllowCommands(true);
        }).create()) {
            world.getConnection().waitForChunksRender();
            context.getInput().resizeWindow(1920, 1080);
            context.runOnClient(mc -> {
                mc.options.renderDistance().set(8);
                mc.options.broadcastOptions();
            });
            tour(context, world);
        }
    }

    private void tour(ClientGameTestContext context, TestSingleplayerContext world) {
        world.getServer().runCommand("time set 1000");
        world.getServer().runCommand("gamerule spawn_mobs false");
        world.getServer().runCommand("gamerule advance_time false");
        world.getServer().runOnServer(server -> this.y = level(server).getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0));
        UUID id = world.getServer().computeOnServer(this::found);
        look(context, world, new Vec3(0.5D, this.y, 4.0D), new Vec3(0.5D, this.y + 0.6D, 0.5D));
        await(context, world, id, "Nerans with trades", 6000,
                server -> nerans(server, id).stream().filter(n -> n.professionId() != null).count() >= 5);

        // Asking at the beacon.
        open(context, new BlockPos(0, this.y, 0));
        context.waitForScreen(ColonyBeaconScreen.class);
        context.waitTicks(25);
        context.runOnClient(mc -> set(mc.gui.screen(), "tab", 2));
        context.waitTicks(5);
        shot(context, "beacon_people");
        press(context, "cx", "tourButtonY");
        context.waitForScreen(TourScreen.class);
        context.waitTicks(25);
        shot(context, "tour_screen");
        press(context, "LEFT", "FULL_Y");
        context.waitTicks(20);
        check(world.getServer().computeOnServer(server -> glance(server) != null), "the tour has started");
        context.runOnClient(mc -> check(mc.gui.screen() == null, "and the screen is out of the way"));
        int total = world.getServer().computeOnServer(server -> glance(server).total());
        UUID guide = world.getServer().computeOnServer(server -> glance(server).guide());
        check(guide != null, "somebody guides");
        check(total >= 9, total + " stops");

        // Round the colony behind the guide, without an arm and a hotbar in the pictures.
        world.getServer().runCommand("gamerule send_command_feedback false");
        world.getServer().runCommand("gamemode spectator @a");
        context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
        int trouble = 0;
        for (int stop = 0; stop < total; stop++) {
            if (stop == 2) {
                context.runOnClient(mc -> mc.player.setDeltaMovement(Vec3.ZERO));
                await(context, world, id, "the guide waiting for a guest who stays behind", 1200,
                        server -> glance(server).waiting());
                ColonistAt at = world.getServer().computeOnServer(server -> at(server, guide));
                context.waitTicks(100);
                check(world.getServer().computeOnServer(server -> at(server, guide)).pos().distanceTo(at.pos()) < 1.5D,
                        "it stands still while it waits");
                look(context, world, at.pos().add(-7.0D, 1.5D, 9.0D), at.pos().add(0, 1.2D, 0));
                shot(context, "tour_waits");
            }
            int walked = follow(context, world, id, stop);
            Tours.Glance glance = world.getServer().computeOnServer(TourClientGameTest::glance);
            trouble += glance.trouble();
            System.out.println(LOG + "stop " + (stop + 1) + ": " + glance.kind() + " after " + walked + " ticks, "
                    + glance.trouble() + " things to look at");
            view(context, world, "tour_" + (stop + 1) + "_" + glance.kind().getPath().replace("/", "_"));
            context.getInput().pressKey(ClientTour.keys().get(0));
            context.waitTicks(10);
        }
        check(trouble > 0, "something needed attention");
        check(world.getServer().computeOnServer(server -> glance(server) == null), "the tour is over");
        check(world.getServer().computeOnServer(server -> ProgressionGates.isOpen(server, player(server).getUUID(),
                ColonyGates.FIRST_TOUR)), "and recorded");
        shot(context, "tour_over");
        await(context, world, id, "the guide back to its own day", 400,
                server -> ((ColonistEntity) level(server).getEntity(guide)).status() != NeranStatus.GUIDING);
        check(world.getServer().computeOnServer(server -> level(server).getEntitiesOfClass(TourMarkerEntity.class,
                new AABB(-200, -64, -200, 200, 320, 200)).isEmpty()), "no marker is left");

        // One trade, ended with the key.
        command(context, "nerocolonies tour trade nerocolonies:farmer");
        check(world.getServer().computeOnServer(server -> glance(server).total()) == 1, "one farm");
        context.getInput().holdShift();
        context.waitTicks(3);
        context.getInput().pressKey(ClientTour.keys().get(0));
        context.waitTicks(3);
        context.getInput().releaseShift();
        context.waitTicks(10);
        check(world.getServer().computeOnServer(server -> glance(server) == null), "sneak and the key end it");

        // One mod.
        command(context, "nerocolonies tour mod nerocolonies");
        check(world.getServer().computeOnServer(server -> glance(server).total()) == total - 1,
                "a tour of one mod shows its buildings");
        world.getServer().runOnServer(server -> level(server).getEntity(glance(server).guide()).discard());
        context.waitTicks(20);
        check(world.getServer().computeOnServer(server -> glance(server) != null && glance(server).guide() == null),
                "the tour goes on when the guide is gone");

        // Nobody free: the marker and the words alone.
        world.getServer().runOnServer(server -> nerans(server, id).forEach(n -> n.setNoAi(true)));
        command(context, "nerocolonies tour");
        check(world.getServer().computeOnServer(server -> glance(server).guide() == null), "a tour without a guide");
        context.getInput().pressKey(ClientTour.keys().get(0));
        context.waitTicks(10);
        BlockPos stand = world.getServer().computeOnServer(server -> glance(server).stand());
        look(context, world, Vec3.atBottomCenterOf(stand).add(5, 3, 15), Vec3.atCenterOf(stand).add(0, 3, 0));
        shot(context, "tour_alone");

        // The alarm ends it, and none starts while it rings.
        world.getServer().runOnServer(server -> nerans(server, id).forEach(n -> n.setNoAi(false)));
        BlockPos bell = new BlockPos(4, this.y, 4);
        world.getServer().runOnServer(server -> place(level(server), player(server), bell,
                NeroColoniesBlocks.ALARM_BELL.get().defaultBlockState()));
        world.getServer().runCommand("gamemode creative @a");
        look(context, world, Vec3.atBottomCenterOf(bell).add(0, 0, 2.5D), Vec3.atCenterOf(bell));
        context.waitTicks(20);
        command(context, "nerocolonies bell ring");
        await(context, world, id, "the alarm ending the tour", 200, server -> glance(server) == null);
        shot(context, "tour_alarm");
        command(context, "nerocolonies tour");
        check(world.getServer().computeOnServer(server -> glance(server) == null), "no tour while it rings");

        gallery(context, world);
        System.out.println(LOG + "all checks passed");
    }

    /** The same tour round the gallery, which runs no colony cycle. */
    private void gallery(ClientGameTestContext context, TestSingleplayerContext world) {
        world.getServer().runCommand("forceload add 840 824 999 1159");
        world.getServer().runCommand("forceload add 1000 824 1175 999");
        world.getServer().runCommand("forceload add 1000 1000 1175 1159");
        look(context, world, new Vec3(1000.5D, this.y, 1000.5D), new Vec3(1000.5D, this.y + 1, 1010.5D));
        for (int i = 0; i < 20 && !sandbox(world); i++) {
            context.waitTicks(40);
            command(context, "nerocolonies gallery");
        }
        check(sandbox(world), "the gallery stands");
        BlockPos beacon = world.getServer().computeOnServer(server -> ColonyGallery.find(server).beaconPos());
        look(context, world, Vec3.atBottomCenterOf(beacon).add(0, 0, 4), Vec3.atCenterOf(beacon));
        context.waitTicks(40);
        command(context, "nerocolonies tour");
        check(world.getServer().computeOnServer(server -> glance(server) != null), "the gallery gives a tour too");
        System.out.println(LOG + "gallery: " + world.getServer().computeOnServer(TourClientGameTest::glance));
        context.getInput().pressKey(ClientTour.keys().get(0));
        context.waitTicks(5);
        BlockPos stand = world.getServer().computeOnServer(server -> glance(server).stand());
        look(context, world, Vec3.atBottomCenterOf(stand).add(2, 1, 2), Vec3.atCenterOf(stand));
        context.waitTicks(60);
        check(world.getServer().computeOnServer(server -> glance(server) != null && glance(server).here()),
                "and shows a place of it");
        world.getServer().runCommand("gamerule send_command_feedback false");
        world.getServer().runCommand("gamemode spectator @a");
        look(context, world, Vec3.atBottomCenterOf(stand).add(9, 9, 15), Vec3.atCenterOf(stand).add(0, 2, 0));
        context.waitTicks(40);
        shot(context, "tour_gallery");
        command(context, "nerocolonies tour stop");
        check(world.getServer().computeOnServer(server -> glance(server) == null), "stopped by command");
    }

    private static boolean sandbox(TestSingleplayerContext world) {
        return world.getServer().computeOnServer(server -> ColonyGallery.find(server) != null);
    }

    private record ColonistAt(Vec3 pos) {
    }

    private static ColonistAt at(MinecraftServer server, UUID neran) {
        return new ColonistAt(level(server).getEntity(neran).position());
    }

    private static Tours.Glance glance(MinecraftServer server) {
        return Tours.glance(player(server).getUUID());
    }

    /** Walks behind the guide, no faster than a player walks, until both are at the stop. Returns the ticks. */
    private static int follow(ClientGameTestContext context, TestSingleplayerContext world, UUID id, int stop) {
        for (int ticks = 0; ticks < 3000; ticks += 4) {
            boolean there = world.getServer().computeOnServer(server -> {
                Tours.Glance now = glance(server);
                check(now != null && now.index() == stop, null);
                ServerPlayer player = player(server);
                Entity guide = now.guide() == null ? null : level(server).getEntity(now.guide());
                Vec3 to = guide == null ? Vec3.atBottomCenterOf(now.stand()) : guide.position();
                Vec3 way = to.subtract(player.position());
                double far = way.length();
                if (far > 3.0D) {
                    Vec3 at = player.position().add(way.scale(Math.min(0.85D, far - 3.0D) / far));
                    player.connection.teleport(at.x, at.y, at.z,
                            (float) Math.toDegrees(Math.atan2(-way.x, way.z)), 8.0F);
                }
                return now.here() && (guide == null || guide.distanceToSqr(Vec3.atBottomCenterOf(now.stand())) < 9.0D);
            });
            if (there) {
                return ticks;
            }
            context.waitTicks(4);
        }
        throw new AssertionError(LOG + "never came to stop " + (stop + 1) + ": "
                + world.getServer().computeOnServer(server -> told(server, id)));
    }

    /** A picture of the stop: the guide in front, the building behind it. */
    private void view(ClientGameTestContext context, TestSingleplayerContext world, String name) {
        Vec3[] places = world.getServer().computeOnServer(server -> {
            Tours.Glance now = glance(server);
            Entity guide = now.guide() == null ? null : level(server).getEntity(now.guide());
            Vec3 stand = guide == null ? Vec3.atBottomCenterOf(now.stand()) : guide.position();
            return new Vec3[] {stand, Vec3.atCenterOf(now.look())};
        });
        Vec3 away = places[0].subtract(places[1]).multiply(1, 0, 1);
        away = away.lengthSqr() < 0.1D ? new Vec3(0, 0, 1) : away.normalize();
        Vec3 side = new Vec3(-away.z, 0, away.x);
        look(context, world, places[0].add(away.scale(8.0D)).add(side.scale(3.0D)).add(0, 1.2D, 0),
                places[0].add(0, 2.6D, 0).subtract(away.scale(2.0D)));
        context.waitTicks(20);
        shot(context, name);
    }

    private static Object get(Object of, String field) {
        try {
            for (Class<?> type = of.getClass(); type != null; type = type.getSuperclass()) {
                for (java.lang.reflect.Field one : type.getDeclaredFields()) {
                    if (one.getName().equals(field)) {
                        one.setAccessible(true);
                        return one.get(of);
                    }
                }
            }
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
        throw new AssertionError("no field " + field);
    }

    private static void set(Object of, String field, int value) {
        try {
            java.lang.reflect.Field one = of.getClass().getDeclaredField(field);
            one.setAccessible(true);
            one.setInt(of, value);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }

    /** A real click just inside the button whose corner these two fields of the open screen name. */
    private static void press(ClientGameTestContext context, String x, String y) {
        double[] at = context.computeOnClient(mc -> {
            Object screen = mc.gui.screen();
            double scale = mc.getWindow().getGuiScale();
            return new double[] {((int) get(screen, "leftPos") + (int) get(screen, x) + 20) * scale,
                    ((int) get(screen, "topPos") + (int) get(screen, y) + 5) * scale};
        });
        context.getInput().setCursorPos(at[0], at[1]);
        context.waitTicks(2);
        context.getInput().pressMouse(0);
        context.waitTicks(2);
        context.getInput().setCursorPos(2, 2); // no hover text in the picture
    }

    // ------------------------------------------------------------------------------------------------------------

    private UUID found(MinecraftServer server) {
        ServerLevel level = level(server);
        ServerPlayer player = player(server);
        BlockPos beacon = new BlockPos(0, this.y, 0);
        place(level, player, beacon, NeroColoniesBlocks.COLONY_BEACON.get().defaultBlockState());
        UUID id = ColonyApi.colonyAt(level, beacon).colonyId();
        for (int i = 0; i < 4; i++) {
            place(level, player, new BlockPos(-3 - i, this.y, 4),
                    NeroColoniesBlocks.STORAGE_CRATE.get().defaultBlockState());
        }
        for (int i = 0; i < 8; i++) {
            place(level, player, new BlockPos(-10 + i * 2, this.y, 9),
                    NeroColoniesBlocks.HABITAT_POD.get().defaultBlockState());
        }
        place(level, player, new BlockPos(7, this.y, 4), NeroColoniesBlocks.ORDER_BOARD.get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
        raise(level, id, "school_2", new BlockPos(7, this.y - 1, -18));
        raise(level, id, "toolsmiths_forge", new BlockPos(-8, this.y - 1, -16));
        raise(level, id, "farm_plot", new BlockPos(-24, this.y - 1, -14));
        raise(level, id, "mill", new BlockPos(-25, this.y - 1, 6));
        raise(level, id, "watchtower_2", new BlockPos(24, this.y - 1, -14));
        raise(level, id, "neran_cottage_2", new BlockPos(20, this.y - 1, 6));
        raise(level, id, "trade_dock", new BlockPos(-6, this.y - 1, 18));
        raise(level, id, "well_plaza", new BlockPos(9, this.y - 1, 17));
        ColonyBuildings.invalidate(id);
        give(server, id, Items.IRON_INGOT, 128);
        give(server, id, Items.OAK_PLANKS, 128);
        give(server, id, Items.BREAD, 512);
        for (int i = 0; i < 4; i++) {
            Population.spawnFounders(level, colony(server, id));
            Population.invalidate(id);
        }
        return id;
    }

    private static List<ColonistEntity> nerans(MinecraftServer server, UUID id) {
        return Population.colonistsOf(level(server), colony(server, id));
    }

    private static String told(MinecraftServer server, UUID id) {
        StringBuilder text = new StringBuilder(String.valueOf(glance(server)));
        for (ColonistEntity neran : nerans(server, id)) {
            text.append("; ").append(neran.professionId() == null ? "-" : neran.professionId().getPath()).append(' ')
                    .append(neran.status()).append(' ').append(neran.blockPosition().toShortString());
        }
        return text.toString();
    }

    private static void raise(ServerLevel level, UUID id, String path, BlockPos origin) {
        Blueprint blueprint = ColonyDefinitions.blueprintsForServer(level.getServer())
                .get(Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, path));
        for (BlockPos cell : blueprint.buildOrder()) {
            BlockState state = blueprint.stateAt(cell.getX(), cell.getY(), cell.getZ(), Rotation.NONE);
            if (state != null) {
                level.setBlock(origin.offset(cell), state, Block.UPDATE_ALL);
            }
        }
        ColonyConstruction.get(level.getServer()).plan(id).recordStructure(
                new ColonyConstruction.Structure(blueprint.id(), origin, Rotation.NONE, blueprint.level()));
    }

    private static void give(MinecraftServer server, UUID id, Item item, int count) {
        for (int left = count; left > 0;) {
            ItemStack stack = new ItemStack(item);
            stack.setCount(Math.min(left, stack.getMaxStackSize()));
            left -= stack.getCount();
            give(server, id, stack);
        }
    }

    private static void give(MinecraftServer server, UUID id, ItemStack stack) {
        ColonyStorage.insertAnywhere(server, id, stack);
    }

    private static void place(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
        level.setBlockAndUpdate(pos, state);
        state.getBlock().setPlacedBy(level, pos, state, player, new ItemStack(state.getBlock()));
    }

    private static ServerLevel level(MinecraftServer server) {
        return server.overworld();
    }

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().get(0);
    }

    private static Colony colony(MinecraftServer server, UUID id) {
        return ColonyState.get(server).colony(id);
    }

    private static void await(ClientGameTestContext context, TestSingleplayerContext world, UUID id, String what,
            int ticks, Predicate<MinecraftServer> until) {
        for (int i = 0; i < ticks; i += 10) {
            if (world.getServer().computeOnServer(until::test)) {
                System.out.println(LOG + what + " after " + i + " ticks");
                return;
            }
            if (i % 400 == 0) {
                System.out.println(LOG + i + ": " + world.getServer().computeOnServer(server -> told(server, id)));
            }
            context.waitTicks(10);
        }
        throw new AssertionError(LOG + "timed out: " + what + ": "
                + world.getServer().computeOnServer(server -> told(server, id)));
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(LOG + (what == null ? "the tour stopped too early" : what));
        }
        if (what != null) {
            System.out.println(LOG + "ok: " + what);
        }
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

    private static void open(ClientGameTestContext context, BlockPos pos) {
        context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.SOUTH, pos, false)));
    }

    private void shot(ClientGameTestContext context, String name) {
        context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix().withSize(1920, 1080)
                .withDestinationDir(this.out));
    }
}
