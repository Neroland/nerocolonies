package za.co.neroland.nerocolonies.gallery;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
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
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.client.screen.MineDeskScreen;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyApi;
import za.co.neroland.nerocolonies.colony.ColonyBuildings;
import za.co.neroland.nerocolonies.colony.ColonyConstruction;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.colony.ColonyWorkSites;
import za.co.neroland.nerocolonies.colony.Population;
import za.co.neroland.nerocolonies.colony.mine.ColonyMines;
import za.co.neroland.nerocolonies.colony.mine.Mine;
import za.co.neroland.nerocolonies.colony.mine.MineCycle;
import za.co.neroland.nerocolonies.content.Blueprint;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.MineLiftEntity;
import za.co.neroland.nerocolonies.entity.OreCartEntity;
import za.co.neroland.nerocolonies.registry.NeroColoniesBlocks;
import za.co.neroland.nerocolonies.registry.NeroColoniesItems;

/**
 * DEV ONLY: real Miners dig a Deep Mine: the shaft, a level, and past a cave, a crystal pocket, water and lava put
 * in their way. Stone, iron and timber are counted in the ground, in storage and in hands, so nothing is lost or
 * doubled. Run it with {@code ./gradlew :fabric:26.4.1:checkMine}; the pictures go to {@code build/mine-check}.
 */
@SuppressWarnings("UnstableApiUsage")
public final class MineClientGameTest implements FabricClientGameTest {

    private static final String LOG = "[mine-check] ";
    /** The ground is built for the test, because the test world is flat and four blocks deep. */
    private static final int Y = 0;
    private static final int BOTTOM = -58;
    private static final int HALF = 44;
    private static final int DEPTH = 24;
    private static final BlockPos DESK = new BlockPos(4, Y, 5);

    private Path out;
    private BlockPos shaft;
    private int carts;
    private Map<String, Integer> before;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("neroland.mine.check")) {
            return; // another client game test run of this source set
        }
        this.out = Path.of(System.getProperty("neroland.mine.outDir"));
        try (TestSingleplayerContext world = context.worldBuilder().adjustSettings(settings -> {
            settings.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
            settings.setAllowCommands(true);
        }).create()) {
            context.getInput().resizeWindow(1920, 1080);
            context.runOnClient(mc -> {
                mc.options.renderDistance().set(8);
                mc.options.broadcastOptions();
                if (!mc.gui.hud.isHidden()) {
                    mc.gui.hud.toggle();
                }
            });
            mine(context, world);
        }
    }

    private void mine(ClientGameTestContext context, TestSingleplayerContext world) {
        world.getServer().runCommand("time set 1000");
        world.getServer().runCommand("gamerule spawn_mobs false");
        world.getServer().runCommand("gamerule advance_time false");
        world.getServer().runOnServer(MineClientGameTest::ground);
        look(context, world, new Vec3(0.5D, Y, 6.5D), new Vec3(0.5D, Y + 1, 0.5D));
        UUID id = world.getServer().computeOnServer(this::found);
        context.waitTicks(60);

        // The desk, before and after the mine is opened.
        look(context, world, new Vec3(4.5D, Y, 8.5D), Vec3.atCenterOf(DESK));
        shot(context, "mine_desk_block");
        open(context, DESK);
        context.waitForScreen(MineDeskScreen.class);
        context.waitTicks(20);
        shot(context, "mine_desk_new");
        context.runOnClient(mc -> mc.player.closeContainer());
        command(context, "nerocolonies mine open");
        check(world.getServer().computeOnServer(server -> mined(server, id)) != null, "a mine is open");
        this.shaft = world.getServer().computeOnServer(server -> mined(server, id).shaft());
        command(context, "nerocolonies mine depth " + DEPTH);
        command(context, "nerocolonies mine ore nerocolonies:iron");
        world.getServer().runOnServer(this::obstacles);
        this.before = world.getServer().computeOnServer(server -> tally(server, id));
        System.out.println(LOG + "shaft at " + this.shaft.toShortString() + ", " + this.before);

        context.getInput().resizeWindow(854, 480);
        await(context, world, id, "the headframe and sixteen blocks of shaft", 24_000,
                server -> mined(server, id).shaftDepth() >= 16);
        Vec3 middle = Vec3.atCenterOf(this.shaft);
        look(context, world, middle.add(2.9D, 1.5D, 8.6D), middle.add(0, 2.9D, 0));
        shot(context, "mine_headframe");
        await(context, world, id, "the whole shaft", 24_000, server -> !mined(server, id).levels().isEmpty());
        conserved(world, id, "after the shaft");

        // Down in the lift.
        await(context, world, id, "a station below", 24_000, server -> mined(server, id).levels().get(0).reachable());
        // Somebody who stands at the shaft calls the cage.
        look(context, world, middle.add(1.6D, -0.5D, 3.6D), middle.add(0, 1.4D, 0));
        await(context, world, id, "the cage at the surface", 6000, server -> lift(server) != null
                && lift(server).standsAt(0));
        shot(context, "mine_cage");
        await(context, world, id, "the lift takes a player down", 6000, server -> lift(server).standsAt(0)
                && board(server));
        await(context, world, id, "the player below ground", 1200, server -> player(server).getVehicle() == null
                && player(server).getY() < this.shaft.getY() - DEPTH + 3);
        check(world.getServer().computeOnServer(server -> level(server).noCollision(player(server))),
                "the player stands free beside the lift");

        await(context, world, id, "a Miner at work in a tunnel", 24_000, server -> below(server, id) != null);
        await(context, world, id, "half the level", 48_000,
                server -> mined(server, id).levels().get(0).percent(4) >= 50);
        scene(context, world, id);
        cart(context, world, id);
        await(context, world, id, "the level finished", 72_000, server -> MineCycle.status(level(server),
                colony(server, id), mined(server, id)) == MineCycle.Status.DONE);
        check(world.getServer().computeOnServer(server -> mined(server, id).finds().size()) >= 2,
                "the cave and the crystal pocket are noted");
        check(world.getServer().computeOnServer(this::dry), "no water or lava in the mine");
        conserved(world, id, "after the level");
        for (int dir = 0; dir < 4; dir++) {
            tunnel(context, world, dir);
        }

        context.getInput().resizeWindow(1920, 1080);
        look(context, world, new Vec3(4.5D, Y, 8.5D), Vec3.atCenterOf(DESK));
        open(context, DESK);
        context.waitForScreen(MineDeskScreen.class);
        context.waitTicks(25);
        shot(context, "mine_desk");
        context.runOnClient(mc -> ((MineDeskScreen) mc.gui.screen()).showOres(""));
        context.waitTicks(5);
        shot(context, "mine_ores");
        context.runOnClient(mc -> mc.player.closeContainer());
        context.getInput().resizeWindow(854, 480);

        // What was closed off is opened when somebody asks.
        int finds = world.getServer().computeOnServer(server -> mined(server, id).finds().size());
        for (int i = 0; i < finds; i++) {
            int at = i;
            Mine.Find find = world.getServer().computeOnServer(server -> mined(server, id).finds().get(at));
            command(context, "nerocolonies mine explore " + find.id());
            System.out.println(LOG + find + " -> " + world.getServer().computeOnServer(server -> mined(server, id)
                    .finds().get(at).opened()));
        }
        check(world.getServer().computeOnServer(server -> mined(server, id).finds().stream()
                .filter(Mine.Find::opened).count()) >= 2, "two finds are open");
        conserved(world, id, "after opening the finds");
        context.waitTicks(40);
        check(world.getServer().computeOnServer(this::dry), "still no water or lava in the mine");
        for (int dir = 0; dir < 4; dir += 2) {
            Vec3 end = tunnelAt(dir, 9).add(0, 0.2D, 0);
            look(context, world, tunnelAt(dir, 5), end.add(0, 1.0D, 0));
            shot(context, "mine_find_" + dir);
        }

        // With nobody left at work the colony digs on by itself.
        command(context, "nerocolonies mine depth 40");
        long dug = world.getServer().computeOnServer(server -> mined(server, id).dug());
        world.getServer().runOnServer(server -> Population.colonistsOf(level(server), colony(server, id))
                .forEach(neran -> neran.setNoAi(true)));
        await(context, world, id, "the cycle digging for Miners who stand still", 6000,
                server -> mined(server, id).dug() > dug + 60);
        conserved(world, id, "after the cycle dug");
        world.getServer().runOnServer(server -> Population.colonistsOf(level(server), colony(server, id))
                .forEach(neran -> neran.setNoAi(false)));

        // Stopped: everybody comes up, and the Miners go back to the old quarry.
        command(context, "nerocolonies mine stop");
        look(context, world, middle.add(2.9D, 1.5D, 8.6D), middle.add(0, 2.9D, 0));
        await(context, world, id, "everybody back at the surface", 6000, server -> Population
                .colonistsOf(level(server), colony(server, id)).stream().noneMatch(n -> n.getY() < Y - 12));
        int pit = world.getServer().computeOnServer(server -> quarried(server, id));
        await(context, world, id, "the old quarry at work again", 24_000,
                server -> quarried(server, id) > pit + 12);

        command(context, "nerocolonies mine close confirm");
        check(world.getServer().computeOnServer(server -> mined(server, id)) == null, "the mine is closed");
        context.waitTicks(20);
        check(world.getServer().computeOnServer(server -> lift(server) == null), "the lift is gone");
        check(world.getServer().computeOnServer(server -> !level(server).getBlockState(this.shaft).isAir()),
                "a lid is on the shaft");
        conserved(world, id, "after closing");
        shot(context, "mine_closed");
        System.out.println(LOG + "all checks passed");
    }

    /** A Miner at work, from beside it. */
    private void scene(ClientGameTestContext context, TestSingleplayerContext world, UUID id) {
        for (int i = 0; i < 3; i++) {
            Vec3[] at = world.getServer().computeOnServer(server -> {
                ColonistEntity neran = below(server, id);
                return neran == null ? null : new Vec3[] {neran.position(), neran.getLookAngle()};
            });
            if (at != null) {
                Vec3 in = Vec3.atBottomCenterOf(this.shaft).subtract(at[0]).multiply(1, 0, 1).normalize();
                look(context, world, at[0].add(in.scale(3.2D)), at[0].add(0, 1.1D, 0));
                shot(context, "mine_work_" + i);
            }
            context.waitTicks(60);
        }
    }

    /** A cart on its way to the lift. */
    private void cart(ClientGameTestContext context, TestSingleplayerContext world, UUID id) {
        for (int i = 0; i < 4000; i += 2) {
            Vec3 at = world.getServer().computeOnServer(server -> level(server).getEntitiesOfClass(OreCartEntity.class,
                    new AABB(this.shaft).inflate(40)).stream().findFirst().map(Entity::position).orElse(null));
            if (at != null) {
                Vec3 in = Vec3.atBottomCenterOf(this.shaft).subtract(at).multiply(1, 0, 1).normalize();
                int n = this.carts++;
                look(context, world, at.add(in.scale(n % 2 == 0 ? 3.5D : -2.5D))
                        .add(in.z * 0.9D, 0.4D, -in.x * 0.9D), at.add(0, 0.5D, 0));
                shot(context, "mine_cart_" + n);
                System.out.println(LOG + "ok: a cart");
                if (this.carts >= 6) {
                    return;
                }
                context.waitTicks(50);
            }
            context.waitTicks(2);
        }
        if (this.carts == 0) {
            throw new AssertionError(LOG + "no cart was seen");
        }
    }

    private Vec3 tunnelAt(int dir, double along) {
        int dx = dir == 2 ? 1 : dir == 3 ? -1 : 0;
        int dz = dir == 0 ? 1 : dir == 1 ? -1 : 0;
        return Vec3.atBottomCenterOf(this.shaft).add(dx * along, 1 - DEPTH, dz * along);
    }

    private void tunnel(ClientGameTestContext context, TestSingleplayerContext world, int dir) {
        look(context, world, tunnelAt(dir, 2.0D), tunnelAt(dir, 14).add(0, 1.2D, 0));
        shot(context, "mine_tunnel_" + dir);
    }

    // ------------------------------------------------------------------------------------------------------------

    private static void ground(MinecraftServer server) {
        ServerLevel level = level(server);
        for (int x = -HALF; x <= HALF; x++) {
            for (int z = -HALF; z <= HALF; z++) {
                for (int y = BOTTOM; y < Y; y++) {
                    level.setBlock(new BlockPos(x, y, z), (y == Y - 1 ? Blocks.GRASS_BLOCK
                            : y > Y - 4 ? Blocks.DIRT : Blocks.STONE).defaultBlockState(), 2 | 16);
                }
            }
        }
    }

    private UUID found(MinecraftServer server) {
        ServerLevel level = level(server);
        ServerPlayer player = player(server);
        BlockPos beacon = new BlockPos(0, Y, 0);
        place(level, player, beacon, NeroColoniesBlocks.COLONY_BEACON.get().defaultBlockState());
        UUID id = ColonyApi.colonyAt(level, beacon).colonyId();
        for (int i = 0; i < 6; i++) {
            place(level, player, new BlockPos(-3 - i, Y, 4),
                    NeroColoniesBlocks.STORAGE_CRATE.get().defaultBlockState());
        }
        for (int i = 0; i < 4; i++) {
            place(level, player, new BlockPos(-6 + i * 2, Y, 12),
                    NeroColoniesBlocks.HABITAT_POD.get().defaultBlockState());
        }
        place(level, player, DESK, NeroColoniesBlocks.MINE_DESK.get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
        raise(level, id, "mine_head", new BlockPos(8, Y - 1, -14));
        ColonyBuildings.invalidate(id);
        give(server, id, Items.OAK_PLANKS, 448);
        give(server, id, Items.TORCH, 128);
        give(server, id, Items.BREAD, 512);
        give(server, id, Items.IRON_PICKAXE, 4);
        Population.spawnFounders(level, colony(server, id));
        Population.invalidate(id);
        Population.spawnFounders(level, colony(server, id));
        Population.invalidate(id);
        return id;
    }

    /** What the Miners are to meet on the level: iron, a crystal pocket, a cave, lava and water. */
    private void obstacles(MinecraftServer server) {
        ServerLevel level = level(server);
        for (int z = 4; z <= 6; z++) {
            cell(level, 2, 1, z, Blocks.IRON_ORE);
            cell(level, -2, 1, z, Blocks.IRON_ORE);
            cell(level, -z, 1, 2, Blocks.IRON_ORE);
        }
        box(level, -2, 2, 0, 4, 9, 13, Blocks.AMETHYST_BLOCK);
        box(level, -1, 1, 1, 3, 10, 12, Blocks.AIR);
        cell(level, 0, 1, 12, Blocks.AMETHYST_CLUSTER);
        box(level, 9, 16, 0, 4, -4, 4, Blocks.AIR);
        box(level, -1, 1, 0, 2, -13, -10, Blocks.LAVA);
        box(level, -14, -9, 0, 3, -2, 2, Blocks.WATER);
    }

    private void box(ServerLevel level, int x0, int x1, int y0, int y1, int z0, int z1, Block block) {
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    cell(level, x, y, z, block);
                }
            }
        }
    }

    private void cell(ServerLevel level, int x, int y, int z, Block block) {
        level.setBlock(this.shaft.offset(x, y + 1 - DEPTH, z), block.defaultBlockState(), 2 | 16);
    }

    /** Whether the shaft, the station and the tunnels as far as they are dug hold no fluid. */
    private boolean dry(MinecraftServer server) {
        ServerLevel level = level(server);
        for (int along = -18; along <= 18; along++) {
            for (int side = -1; side <= 1; side++) {
                for (int y = 1; y <= 3; y++) {
                    for (BlockPos pos : List.of(this.shaft.offset(along, y - DEPTH, side),
                            this.shaft.offset(side, y - DEPTH, along))) {
                        if (!level.getFluidState(pos).isEmpty() && open(level, pos)) {
                            System.out.println(LOG + "fluid at " + pos.subtract(this.shaft).toShortString());
                            return false;
                        }
                    }
                }
            }
        }
        return true;
    }

    /** Whether a fluid cell touches air: then it is in the mine, not behind its walls. */
    private static boolean open(ServerLevel level, BlockPos pos) {
        for (Direction way : Direction.values()) {
            if (level.getBlockState(pos.relative(way)).isAir()
                    || level.getBlockState(pos.relative(way)).is(NeroColoniesBlocks.MINE_SUPPORT.get())) {
                return true;
            }
        }
        return false;
    }

    /** How many cells of their quarries the Miners are done with. */
    private static int quarried(MinecraftServer server, UUID id) {
        return ColonyWorkSites.get(server).sites(id).stream().mapToInt(ColonyWorkSites.Site::cursor).sum();
    }

    private static Mine mined(MinecraftServer server, UUID id) {
        return ColonyMines.get(server).peek(id);
    }

    private MineLiftEntity lift(MinecraftServer server) {
        return level(server).getEntitiesOfClass(MineLiftEntity.class, new AABB(this.shaft).inflate(3, 60, 3)).stream()
                .findFirst().orElse(null);
    }

    /** Puts the player into the cage at the surface. */
    private boolean board(MinecraftServer server) {
        MineLiftEntity lift = lift(server);
        ServerPlayer player = player(server);
        if (lift == null) {
            return false;
        }
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        player.teleportTo(lift.getX(), lift.getY(), lift.getZ() + 2.0D);
        player.setXRot(40.0F);
        return lift.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO).consumesAction();
    }

    /** A Neran at work below ground, not in the lift. */
    private static ColonistEntity below(MinecraftServer server, UUID id) {
        return Population.colonistsOf(level(server), colony(server, id)).stream()
                .filter(neran -> neran.getY() < Y - DEPTH + 4 && neran.getVehicle() == null).findFirst().orElse(null);
    }

    /**
     * What must not change: stone with cobblestone, iron, and timber, wherever they are. {@code stock} is the
     * cobblestone in storage.
     */
    private Map<String, Integer> tally(MinecraftServer server, UUID id) {
        ServerLevel level = level(server);
        Map<String, Integer> sums = new TreeMap<>(Map.of("stone", 0, "iron", 0, "timber", 0, "stock", 0));
        for (BlockPos pos : BlockPos.betweenClosed(-HALF, BOTTOM, -HALF, HALF, Y + 12, HALF)) {
            BlockState state = level.getBlockState(pos);
            if (state.is(Blocks.STONE) || state.is(Blocks.COBBLESTONE)) {
                sums.merge("stone", 1, Integer::sum);
            } else if (state.is(Blocks.IRON_ORE)) {
                sums.merge("iron", 1, Integer::sum);
            } else if (state.is(Blocks.OAK_PLANKS) || state.is(NeroColoniesBlocks.MINE_SUPPORT.get())) {
                sums.merge("timber", 1, Integer::sum);
            }
        }
        ColonyStorage.stacks(server, id).forEach(stack -> {
            add(sums, stack);
            if (stack.is(Items.COBBLESTONE)) {
                sums.merge("stock", stack.getCount(), Integer::sum);
            }
        });
        for (ColonistEntity neran : Population.colonistsOf(level, colony(server, id))) {
            for (int i = 0; i < neran.inventory().getContainerSize(); i++) {
                add(sums, neran.inventory().getItem(i));
            }
        }
        level.getEntitiesOfClass(ItemEntity.class, new AABB(BlockPos.ZERO).inflate(80))
                .forEach(item -> add(sums, item.getItem()));
        return sums;
    }

    private static void add(Map<String, Integer> sums, ItemStack stack) {
        String key = stack.is(Items.COBBLESTONE) || stack.is(Items.STONE) ? "stone"
                : stack.is(Items.RAW_IRON) || stack.is(Items.IRON_ORE) ? "iron"
                : stack.is(Items.OAK_PLANKS) || stack.is(NeroColoniesItems.MINE_SUPPORT.get()) ? "timber" : null;
        if (key != null) {
            sums.merge(key, stack.getCount(), Integer::sum);
        }
    }

    private void conserved(TestSingleplayerContext world, UUID id, String when) {
        Map<String, Integer> now = world.getServer().computeOnServer(server -> tally(server, id));
        for (String key : List.of("stone", "iron", "timber")) {
            if (!now.get(key).equals(this.before.get(key))) {
                throw new AssertionError(LOG + when + ": " + key + " went from " + this.before + " to " + now + " "
                        + world.getServer().computeOnServer(server -> told(server, id)));
            }
        }
        System.out.println(LOG + "ok: nothing lost or doubled " + when + " " + now);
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

    private static String told(MinecraftServer server, UUID id) {
        StringBuilder text = new StringBuilder();
        for (ColonistEntity neran : Population.colonistsOf(level(server), colony(server, id))) {
            text.append(neran.professionId()).append(' ').append(neran.status()).append(' ')
                    .append(neran.getVehicle() == null ? "" : "lift ").append(neran.blockPosition().toShortString())
                    .append("; ");
        }
        Mine mine = mined(server, id);
        if (mine != null) {
            text.append("| ").append(MineCycle.status(level(server), colony(server, id), mine)).append(" shaft ")
                    .append(mine.shaftDepth()).append(" dug ").append(mine.dug());
            for (Mine.Level one : mine.levels()) {
                text.append(" level ").append(one.depth()).append(' ').append(one.percent(4)).append("% ")
                        .append(one.laid(0)).append('/').append(one.laid(1)).append('/').append(one.laid(2)).append('/')
                        .append(one.laid(3));
            }
            text.append(" finds ").append(mine.finds().size());
        }
        return text.toString();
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
