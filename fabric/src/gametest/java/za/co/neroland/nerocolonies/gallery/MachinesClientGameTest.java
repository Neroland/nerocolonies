package za.co.neroland.nerocolonies.gallery;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;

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
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FurnaceBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import za.co.neroland.nerocolonies.client.screen.MachineTagScreen;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyApi;
import za.co.neroland.nerocolonies.colony.ColonyConstruction;
import za.co.neroland.nerocolonies.colony.ColonyNeeds;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.colony.Population;
import za.co.neroland.nerocolonies.colony.machines.MachineTags;
import za.co.neroland.nerocolonies.content.Blueprint;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.MachineTagEntity;
import za.co.neroland.nerocolonies.registry.NeroColoniesBlocks;
import za.co.neroland.nerocolonies.registry.NeroColoniesItems;

/**
 * DEV ONLY: a player's own furnaces under the Machine Tag, from the first click to the tag coming off. Every ore is
 * counted at each step: items are never lost and never doubled. Run it with
 * {@code ./gradlew :fabric:26.4.1:checkMachines}; the pictures go to {@code build/machines-check}.
 */
@SuppressWarnings("UnstableApiUsage")
public final class MachinesClientGameTest implements FabricClientGameTest {

    private static final String LOG = "[machines-check] ";
    private static final int ORE = 20;
    private static final Identifier ENGINEER = Identifier.fromNamespaceAndPath("nerocolonies", "engineer");

    private Path out;
    private int y;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("neroland.machines.check")) {
            return; // another client game test run of this source set
        }
        this.out = Path.of(System.getProperty("neroland.machines.outDir"));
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
            play(context, world);
        }
    }

    private BlockPos furnace() {
        return new BlockPos(6, this.y, 7);
    }

    private BlockPos smoker() {
        return new BlockPos(8, this.y, 7);
    }

    private BlockPos stand() {
        return new BlockPos(10, this.y, 7);
    }

    private void play(ClientGameTestContext context, TestSingleplayerContext world) {
        world.getServer().runCommand("time set 3000"); // work hours; time stands still here
        world.getServer().runCommand("gamerule spawn_mobs false");
        world.getServer().runOnServer(server -> this.y = level(server).getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0));
        UUID id = world.getServer().computeOnServer(this::found);
        look(context, world, new Vec3(8.5D, this.y, 11.0D), new Vec3(8.5D, this.y + 0.6D, 7.5D));

        // One use tags the furnace and opens its settings, already filled in.
        use(context, furnace());
        context.waitForScreen(MachineTagScreen.class);
        context.waitTicks(25);
        shot(context, "settings_furnace");
        close(context);
        check(world.getServer().computeOnServer(server -> MachineTags.get(server).at(id, furnace()).lines().size()) == 2,
                "the furnace got its usual settings");
        use(context, smoker());
        context.waitForScreen(MachineTagScreen.class);
        context.waitTicks(25);
        shot(context, "settings_waiting");
        close(context);
        use(context, stand());
        context.waitForScreen(MachineTagScreen.class);
        context.waitTicks(25);
        shot(context, "settings_stand");
        close(context);
        use(context, new BlockPos(4, this.y, 4)); // a colony's own crate
        check(world.getServer().computeOnServer(server -> MachineTags.get(server).of(id).size()) == 3,
                "a Storage Crate is not a machine");

        // Nobody works as an Engineer yet: the colony does it by itself.
        await(context, world, "the colony brought ore by itself", 1200,
                server -> !furnace(server).getItem(0).isEmpty(), id);
        context.waitTicks(30);
        look(context, world, new Vec3(8.5D, this.y, 10.6D), new Vec3(8.5D, this.y + 1.0D, 7.5D));
        check(world.getServer().computeOnServer(server -> tags(server).size()) == 3, "a tag turns over each machine");
        shot(context, "tags");
        await(context, world, "iron came back to storage", 6000,
                server -> stored(server, id, Items.IRON_INGOT) > 0, id);
        check(world.getServer().computeOnServer(server -> ColonyNeeds.derive(level(server), colony(server, id)).stream()
                .anyMatch(need -> need.reason() == ColonyNeeds.Reason.MACHINES)), "the smoker's food is on the needs list");

        // A Planning Hall opens an Engineer's place.
        world.getServer().runOnServer(server -> {
            raise(server, id, "planning_hall", new BlockPos(-14, this.y - 1, 2));
            ColonistEntity neran = Population.colonistsOf(level(server), colony(server, id)).get(0);
            neran.setProfession(ENGINEER);
        });
        await(context, world, "an Engineer at work", 6000, server -> engineers(server, id).stream()
                .anyMatch(neran -> !neran.inventory().isEmpty() && neran.distanceToSqr(Vec3.atCenterOf(furnace())) < 30),
                id);
        Vec3 worker = world.getServer().computeOnServer(server -> engineers(server, id).get(0).position());
        look(context, world, new Vec3(9.5D, this.y + 0.6D, 12.5D), worker.add(0, 1.0D, 0));
        shot(context, "engineer");
        await(context, world, "all the ore is iron", 24000,
                server -> stored(server, id, Items.IRON_INGOT) == ORE, id);

        command(context, "nerocolonies machines list");
        command(context, String.format("nerocolonies machines keep %d %d %d 4 0 minecraft:nether_wart", 10, this.y, 7));
        check(world.getServer().computeOnServer(server -> MachineTags.get(server).at(id, stand()).lines().stream()
                .anyMatch(line -> !line.fuel() && line.keep() == 4)), "the command set a line of the stand");

        // Sneaking takes the tag off; what is in the machine stays there.
        int before = world.getServer().computeOnServer(server -> furnace(server).countItem(Items.COAL));
        world.getServer().runOnServer(server -> player(server).setShiftKeyDown(true));
        context.getInput().holdKey(options -> options.keyShift);
        context.waitTicks(5);
        use(context, furnace());
        context.getInput().releaseKey(options -> options.keyShift);
        check(world.getServer().computeOnServer(server -> MachineTags.get(server).at(id, furnace())) == null,
                "sneaking took the tag off");
        check(world.getServer().computeOnServer(server -> furnace(server).countItem(Items.COAL)) == before,
                "its coal stayed inside");
        check(world.getServer().computeOnServer(server -> tags(server).size()) == 2, "its picture went at once");

        // A machine that goes takes its tag with it.
        world.getServer().runOnServer(server -> level(server).removeBlock(smoker(), false));
        await(context, world, "the broken smoker lost its tag", 400,
                server -> MachineTags.get(server).at(id, smoker()) == null, id);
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
            place(level, player, new BlockPos(4 + i, this.y, 4),
                    NeroColoniesBlocks.STORAGE_CRATE.get().defaultBlockState());
        }
        for (Map.Entry<BlockPos, Block> machine : Map.of(furnace(), Blocks.FURNACE, smoker(), Blocks.SMOKER).entrySet()) {
            place(level, player, machine.getKey(),
                    machine.getValue().defaultBlockState().setValue(FurnaceBlock.FACING, Direction.SOUTH));
        }
        place(level, player, stand(), Blocks.BREWING_STAND.defaultBlockState());
        give(server, id, Items.RAW_IRON, ORE);
        give(server, id, Items.COAL, 64);
        give(server, id, Items.BREAD, 256);
        player.getInventory().setItem(player.getInventory().getSelectedSlot(),
                new ItemStack(NeroColoniesItems.MACHINE_TAG.get()));
        return id;
    }

    /** Puts a finished building up and files it, as the colony's own Builders would have. */
    private static void raise(MinecraftServer server, UUID id, String name, BlockPos origin) {
        Blueprint blueprint = ColonyDefinitions.blueprintsForServer(server)
                .get(Identifier.fromNamespaceAndPath("nerocolonies", name));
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

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().get(0);
    }

    private Container furnace(MinecraftServer server) {
        return (Container) level(server).getBlockEntity(furnace());
    }

    private static List<ColonistEntity> engineers(MinecraftServer server, UUID id) {
        return Population.colonistsOf(level(server), colony(server, id)).stream()
                .filter(neran -> ENGINEER.equals(neran.professionId())).toList();
    }

    private static List<MachineTagEntity> tags(MinecraftServer server) {
        return level(server).getEntitiesOfClass(MachineTagEntity.class, new AABB(-40, -64, -40, 40, 320, 40));
    }

    private static int stored(MinecraftServer server, UUID id, Item item) {
        return ColonyStorage.stacks(server, id).stream().filter(s -> s.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    /** The ore as ore or as iron: in storage, in the furnace and in hands. */
    private int iron(MinecraftServer server, UUID id) {
        int sum = 0;
        for (Item item : List.of(Items.RAW_IRON, Items.IRON_INGOT)) {
            sum += stored(server, id, item);
            if (level(server).getBlockEntity(furnace()) instanceof Container container) {
                sum += container.countItem(item);
            }
            for (ColonistEntity neran : Population.colonistsOf(level(server), colony(server, id))) {
                sum += neran.inventory().countItem(item);
            }
        }
        return sum;
    }

    private interface Until {
        boolean test(MinecraftServer server);
    }

    private void await(ClientGameTestContext context, TestSingleplayerContext world, String what, int ticks,
            Until until, UUID id) {
        for (int i = 0; i < ticks; i += 5) {
            int now = world.getServer().computeOnServer(server -> iron(server, id));
            if (now != ORE) {
                throw new AssertionError(LOG + "the iron went from " + ORE + " to " + now);
            }
            if (world.getServer().computeOnServer(until::test)) {
                System.out.println(LOG + what + " after " + i + " ticks");
                return;
            }
            context.waitTicks(5);
        }
        shot(context, "timed_out");
        world.getServer().runOnServer(server -> {
            for (ColonistEntity neran : Population.colonistsOf(level(server), colony(server, id))) {
                System.out.println(LOG + neran.professionId() + " " + neran.status() + " " + neran.blockPosition() + " "
                        + za.co.neroland.nerocolonies.entity.ai.WorkGoal.whyNot(neran, true));
            }
        });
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

    private static void use(ClientGameTestContext context, BlockPos pos) {
        context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.SOUTH, pos, false)));
        context.waitTicks(5);
    }

    private static void close(ClientGameTestContext context) {
        context.runOnClient(mc -> mc.player.closeContainer());
        context.waitTicks(5);
    }

    private void shot(ClientGameTestContext context, String name) {
        context.getInput().setCursorPos(2, 2); // no hover text in the picture
        context.waitTicks(2);
        context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix().withSize(1920, 1080)
                .withDestinationDir(this.out));
    }
}
