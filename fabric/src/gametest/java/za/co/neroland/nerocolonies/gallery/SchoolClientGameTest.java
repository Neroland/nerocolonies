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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.client.screen.SchoolBoardScreen;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyApi;
import za.co.neroland.nerocolonies.colony.ColonyBuildings;
import za.co.neroland.nerocolonies.colony.ColonyConstruction;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.colony.Population;
import za.co.neroland.nerocolonies.colony.orders.ColonyOrders;
import za.co.neroland.nerocolonies.colony.school.ColonySchool;
import za.co.neroland.nerocolonies.colony.school.Pupil;
import za.co.neroland.nerocolonies.colony.school.SchoolCycle;
import za.co.neroland.nerocolonies.colony.school.SchoolView;
import za.co.neroland.nerocolonies.colony.school.Signature;
import za.co.neroland.nerocolonies.content.Blueprint;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.NeranStatus;
import za.co.neroland.nerocolonies.registry.NeroColoniesBlocks;

/**
 * DEV ONLY: a real school day. Children and a grown-up learner walk to class and sit down, a Teacher teaches, the
 * children visit somebody at work and grow up with a talent, the learner takes up its new trade, and a practised
 * Toolsmith becomes a master whose pickaxe carries its name. Then the same with everybody standing still. Run it with
 * {@code ./gradlew :fabric:26.4.1:checkSchool}; the pictures go to {@code build/school-check}.
 */
@SuppressWarnings("UnstableApiUsage")
public final class SchoolClientGameTest implements FabricClientGameTest {

    private static final String LOG = "[school-check] ";
    private static final Identifier TOOLSMITH = trade("toolsmith");

    private Path out;
    private int y;
    private BlockPos school;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("neroland.school.check")) {
            return; // another client game test run of this source set
        }
        this.out = Path.of(System.getProperty("neroland.school.outDir"));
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
            school(context, world);
        }
    }

    private void school(ClientGameTestContext context, TestSingleplayerContext world) {
        world.getServer().runCommand("time set 1000");
        world.getServer().runCommand("gamerule spawn_mobs false");
        world.getServer().runCommand("gamerule advance_time false");
        world.getServer().runOnServer(server -> this.y = level(server).getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0));
        this.school = new BlockPos(7, this.y - 1, -16);
        UUID id = world.getServer().computeOnServer(this::found);
        Vec3 outside = new Vec3(7.5D, this.y + 3.0D, 6.5D);
        look(context, world, outside, middle(0, 2, 0));
        context.waitTicks(80);
        shot(context, "school_outside");
        context.getInput().resizeWindow(854, 480);

        // Trades, then two children and somebody who is to learn another trade.
        await(context, world, id, "a Teacher and a Toolsmith", 6000, server -> count(server, id, "teacher") >= 1
                && count(server, id, "toolsmith") >= 1);
        UUID learner = world.getServer().computeOnServer(server -> nerans(server, id).stream()
                .filter(n -> n.professionId() != null && !n.professionId().equals(TOOLSMITH)
                        && !n.professionId().equals(SchoolCycle.TEACHER)).findFirst().orElseThrow().getUUID());
        List<UUID> children = world.getServer().computeOnServer(server -> {
            List<ColonistEntity> two = nerans(server, id).stream().filter(n -> n.professionId() == null).limit(3).toList();
            two.forEach(n -> n.makeChild(level(server).getGameTime()));
            return two.stream().map(Entity::getUUID).toList();
        });
        check(children.size() >= 2, children.size() + " children");
        int number = world.getServer().computeOnServer(server -> number(server, id, learner));
        Identifier old = world.getServer().computeOnServer(server -> neran(server, learner).professionId());
        command(context, "nerocolonies school learn " + number + " nerocolonies:toolsmith");
        check(world.getServer().computeOnServer(server -> TOOLSMITH.equals(row(server, id, learner).wish())),
                "the learner (" + old + ") is to learn the Toolsmith's trade");

        // In class.
        await(context, world, id, "three pupils on their chairs and the Teacher at the board", 6000,
                server -> with(server, id, NeranStatus.SEATED) >= 3 && with(server, id, NeranStatus.TEACHING) >= 1);
        look(context, world, middle(-3.7D, 1.3D, 0.6D), middle(0.6D, 0.8D, -3.4D));
        shot(context, "school_lesson");
        look(context, world, middle(3.8D, 1.5D, -4.4D), middle(-0.6D, 0.8D, -1.2D));
        shot(context, "school_pupils");
        board(context, world, id, "school_board");
        await(context, world, id, "the lessons counted", 6000, server -> lessons(server, id, learner) >= 1
                && children.stream().allMatch(c -> lessons(server, id, c) >= 1));
        await(context, world, id, "the learner at its new trade", 6000,
                server -> TOOLSMITH.equals(neran(server, learner).professionId()));
        check(world.getServer().computeOnServer(server -> neran(server, learner).professionXp()) > 0,
                "it starts with what it learned in class");

        // The afternoon: the children visit somebody at work.
        world.getServer().runCommand("time set 7500");
        await(context, world, id, "a child watching somebody at work", 6000, server -> watching(server, children) != null);
        Vec3[] at = world.getServer().computeOnServer(server -> watching(server, children));
        if (at != null) {
            Vec3 half = at[0].add(at[1]).scale(0.5D).add(0, 0.9D, 0);
            look(context, world, world.getServer().computeOnServer(server -> clear(server, half, at[1].subtract(at[0])))
                            .add(0, -1.1D, 0),
                    half);
            shot(context, "school_visit");
        }
        await(context, world, id, "a leaning for every child", 8000, server -> children.stream().allMatch(c ->
                !person(server, id, c).talent().isEmpty()));
        world.getServer().runOnServer(server -> children.forEach(c -> neran(server, c).makeChild(-1L)));
        await(context, world, id, "the children grown up with a talent", 1200, server -> children.stream().allMatch(c ->
                !neran(server, c).isChildNeran() && row(server, id, c).talent() != null));

        // A practised Toolsmith becomes a master, and its apprentice learns beside it.
        UUID smith = world.getServer().computeOnServer(server -> {
            ColonistEntity best = nerans(server, id).stream().filter(n -> TOOLSMITH.equals(n.professionId())
                    && !n.getUUID().equals(learner)).findFirst().orElseThrow();
            best.addProfessionXp(20_000);
            return best.getUUID();
        });
        await(context, world, id, "a master", 2000, server -> row(server, id, smith) != null
                && row(server, id, smith).master(TOOLSMITH));
        await(context, world, id, "an apprentice beside it", 2000, server -> !person(server, id, learner).mentor().isEmpty());
        command(context, "nerocolonies orders make minecraft:iron_pickaxe 2");
        command(context, "nerocolonies orders make minecraft:iron_bars 16");
        await(context, world, id, "two pickaxes and the iron bars", 24_000, server -> made(server, id).size() >= 2
                && ColonyOrders.get(server).peek(id).goods().stream().filter(s -> s.is(Items.IRON_BARS))
                        .mapToInt(ItemStack::getCount).sum() >= 16);
        List<ItemStack> picks = world.getServer().computeOnServer(server -> made(server, id));
        picks.forEach(pick -> System.out.println(LOG + "made: " + pick.getMaxDamage() + " " + pick.getComponentsPatch()));
        check(world.getServer().computeOnServer(server -> ColonyOrders.get(server).peek(id).goods().stream()
                .filter(s -> s.is(Items.IRON_BARS)).allMatch(s -> ItemStack.isSameItemSameComponents(s,
                        new ItemStack(Items.IRON_BARS)))), "iron bars stay plain and stack");

        // With everybody standing still the cycle does the same: the day's lesson and a signed tool.
        world.getServer().runOnServer(server -> nerans(server, id).forEach(n -> n.setNoAi(true)));
        command(context, "nerocolonies orders make minecraft:iron_axe 1");
        await(context, world, id, "an axe by the colony cycle", 24_000, server -> ColonyOrders.get(server).peek(id)
                .goods().stream().anyMatch(s -> s.is(Items.IRON_AXE)));
        check(world.getServer().computeOnServer(server -> ColonyOrders.get(server).peek(id).goods().stream()
                .filter(s -> s.is(Items.IRON_AXE)).allMatch(s -> Signature.signed(s) && s.getMaxDamage() > 250)),
                "the axe is signed and lasts longer");
        world.getServer().runCommand("time set 1000");
        UUID again = world.getServer().computeOnServer(server -> {
            ColonistEntity one = neran(server, children.get(0));
            one.makeChild(level(server).getGameTime());
            return one.getUUID();
        });
        int had = world.getServer().computeOnServer(server -> lessons(server, id, again));
        world.getServer().runCommand("time set 6500");
        await(context, world, id, "the day's lesson counted by the cycle", 12_000,
                server -> lessons(server, id, again) > had);
        check(world.getServer().computeOnServer(server -> lessons(server, id, again)) == had + 1, "and only once");

        // The page with a master on it.
        world.getServer().runCommand("time set 1000");
        world.getServer().runOnServer(server -> {
            nerans(server, id).forEach(n -> n.setNoAi(false));
            player(server).getInventory().clearContent();
            player(server).getInventory().add(ColonyOrders.get(server).peek(id).goods().stream()
                    .filter(s -> s.is(Items.IRON_AXE)).findFirst().orElseThrow().copy());
        });
        context.waitTicks(200);
        board(context, world, id, "school_masters");
        System.out.println(LOG + "all checks passed");
    }

    /** Opens the School Board and takes its two pages. */
    private void board(ClientGameTestContext context, TestSingleplayerContext world, UUID id,
            String name) {
        context.getInput().resizeWindow(1920, 1080);
        BlockPos pos = this.school.offset(6, 2, 1);
        look(context, world, Vec3.atBottomCenterOf(pos).add(0, -1, 2.5D), Vec3.atCenterOf(pos));
        open(context, pos);
        context.waitForScreen(SchoolBoardScreen.class);
        context.waitTicks(25);
        shot(context, name);
        int one = world.getServer().computeOnServer(server -> nerans(server, id).stream()
                .filter(n -> !n.isChildNeran()).findFirst().orElseThrow().getId());
        context.runOnClient(mc -> ((SchoolBoardScreen) mc.gui.screen()).showTrades(one));
        context.waitTicks(5);
        shot(context, name + "_trades");
        context.runOnClient(mc -> mc.player.closeContainer());
        context.getInput().resizeWindow(854, 480);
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
            place(level, player, new BlockPos(-10 + i * 2, this.y, 12),
                    NeroColoniesBlocks.HABITAT_POD.get().defaultBlockState());
        }
        place(level, player, new BlockPos(-3, this.y, 8), NeroColoniesBlocks.ORDER_BOARD.get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
        place(level, player, new BlockPos(-5, this.y, 8), NeroColoniesBlocks.PICKUP_COUNTER.get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
        raise(level, id, "school_2", this.school);
        raise(level, id, "toolsmiths_forge", new BlockPos(-6, this.y - 1, -14));
        raise(level, id, "farm_plot", new BlockPos(-18, this.y - 1, -14));
        ColonyBuildings.invalidate(id);
        give(server, id, Items.IRON_INGOT, 128);
        give(server, id, Items.OAK_PLANKS, 128);
        give(server, id, Items.STICK, 64);
        give(server, id, Items.COAL, 64);
        give(server, id, Items.BREAD, 512);
        for (int i = 0; i < 4; i++) {
            Population.spawnFounders(level, colony(server, id));
            Population.invalidate(id);
        }
        return id;
    }

    /** A place in the School, from the middle of its floor. */
    private Vec3 middle(double x, double up, double z) {
        return new Vec3(this.school.getX() + 6.5D + x, this.school.getY() + 1.0D + up, this.school.getZ() + 6.5D + z);
    }

    private static Identifier trade(String path) {
        return Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, path);
    }

    /** The number the commands know a Neran by: its place in the list. */
    private static int number(MinecraftServer server, UUID id, UUID neran) {
        int entity = neran(server, neran).getId();
        return SchoolView.of(level(server), colony(server, id), true).people().stream()
                .map(SchoolView.Person::entity).toList().indexOf(entity) + 1;
    }

    private static List<ColonistEntity> nerans(MinecraftServer server, UUID id) {
        return Population.colonistsOf(level(server), colony(server, id));
    }

    private static ColonistEntity neran(MinecraftServer server, UUID neran) {
        return (ColonistEntity) level(server).getEntity(neran);
    }

    private static long count(MinecraftServer server, UUID id, String trade) {
        return nerans(server, id).stream().filter(n -> trade(trade).equals(n.professionId())).count();
    }

    private static long with(MinecraftServer server, UUID id, NeranStatus status) {
        return nerans(server, id).stream().filter(n -> n.status() == status).count();
    }

    private static Pupil row(MinecraftServer server, UUID id, UUID neran) {
        return ColonySchool.get(server).peek(id, neran);
    }

    private static int lessons(MinecraftServer server, UUID id, UUID neran) {
        Pupil row = row(server, id, neran);
        return row == null ? 0 : row.lessons();
    }

    private static SchoolView.Person person(MinecraftServer server, UUID id, UUID neran) {
        int number = neran(server, neran).getId();
        return SchoolView.of(level(server), colony(server, id), true).people().stream()
                .filter(p -> p.entity() == number).findFirst().orElseThrow();
    }

    /** A child on a visit and the one it watches, when they are close. */
    private static Vec3[] watching(MinecraftServer server, List<UUID> children) {
        for (UUID child : children) {
            ColonistEntity one = neran(server, child);
            SchoolCycle.Call call = SchoolCycle.call(one);
            Entity host = call == null || call.at() == null ? null : level(server).getEntity(call.at());
            if (host != null && host.distanceToSqr(one) < 9.0D) {
                return new Vec3[] {one.position(), host.position()};
            }
        }
        return null;
    }

    /** The side with the longest clear view of a place, at most three and a half blocks away. */
    private static Vec3 clear(MinecraftServer server, Vec3 of, Vec3 line) {
        Vec3 best = of;
        Vec3 along = new Vec3(line.x, 0, line.z).normalize();
        for (int turn = 0; turn < 16; turn++) {
            Vec3 way = new Vec3(Math.cos(turn * Math.PI / 8), 0.25D, Math.sin(turn * Math.PI / 8));
            if (Math.abs(way.x * along.x + way.z * along.z) > 0.6D) {
                continue; // one would stand in front of the other
            }
            Vec3 end = level(server).clip(new ClipContext(of, of.add(way.scale(3.8D)), ClipContext.Block.OUTLINE,
                    ClipContext.Fluid.NONE, CollisionContext.empty())).getLocation().subtract(way.scale(0.3D));
            if (end.distanceToSqr(of) > best.distanceToSqr(of) + 0.01D) {
                best = end;
            }
        }
        return best;
    }

    private static List<ItemStack> made(MinecraftServer server, UUID id) {
        return ColonyOrders.get(server).peek(id).goods().stream().filter(s -> s.is(Items.IRON_PICKAXE)).toList();
    }

    private static String told(MinecraftServer server, UUID id) {
        StringBuilder text = new StringBuilder();
        for (ColonistEntity neran : nerans(server, id)) {
            SchoolCycle.Call call = SchoolCycle.call(neran);
            text.append(neran.isChildNeran() ? "child" : neran.professionId() == null ? "-"
                    : neran.professionId().getPath()).append(' ').append(neran.status()).append(' ')
                    .append(call == null ? "" : call.errand()).append(' ')
                    .append(neran.blockPosition().toShortString())
                    .append("; ");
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
