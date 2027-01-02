package za.co.neroland.nerocolonies.gallery;

import java.nio.file.Path;
import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;

import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import za.co.neroland.nerocolonies.block.BeaconLight;
import za.co.neroland.nerocolonies.block.ColonyBeaconBlock;
import za.co.neroland.nerocolonies.client.screen.ColonyBeaconScreen;
import za.co.neroland.nerocolonies.colony.ClaimBorder;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyApi;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyStage;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.registry.NeroColoniesBlocks;

/**
 * DEV ONLY: the Colony Beacon grows with its colony, its light follows how the colony is doing, and it shows the
 * claim's border (since 2.0.0). Run it with {@code ./gradlew :fabric:26.4.1:checkBeacon}; the pictures go to
 * {@code build/beacon-check}.
 */
@SuppressWarnings("UnstableApiUsage")
public final class BeaconClientGameTest implements FabricClientGameTest {

    private static final String LOG = "[beacon-check] ";

    private Path out;
    private int y;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("neroland.beacon.check")) {
            return; // another client game test run of this source set
        }
        this.out = Path.of(System.getProperty("neroland.beacon.outDir"));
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
        world.getServer().runCommand("time set 5000");
        world.getServer().runCommand("gamerule spawn_mobs false");
        world.getServer().runCommand("gamerule advance_time false");
        world.getServer().runOnServer(server -> this.y = level(server).getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0));
        BlockState plain = NeroColoniesBlocks.COLONY_BEACON.get().defaultBlockState();
        world.getServer().runOnServer(server -> {
            for (int stage = 0; stage < 5; stage++) {
                level(server).setBlock(new BlockPos(300 + 2 * stage, this.y, 0),
                        plain.setValue(ColonyBeaconBlock.STAGE, stage), 3);
            }
            for (BeaconLight light : BeaconLight.values()) {
                level(server).setBlock(new BlockPos(320 + 2 * light.ordinal(), this.y, 0), plain
                        .setValue(ColonyBeaconBlock.STAGE, 4).setValue(ColonyBeaconBlock.LIGHT, light), 3);
            }
        });
        look(context, world, new Vec3(304.5, this.y + 0.5, 5.5), new Vec3(304.5, this.y + 0.7, 0));
        context.waitTicks(100);
        shot(context, "stages");
        look(context, world, new Vec3(322.5, this.y + 0.5, 4), new Vec3(322.5, this.y + 0.8, 0));
        context.waitTicks(40);
        shot(context, "lights");

        look(context, world, new Vec3(0.5, this.y, 4.5), new Vec3(0.5, this.y + 1, 0.5));
        context.waitTicks(60);
        BlockPos beacon = new BlockPos(0, this.y, 0);
        UUID id = world.getServer().computeOnServer(server -> {
            place(level(server), player(server), beacon, plain);
            return ColonyApi.colonyAt(level(server), beacon).colonyId();
        });
        await(context, world, "a colony without food asks for help", beacon, 0, BeaconLight.HELP);
        world.getServer().runOnServer(server -> {
            place(level(server), player(server), beacon.offset(3, 0, 0),
                    NeroColoniesBlocks.STORAGE_CRATE.get().defaultBlockState());
            ColonyStorage.insertAnywhere(server, id, new ItemStack(Items.BREAD, 64));
        });
        await(context, world, "with food the light is calm", beacon, 0, BeaconLight.CALM);
        for (ColonyStage stage : ColonyStage.values()) {
            world.getServer().runOnServer(server -> {
                ColonyLife.get(server).life(id).setStage(stage);
                ColonyLife.get(server).touch();
            });
            await(context, world, "the beacon grows at " + stage, beacon, stage.ordinal(), BeaconLight.CALM);
        }
        world.getServer().runOnServer(server -> place(level(server), player(server), beacon.offset(-3, 0, 0),
                NeroColoniesBlocks.ALARM_BELL.get().defaultBlockState()));
        context.runOnClient(mc -> mc.player.connection.sendCommand("nerocolonies bell ring"));
        await(context, world, "the alarm turns it red", beacon, 4, BeaconLight.ALARM);
        context.runOnClient(mc -> mc.player.connection.sendCommand("nerocolonies bell clear"));
        await(context, world, "the all clear turns it back", beacon, 4, BeaconLight.CALM);
        check(world.getServer().computeOnServer(server -> ColonyState.get(server).colony(id) != null),
                "the colony is still there after all its looks");

        context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(beacon), Direction.SOUTH, beacon, false)));
        context.waitForScreen(ColonyBeaconScreen.class);
        context.waitTicks(40);
        click(context, 540, 252); // the Colony tab
        context.waitTicks(10);
        shot(context, "screen");
        click(context, 1300, 344); // the border button
        context.waitTicks(10);
        check(world.getServer().computeOnServer(server -> ClaimBorder.showing(player(server).getUUID())), "the border shows");
        int radius = world.getServer().computeOnServer(server -> ColonyState.get(server).colony(id).claimRadius());
        look(context, world, new Vec3(radius + 7, this.y + 7, radius + 7), new Vec3(radius - 8, this.y - 4, radius - 8));
        context.waitTicks(60);
        shot(context, "border");
        context.waitTicks(ClaimBorder.SHOWN_TICKS);
        check(!world.getServer().computeOnServer(server -> ClaimBorder.showing(player(server).getUUID())),
                "the border goes by itself");
        System.out.println(LOG + "all checks passed");
    }

    private void await(ClientGameTestContext context, TestSingleplayerContext world, String what, BlockPos beacon, int stage,
            BeaconLight light) {
        for (int i = 0; i < 1200; i += 5) {
            BlockState now = world.getServer().computeOnServer(server -> level(server).getBlockState(beacon));
            if (now.getValue(ColonyBeaconBlock.STAGE) == stage && now.getValue(ColonyBeaconBlock.LIGHT) == light) {
                System.out.println(LOG + what + " after " + i + " ticks");
                return;
            }
            context.waitTicks(5);
        }
        throw new AssertionError(LOG + "timed out: " + what + ", it is " + world.getServer().computeOnServer(server ->
                level(server).getBlockState(beacon) + " " + colony(server, beacon)));
    }

    private static void click(ClientGameTestContext context, int x, int y) {
        context.getInput().setCursorPos(x, y);
        context.waitTick();
        context.getInput().pressMouse(0);
    }

    private static Colony colony(MinecraftServer server, BlockPos pos) {
        return ColonyState.get(server).colony(ColonyApi.colonyAt(level(server), pos).colonyId());
    }

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().get(0);
    }

    private static void place(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
        Block block = state.getBlock();
        level.setBlockAndUpdate(pos, state);
        block.setPlacedBy(level, pos, state, player, new ItemStack(block));
    }

    private static ServerLevel level(MinecraftServer server) {
        return server.overworld();
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(LOG + what);
        }
        System.out.println(LOG + "ok: " + what);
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
