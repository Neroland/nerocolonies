package za.co.neroland.nerocolonies.gallery;

import java.nio.file.Path;
import java.util.List;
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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.phys.Vec3;

import za.co.neroland.nerocolonies.block.TradeDockBlock;
import za.co.neroland.nerocolonies.client.screen.TradeDockScreen;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyApi;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.colony.Population;
import za.co.neroland.nerocolonies.colony.trade.ColonyTrade;
import za.co.neroland.nerocolonies.colony.trade.Expeditions;
import za.co.neroland.nerocolonies.entity.TradeCartEntity;
import za.co.neroland.nerocolonies.registry.NeroColoniesBlocks;

/**
 * DEV ONLY: trade between two real colonies, from the first link to an expedition that comes home. Every item is
 * counted at each step: goods are never lost and never doubled. Run it with
 * {@code ./gradlew :fabric:26.4.1:checkTrade}; the pictures go to {@code build/trade-check}.
 */
@SuppressWarnings("UnstableApiUsage")
public final class TradeClientGameTest implements FabricClientGameTest {

    private static final String LOG = "[trade-check] ";
    private static final int APART = 200;
    private static final int GOODS = 640;

    private Path out;
    private int y;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("neroland.trade.check")) {
            return; // another client game test run of this source set
        }
        this.out = Path.of(System.getProperty("neroland.trade.outDir"));
        try (TestSingleplayerContext world = context.worldBuilder().adjustSettings(settings -> {
            settings.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
            settings.setAllowCommands(true);
        }).create()) {
            world.getConnection().waitForChunksRender();
            context.getInput().resizeWindow(1920, 1080);
            context.runOnClient(mc -> {
                mc.options.renderDistance().set(12);
                mc.options.broadcastOptions();
                if (!mc.gui.hud.isHidden()) {
                    mc.gui.hud.toggle();
                }
            });
            trade(context, world);
        }
    }

    private void trade(ClientGameTestContext context, TestSingleplayerContext world) {
        world.getServer().runCommand("time set noon");
        world.getServer().runCommand("gamerule spawn_mobs false");
        world.getServer().runOnServer(server -> this.y = level(server).getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0));
        look(context, world, new Vec3(APART / 2.0D, this.y + 6, 20), new Vec3(APART / 2.0D, this.y, 0));
        context.waitTicks(100);
        UUID[] ids = world.getServer().computeOnServer(server -> new UUID[] {found(server, 0), found(server, APART)});
        String far = world.getServer().computeOnServer(server -> colony(server, ids[1]).name());

        look(context, world, new Vec3(8.5D, this.y + 1, 11.5D), new Vec3(8.5D, this.y + 0.5D, 8.5D));
        command(context, "nerocolonies trade link " + far);
        command(context, "nerocolonies trade lane open " + far);
        command(context, "nerocolonies trade order \"" + far + "\" minecraft:lapis_lazuli 200");
        command(context, "nerocolonies trade reserve \"" + far + "\" 100");

        await(context, world, "goods on the road", 3000, server -> under(server) > 0, ids);
        open(context, world, 0, "lanes_screen");
        look(context, world, new Vec3(APART / 2.0D, this.y + 5, 14), new Vec3(APART / 2.0D, this.y, 6));
        await(context, world, "the caravan in sight", 3000, server -> !level(server).getEntitiesOfClass(
                TradeCartEntity.class,
                new AABB(APART / 2.0D - 9, this.y - 4, -30, APART / 2.0D, this.y + 8, 40))
                .isEmpty(), ids);
        Vec3 cart = world.getServer().computeOnServer(server -> level(server).getEntitiesOfClass(
                TradeCartEntity.class,
                new AABB(0, this.y - 4, -60, APART, this.y + 8, 60)).get(0).position());
        look(context, world, cart.add(3.4D, 0.4D, 3.6D), cart.add(0.8D, 0.7D, 0));
        shot(context, "caravan");
        await(context, world, "200 lapis at the far colony", 6000,
                server -> goods(server, ids[1]) >= 200, ids);
        int there = world.getServer().computeOnServer(server -> goods(server, ids[1]));
        check(there == 200, "the far colony keeps 200 lapis and got " + there);

        look(context, world, new Vec3(8.5D, this.y + 1, 11.5D), new Vec3(8.5D, this.y + 0.5D, 8.5D));
        open(context, world, 1, "colonies_screen");
        await(context, world, "homes for more Nerans", 1200,
                server -> colony(server, ids[0]).housingCapacity() >= 6, null);
        if (nerans(world, ids[0]) < 4) {
            world.getServer().runOnServer(server -> Population.spawnFounders(level(server), colony(server, ids[0])));
        }
        context.waitTicks(10);
        open(context, world, 2, "expeditions_screen");
        int before = nerans(world, ids[0]);
        command(context, "nerocolonies trade expedition forage 2");
        context.waitTicks(20);
        check(world.getServer().computeOnServer(server -> Expeditions.away(server, ids[0])) == 2, "two Nerans left");
        check(nerans(world, ids[0]) <= before - 1, "the two are gone from the colony");
        Until party = server -> !parties(level(server)).isEmpty();
        await(context, world, "the party in sight", 200, party, null);
        context.waitTicks(20);
        Vec3 walkers = world.getServer().computeOnServer(server -> parties(level(server)).get(0).position());
        look(context, world, walkers.add(3.4D, 0.6D, 4.2D), walkers.add(0, 0.9D, 0));
        shot(context, "expedition_leaves");
        look(context, world, new Vec3(8.5D, this.y + 1, 11.5D), new Vec3(8.5D, this.y + 0.5D, 8.5D));
        open(context, world, 2, "expedition_away_screen");
        // Ten minutes pass at once; the last half minute is played.
        world.getServer().runOnServer(server -> ((ServerLevelData) server.overworld().getLevelData())
                .setGameTime(server.overworld().getGameTime() + 11_000L));
        await(context, world, "the expedition is home", 2000, server -> Expeditions.away(server, ids[0]) == 0, null);
        int home = nerans(world, ids[0]);
        check(home >= before, "everybody came home: " + before + " before, " + home + " now");
        String finds = world.getServer().computeOnServer(server -> String.join(", ", ColonyStorage.stacks(server,
                ids[0]).stream().map(ItemStack::toString).toList()));
        System.out.println(LOG + "home storage: " + finds);

        // Giving the colony up brings the goods home first and drops them where the beacon stood.
        System.out.println(LOG + "all checks passed");
    }

    // ------------------------------------------------------------------------------------------------------------

    private UUID found(MinecraftServer server, int x) {
        ServerLevel level = level(server);
        ServerPlayer player = server.getPlayerList().getPlayers().get(0);
        BlockPos beacon = new BlockPos(x, this.y, 0);
        place(level, player, beacon, NeroColoniesBlocks.COLONY_BEACON.get().defaultBlockState());
        UUID id = ColonyApi.colonyAt(level, beacon).colonyId();
        for (int i = 0; i < 3; i++) {
            place(level, player, new BlockPos(x + 4 + i, this.y, 4),
                    NeroColoniesBlocks.STORAGE_CRATE.get().defaultBlockState());
        }
        BlockPos dock = new BlockPos(x + 8, this.y, 8);
        place(level, player, dock, NeroColoniesBlocks.TRADE_DOCK.get().defaultBlockState()
                .setValue(TradeDockBlock.FACING, Direction.SOUTH));
        za.co.neroland.nerocolonies.menu.TradeDockMenu.open(player, dock); // the first look makes it the colony's dock
        player.closeContainer();
        if (x == 0) {
            give(server, id, Items.LAPIS_LAZULI, GOODS); // nothing in a colony uses it, so the count must hold
            give(server, id, Items.BREAD, 512);
            give(server, id, Items.IRON_AXE, 1);
            for (int i = 0; i < 4; i++) {
                place(level, player, new BlockPos(x - 8 + i * 2, this.y, -8),
                        NeroColoniesBlocks.HABITAT_POD.get().defaultBlockState());
            }
        }
        return id;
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

    private static List<TradeCartEntity> parties(ServerLevel level) {
        return level.getEntitiesOfClass(TradeCartEntity.class, new AABB(-80, -64, -80, 80, 320, 80),
                TradeCartEntity::isParty);
    }

    private static int nerans(TestSingleplayerContext world, UUID id) {
        return world.getServer().computeOnServer(server -> {
            Population.invalidate(id);
            return Population.colonistsOf(level(server), colony(server, id)).size();
        });
    }

    private static int goods(MinecraftServer server, UUID id) {
        return ColonyStorage.stacks(server, id).stream().filter(s -> s.is(Items.LAPIS_LAZULI)).mapToInt(ItemStack::getCount)
                .sum();
    }

    private static int under(MinecraftServer server) {
        return ColonyTrade.get(server).loads().stream().mapToInt(load -> load.items()).sum();
    }

    /** The traded goods in both storages, in hands, on docks and on the road. */
    private static int all(MinecraftServer server, UUID[] ids) {
        int sum = under(server);
        for (UUID id : ids) {
            sum += goods(server, id);
            ColonyTrade.Account account = ColonyTrade.get(server).peek(id);
            if (account != null) {
                sum += account.waiting() + account.lanes().stream().mapToInt(lane -> lane.cargoItems()).sum();
            }
            sum += Population.colonistsOf(level(server), colony(server, id)).stream()
                    .flatMap(neran -> java.util.stream.IntStream.range(0, neran.inventory().getContainerSize())
                            .mapToObj(neran.inventory()::getItem))
                    .filter(s -> s.is(Items.LAPIS_LAZULI)).mapToInt(ItemStack::getCount).sum();
        }
        return sum;
    }

    private interface Until {
        boolean test(MinecraftServer server);
    }

    private static void await(ClientGameTestContext context, TestSingleplayerContext world, String what, int ticks,
            Until until, UUID[] ids) {
        for (int i = 0; i < ticks; i += 5) {
            if (ids != null) {
                int now = world.getServer().computeOnServer(server -> all(server, ids));
                if (now != GOODS) {
                    throw new AssertionError(LOG + "goods went from " + GOODS + " to " + now);
                }
            }
            if (world.getServer().computeOnServer(until::test)) {
                System.out.println(LOG + what + " after " + i + " ticks");
                return;
            }
            context.waitTicks(5);
        }
        throw new AssertionError(LOG + "timed out: " + what);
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

    private void open(ClientGameTestContext context, TestSingleplayerContext world, int tab, String name) {
        BlockPos pos = new BlockPos(8, this.y, 8);
        context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.SOUTH, pos, false)));
        context.waitForScreen(TradeDockScreen.class);
        context.runOnClient(mc -> ((TradeDockScreen) mc.gui.screen()).showTab(tab));
        context.waitTicks(25);
        shot(context, name);
        context.runOnClient(mc -> mc.player.closeContainer());
        context.waitTicks(5);
    }

    private void shot(ClientGameTestContext context, String name) {
        context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix().withSize(1920, 1080)
                .withDestinationDir(this.out));
    }
}
