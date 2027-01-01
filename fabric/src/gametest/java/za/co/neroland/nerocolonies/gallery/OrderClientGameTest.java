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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.client.screen.OrderBoardScreen;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyApi;
import za.co.neroland.nerocolonies.colony.ColonyBuildings;
import za.co.neroland.nerocolonies.colony.ColonyConstruction;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.colony.Population;
import za.co.neroland.nerocolonies.colony.orders.ColonyOrders;
import za.co.neroland.nerocolonies.colony.orders.Order;
import za.co.neroland.nerocolonies.colony.orders.OrderCycle;
import za.co.neroland.nerocolonies.content.Blueprint;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.registry.NeroColoniesBlocks;

/**
 * DEV ONLY: a real colony works through orders, from the board to the counter. The iron is counted at every step,
 * as ore, as ingots and in the finished pickaxes: nothing is lost and nothing is doubled. Run it with
 * {@code ./gradlew :fabric:26.4.1:checkOrders}; the pictures go to {@code build/order-check}.
 */
@SuppressWarnings("UnstableApiUsage")
public final class OrderClientGameTest implements FabricClientGameTest {

    private static final String LOG = "[order-check] ";
    private static final int IRON = 40;

    private Path out;
    private int y;
    private BlockPos board;
    private BlockPos counter;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("neroland.order.check")) {
            return; // another client game test run of this source set
        }
        this.out = Path.of(System.getProperty("neroland.order.outDir"));
        try (TestSingleplayerContext world = context.worldBuilder().adjustSettings(settings -> {
            settings.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
            settings.setAllowCommands(true);
        }).create()) {
            world.getConnection().waitForChunksRender();
            context.getInput().resizeWindow(1920, 1080);
            context.runOnClient(mc -> {
                mc.options.renderDistance().set(8);
                mc.options.broadcastOptions();
                if (!mc.gui.hud.isHidden()) {
                    mc.gui.hud.toggle();
                }
            });
            orders(context, world);
        }
    }

    private void orders(ClientGameTestContext context, TestSingleplayerContext world) {
        world.getServer().runCommand("time set 1000");
        world.getServer().runCommand("gamerule spawn_mobs false");
        world.getServer().runCommand("gamerule advance_time false");
        world.getServer().runOnServer(server -> this.y = level(server).getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0));
        this.board = new BlockPos(6, this.y, 6);
        this.counter = new BlockPos(8, this.y, 6);
        UUID id = world.getServer().computeOnServer(this::found);
        Vec3 front = new Vec3(7.5D, this.y, 10.5D);
        Vec3 middle = new Vec3(7.5D, this.y + 0.8D, 6.5D);
        look(context, world, front, middle);
        context.waitTicks(60);

        // Everything there is, and something that lacks a part.
        command(context, "nerocolonies orders make minecraft:iron_pickaxe 3");
        command(context, "nerocolonies orders keep minecraft:oak_planks 64");
        command(context, "nerocolonies orders make minecraft:golden_pickaxe 2");
        check(world.getServer().computeOnServer(server -> account(server, id).orders().size()) == 3, "three orders");

        look(context, world, new Vec3(6.5D, this.y, 9.5D), Vec3.atCenterOf(this.board));
        open(context, this.board);
        context.waitForScreen(OrderBoardScreen.class);
        context.waitTicks(25);
        shot(context, "order_board");
        context.runOnClient(mc -> ((OrderBoardScreen) mc.gui.screen()).showPicker("iron"));
        context.waitTicks(5);
        shot(context, "order_picker");
        context.runOnClient(mc -> ((OrderBoardScreen) mc.gui.screen())
                .showAmount(Identifier.withDefaultNamespace("iron_pickaxe"), 3));
        context.waitTicks(5);
        shot(context, "order_amount");
        context.runOnClient(mc -> mc.player.closeContainer());

        // A small window again: the game draws much faster, and every picture sets its own size.
        context.getInput().resizeWindow(854, 480);
        await(context, world, id, "a Toolsmith at work on an order", 8000, server -> worker(server, id) != null);
        Vec3[] at = world.getServer().computeOnServer(server -> {
            ColonistEntity neran = worker(server, id);
            return neran == null ? null : new Vec3[] {neran.position(), neran.getLookAngle()};
        });
        if (at != null) {
            Vec3 ahead = new Vec3(at[1].x, 0, at[1].z).normalize();
            Vec3 aside = new Vec3(-ahead.z, 0, ahead.x);
            look(context, world, at[0].add(aside.scale(2.6D)).add(ahead.scale(0.4D)).add(0, 0.1D, 0),
                    at[0].add(ahead.scale(0.4D)).add(0, 1.1D, 0));
            shot(context, "order_work");
        }
        await(context, world, id, "three pickaxes at the counter", 12_000,
                server -> account(server, id).waiting() >= 3);
        check(world.getServer().computeOnServer(server -> account(server, id).goods().stream()
                .allMatch(stack -> stack.is(Items.IRON_PICKAXE))), "only pickaxes wait at the counter");
        await(context, world, id, "64 planks kept", 6000, server -> stored(server, id, Items.OAK_PLANKS) >= 64);
        world.getServer().runOnServer(server -> Population.colonistsOf(level(server), colony(server, id)).stream()
                .filter(neran -> neran.professionId() == null).toList()
                .forEach(neran -> neran.remove(Entity.RemovalReason.DISCARDED))); // nobody idle in the picture
        look(context, world, front, middle);
        shot(context, "order_corner");
        look(context, world, new Vec3(8.9D, this.y, 8.3D), Vec3.atCenterOf(this.counter));
        shot(context, "pickup_counter");

        // By hand: the goods go to the player, once.
        world.getServer().runOnServer(server -> player(server).getInventory().clearContent());
        open(context, this.counter);
        context.waitTicks(10);
        check(world.getServer().computeOnServer(server -> held(server, Items.IRON_PICKAXE)) == 3, "three pickaxes in hand");
        check(world.getServer().computeOnServer(server -> account(server, id).waiting()) == 0, "the counter is empty");

        // With none of its Toolsmiths left the colony still works.
        world.getServer().runOnServer(server -> {
            Population.invalidate(id);
            Population.colonistsOf(level(server), colony(server, id)).forEach(neran -> {
                for (int i = 0; i < neran.inventory().getContainerSize(); i++) {
                    give(server, id, neran.inventory().getItem(i).copy());
                }
                neran.inventory().clearContent();
                neran.remove(Entity.RemovalReason.DISCARDED);
            });
            Population.invalidate(id);
        });
        int filled = world.getServer().computeOnServer(server -> account(server, id).filled());
        command(context, "nerocolonies orders make minecraft:iron_sword 1");
        await(context, world, id, "a sword without a Toolsmith", 12_000,
                server -> account(server, id).filled() > filled);

        // The last counter goes: what waited is in storage.
        world.getServer().runOnServer(server -> level(server).destroyBlock(this.counter, false));
        context.waitTicks(5);
        check(world.getServer().computeOnServer(server -> stored(server, id, Items.IRON_SWORD)) == 1,
                "the sword went to storage with the counter");
        System.out.println(LOG + "all checks passed");
    }

    // ------------------------------------------------------------------------------------------------------------

    private UUID found(MinecraftServer server) {
        ServerLevel level = level(server);
        ServerPlayer player = player(server);
        BlockPos beacon = new BlockPos(0, this.y, 0);
        place(level, player, beacon, NeroColoniesBlocks.COLONY_BEACON.get().defaultBlockState());
        UUID id = ColonyApi.colonyAt(level, beacon).colonyId();
        for (int i = 0; i < 3; i++) {
            place(level, player, new BlockPos(-3 - i, this.y, 4),
                    NeroColoniesBlocks.STORAGE_CRATE.get().defaultBlockState());
        }
        for (int i = 0; i < 4; i++) {
            place(level, player, new BlockPos(-6 + i * 2, this.y, 12),
                    NeroColoniesBlocks.HABITAT_POD.get().defaultBlockState());
        }
        place(level, player, this.board, NeroColoniesBlocks.ORDER_BOARD.get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
        place(level, player, this.counter, NeroColoniesBlocks.PICKUP_COUNTER.get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
        raise(level, id, "toolsmiths_forge", new BlockPos(4, this.y - 1, -12));
        raise(level, id, "lumber_yard", new BlockPos(-14, this.y - 1, -12));
        ColonyBuildings.invalidate(id);
        give(server, id, Items.RAW_IRON, IRON);
        give(server, id, Items.OAK_LOG, 64);
        give(server, id, Items.COAL, 32);
        give(server, id, Items.BREAD, 256);
        Population.spawnFounders(level, colony(server, id));
        Population.invalidate(id);
        Population.spawnFounders(level, colony(server, id));
        Population.invalidate(id);
        return id;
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

    private static ColonyOrders.Account account(MinecraftServer server, UUID id) {
        return ColonyOrders.get(server).peek(id);
    }

    /** A Neran that stands at its work with an order in hand. */
    private static ColonistEntity worker(MinecraftServer server, UUID id) {
        return Population.colonistsOf(level(server), colony(server, id)).stream()
                .filter(neran -> neran.workMemory().makingOrder()
                        && neran.professionId() != null && neran.professionId().getPath().equals("toolsmith"))
                .findFirst().orElse(null);
    }

    private static int stored(MinecraftServer server, UUID id, Item item) {
        return count(ColonyStorage.stacks(server, id), item);
    }

    private static int held(MinecraftServer server, Item item) {
        int sum = 0;
        for (int i = 0; i < player(server).getInventory().getContainerSize(); i++) {
            ItemStack stack = player(server).getInventory().getItem(i);
            sum += stack.is(item) ? stack.getCount() : 0;
        }
        return sum;
    }

    private static int count(List<ItemStack> stacks, Item item) {
        return stacks.stream().filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    /** The iron everywhere: in storage, in hands, at the counter and with the player. */
    private static int iron(MinecraftServer server, UUID id) {
        int sum = iron(ColonyStorage.stacks(server, id)) + iron(account(server, id).goods());
        for (ColonistEntity neran : Population.colonistsOf(level(server), colony(server, id))) {
            for (int i = 0; i < neran.inventory().getContainerSize(); i++) {
                sum += iron(List.of(neran.inventory().getItem(i)));
            }
        }
        return sum + 3 * held(server, Items.IRON_PICKAXE);
    }

    /** Toolsmiths make tools for the colony besides, so those count as well. */
    private static int iron(List<ItemStack> stacks) {
        return count(stacks, Items.RAW_IRON) + count(stacks, Items.IRON_INGOT)
                + 3 * (count(stacks, Items.IRON_PICKAXE) + count(stacks, Items.IRON_AXE))
                + 2 * (count(stacks, Items.IRON_SWORD) + count(stacks, Items.IRON_HOE) + count(stacks, Items.SHEARS))
                + count(stacks, Items.IRON_SHOVEL);
    }

    private static String told(MinecraftServer server, UUID id) {
        StringBuilder text = new StringBuilder();
        for (ColonistEntity neran : Population.colonistsOf(level(server), colony(server, id))) {
            text.append(neran.professionId()).append(' ').append(neran.workMemory().makingOrder() ? "at work" : "")
                    .append(neran.status()).append(neran.inventory().getItems().stream()
                            .filter(stack -> !stack.isEmpty()).toList()).append(' ')
                    .append(neran.blockPosition().toShortString()).append("; ");
        }
        ColonyStorage.stacks(server, id).forEach(stack -> text.append(stack).append(' '));
        ColonyOrders.Account account = account(server, id);
        for (Order order : account.orders()) {
            text.append("| ").append(order).append(' ')
                    .append(OrderCycle.state(level(server), colony(server, id), account, order)).append(' ')
                    .append(OrderCycle.missing(level(server), colony(server, id), account, order));
        }
        return text.toString();
    }

    private static void await(ClientGameTestContext context, TestSingleplayerContext world, UUID id, String what,
            int ticks, Predicate<MinecraftServer> until) {
        for (int i = 0; i < ticks; i += 5) {
            int now = world.getServer().computeOnServer(server -> iron(server, id));
            if (now != IRON) {
                throw new AssertionError(LOG + "the iron went from " + IRON + " to " + now + ": "
                        + world.getServer().computeOnServer(server -> told(server, id)));
            }
            if (world.getServer().computeOnServer(until::test)) {
                System.out.println(LOG + what + " after " + i + " ticks");
                return;
            }
            if (i % 200 == 0) {
                System.out.println(LOG + i + ": " + world.getServer().computeOnServer(server -> told(server, id)));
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

    private static void open(ClientGameTestContext context, BlockPos pos) {
        context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.SOUTH, pos, false)));
    }

    private void shot(ClientGameTestContext context, String name) {
        context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix().withSize(1920, 1080)
                .withDestinationDir(this.out));
    }
}
