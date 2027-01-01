package za.co.neroland.nerocolonies.gallery;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;

import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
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
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.client.screen.InnScreen;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyApi;
import za.co.neroland.nerocolonies.colony.ColonyBuildings;
import za.co.neroland.nerocolonies.colony.ColonyConstruction;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.colony.Construction;
import za.co.neroland.nerocolonies.colony.Population;
import za.co.neroland.nerocolonies.colony.visitors.ColonyVisitors;
import za.co.neroland.nerocolonies.colony.visitors.Guest;
import za.co.neroland.nerocolonies.colony.visitors.VisitorsAccess;
import za.co.neroland.nerocolonies.content.Blueprint;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.VisitorEntity;
import za.co.neroland.nerocolonies.registry.NeroColoniesBlocks;
import za.co.neroland.nerolandcore.config.ConfigManager;

/**
 * DEV ONLY: real visitors. Nerans build an Inn, visitors arrive on foot, by cart and by tram, look round, shelter
 * when the bell rings, sleep in the Inn's beds and go home or move in. Then the same with everybody standing still.
 * Run it with {@code ./gradlew :fabric:26.4.1:checkInn}; the pictures go to {@code build/inn-check}.
 */
@SuppressWarnings("UnstableApiUsage")
public final class InnClientGameTest implements FabricClientGameTest {

    private static final String LOG = "[inn-check] ";

    private Path out;
    private int y;
    private BlockPos inn;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("neroland.inn.check")) {
            return; // another client game test run of this source set
        }
        this.out = Path.of(System.getProperty("neroland.inn.outDir"));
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
            inn(context, world);
        }
    }

    private void inn(ClientGameTestContext context, TestSingleplayerContext world) {
        world.getServer().runCommand("time set 1000");
        world.getServer().runCommand("gamerule spawn_mobs false");
        world.getServer().runCommand("gamerule advance_time false");
        world.getServer().runOnServer(server -> this.y = level(server).getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0));
        this.inn = new BlockPos(5, this.y - 1, -19);
        config(world, "constructionBlocksPerCycle", "24");
        config(world, "visitorInterval", "600");
        UUID id = world.getServer().computeOnServer(this::found);
        look(context, world, new Vec3(14.5D, this.y + 5.0D, 8.5D), middle(9.5D, 3, 6));
        context.getInput().resizeWindow(854, 480);

        // Nerans build the first Inn themselves, beds and all.
        await(context, world, id, "an Inn built by the colony", 40_000, server -> level(server) != null
                && VisitorsAccess.innLevel(level(server), colony(server, id)) == 1);
        this.inn = world.getServer().computeOnServer(server -> ColonyConstruction.get(server).plan(id).structures()
                .stream().filter(one -> "inn".equals(one.blueprint().getPath())).findFirst().orElseThrow().origin());
        check(world.getServer().computeOnServer(server -> beds(server)) == 6, "three whole beds: "
                + world.getServer().computeOnServer(server -> beds(server)) + " halves");
        front(context, world);
        shot(context, "inn_1");
        for (int level = 2; level <= 3; level++) {
            int now = level;
            world.getServer().runOnServer(server -> {
                ColonyConstruction.Plan plan = ColonyConstruction.get(server).plan(id);
                VisitorsAccess.dropInn(plan);
                raise(level(server), id, "inn_" + now, this.inn);
                ColonyBuildings.invalidate(id);
            });
            context.waitTicks(40);
            front(context, world);
            shot(context, "inn_" + level);
        }
        world.getServer().runCommand("gamemode creative @a");
        context.waitTicks(5);
        context.getInput().resizeWindow(854, 480);
        await(context, world, id, "an Innkeeper", 6000, server -> count(server, id, "innkeeper") == 1);

        // The Innkeeper behind the desk.
        await(context, world, id, "the Innkeeper at the desk", 6000, server -> nerans(server, id).stream().anyMatch(
                n -> "innkeeper".equals(path(n)) && n.blockPosition().closerThan(this.inn.offset(9, 2, 4), 1.5D)));
        look(context, world, middle(9.5D, 2.2D, 9.3D).add(1.6D, -1.0D, 0), middle(9.3D, 2.0D, 4.5D));
        shot(context, "inn_hall");

        // They come, and they look round by themselves.
        await(context, world, id, "a visitor in the world", 4000, server -> !visitors(server).isEmpty());
        follow(context, world, "visitor_arrives");
        await(context, world, id, "three visitors", 8000, server -> visitors(server).size() >= 3);
        for (String doing : List.of("eat", "shop", "see")) {
            await(context, world, id, "a visitor busy: " + doing, 12_000, server -> {
                VisitorsAccess.hurry(server, id);
                return visitors(server).stream().anyMatch(v -> doing.equals(v.doing()));
            });
            Integer who = world.getServer().computeOnServer(server -> visitors(server).stream()
                    .filter(v -> doing.equals(v.doing())).map(Entity::getId).findFirst().orElse(null));
            if (who != null) {
                near(context, world, who);
                shot(context, "visitor_" + doing);
            }
        }
        await(context, world, id, "eight visits", 20_000, server -> account(server, id).guests().stream()
                .mapToInt(Guest::total).sum() >= 8);
        check(world.getServer().computeOnServer(server -> nerans(server, id).stream().noneMatch(
                n -> visitors(server).stream().anyMatch(v -> v.getUUID().equals(n.getUUID())))), "no guest is a Neran");
        desk(context, world, "inn_desk");

        // The bell.
        world.getServer().runOnServer(server -> place(level(server), player(server), new BlockPos(2, this.y, -4),
                NeroColoniesBlocks.ALARM_BELL.get().defaultBlockState()));
        command(context, "nerocolonies bell ring");
        await(context, world, id, "every visitor in the Inn", 1100, server -> visitors(server).stream()
                .filter(v -> v.exit() == null).allMatch(v -> inside(v.blockPosition())));
        command(context, "nerocolonies bell clear");

        // The night.
        world.getServer().runCommand("time set 14000");
        await(context, world, id, "a visitor asleep in a bed", 4000, server -> visitors(server).stream()
                .anyMatch(VisitorEntity::isSleeping));
        context.waitTicks(300);
        Integer asleep = world.getServer().computeOnServer(server -> visitors(server).stream()
                .filter(VisitorEntity::isSleeping).map(Entity::getId).findFirst().orElse(null));
        if (asleep != null) {
            world.getServer().runCommand("effect give @a minecraft:night_vision infinite 0 true");
            near(context, world, asleep);
            shot(context, "visitor_sleeps");
        }
        world.getServer().runCommand("time set 1000");

        // Somebody asks to stay, and is let in from the desk: only once there is a bed for it.
        world.getServer().runOnServer(server -> {
            for (int i = 0; i < 8; i++) {
                place(level(server), player(server), new BlockPos(-10 + i * 2, this.y, 15),
                        NeroColoniesBlocks.HABITAT_POD.get().defaultBlockState());
            }
            give(server, id, Items.BREAD, 256);
        });
        await(context, world, id, "a free bed in the colony", 2000,
                server -> VisitorsAccess.bedFree(level(server), colony(server, id)));
        UUID asks = world.getServer().computeOnServer(server -> VisitorsAccess.ask(server, id,
                Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "toolsmith")));
        desk(context, world, "inn_asks");
        int had = world.getServer().computeOnServer(server -> nerans(server, id).size());
        int row = world.getServer().computeOnServer(server -> VisitorsAccess.row(server, id, asks));
        command(context, "nerocolonies inn info");
        command(context, "nerocolonies inn welcome " + row);
        check(world.getServer().computeOnServer(server -> nerans(server, id).size()) == had + 1, "one Neran more");
        check(world.getServer().computeOnServer(server -> nerans(server, id).stream().anyMatch(
                n -> "toolsmith".equals(path(n)) && n.professionLevel() >= 3)), "who brought a skill");
        check(world.getServer().computeOnServer(server -> !VisitorsAccess.here(server, id, asks)
                && account(server, id).stayed() == 1), "and is no guest any more");

        // Home again, and something left behind.
        UUID goes = world.getServer().computeOnServer(server -> VisitorsAccess.leave(server, id));
        await(context, world, id, "a visitor gone home", 4000, server -> !VisitorsAccess.here(server, id, goes)
                && level(server).getEntity(goes) == null);
        await(context, world, id, "gifts in storage", 20_000, server -> account(server, id).parcels() > 0);

        // Nobody moves: the colony cycle counts the visits, each once.
        world.getServer().runOnServer(server -> visitors(server).forEach(v -> v.setNoAi(true)));
        int[] before = world.getServer().computeOnServer(server -> VisitorsAccess.visits(server, id));
        long from = world.getServer().computeOnServer(server -> level(server).getGameTime());
        await(context, world, id, "visits counted by the cycle", 20_000, server -> {
            visitors(server).forEach(v -> v.setNoAi(true));
            return VisitorsAccess.visits(server, id)[1] > before[1] + 2;
        });
        long took = world.getServer().computeOnServer(server -> level(server).getGameTime()) - from;
        int[] after = world.getServer().computeOnServer(server -> VisitorsAccess.visits(server, id));
        check(after[1] <= (took / 3_000L + 2) * 8, "and no more than are due: " + after[1]);

        // The bed halves of the highest Inn, and the off switch.
        config(world, "visitors", "false");
        await(context, world, id, "everybody gone when visitors are off", 6000, server -> visitors(server).isEmpty()
                && account(server, id).guests().isEmpty());
        System.out.println(LOG + "all checks passed");
    }

    private void front(ClientGameTestContext context, TestSingleplayerContext world) {
        context.getInput().resizeWindow(1920, 1080);
        world.getServer().runCommand("gamemode spectator @a");
        context.waitTicks(5);
        look(context, world, middle(-3.0D, 9.0D, 25.0D), middle(9.0D, 4.0D, 7.0D));
        context.waitTicks(40);
    }

    /** Opens the Reception Desk and takes its two pages. */
    private void desk(ClientGameTestContext context, TestSingleplayerContext world, String name) {
        context.getInput().resizeWindow(1920, 1080);
        BlockPos pos = this.inn.offset(9, 1, 5);
        look(context, world, Vec3.atBottomCenterOf(pos).add(0, 0, 1.8D), Vec3.atCenterOf(pos));
        open(context, pos);
        context.waitForScreen(InnScreen.class);
        context.getInput().setCursorPos(2, 2); // no hover text in the picture
        context.waitTicks(25);
        shot(context, name);
        context.runOnClient(mc -> ((InnScreen) mc.gui.screen()).showSights(true));
        context.waitTicks(5);
        shot(context, name + "_sights");
        context.runOnClient(mc -> mc.player.closeContainer());
        context.getInput().resizeWindow(854, 480);
    }

    private void follow(ClientGameTestContext context, TestSingleplayerContext world, String name) {
        int who = world.getServer().computeOnServer(server -> visitors(server).get(0).getId());
        near(context, world, who);
        shot(context, name);
    }

    /** Looks at somebody from a place with a clear view. */
    private static void near(ClientGameTestContext context, TestSingleplayerContext world, int who) {
        context.getInput().resizeWindow(1920, 1080);
        Vec3[] view = world.getServer().computeOnServer(server -> {
            Entity one = level(server).getEntity(who);
            Vec3 of = one == null ? Vec3.ZERO : one.position().add(0, 1.2D, 0);
            Vec3 best = of;
            for (int turn = 0; turn < 16; turn++) {
                Vec3 way = new Vec3(Math.cos(turn * Math.PI / 8), 0.3D, Math.sin(turn * Math.PI / 8));
                Vec3 end = level(server).clip(new ClipContext(of, of.add(way.scale(4.5D)), ClipContext.Block.OUTLINE,
                        ClipContext.Fluid.NONE, CollisionContext.empty())).getLocation().subtract(way.scale(0.3D));
                if (end.distanceToSqr(of) > best.distanceToSqr(of) + 0.01D) {
                    best = end;
                }
            }
            return new Vec3[] {best, of};
        });
        look(context, world, view[0].add(0, -1.62D, 0), view[1]);
    }

    private static void config(TestSingleplayerContext world, String name, String value) {
        world.getServer().runOnServer(server -> {
            Map<String, String> all = new HashMap<>(ConfigManager.serverAuthoritativeSnapshot());
            String key = all.keySet().stream().filter(k -> k.contains(NeroColoniesCommon.MOD_ID)
                    && k.endsWith(name) && !Character.isLetter(k.charAt(k.length() - name.length() - 1)))
                    .findFirst().orElseThrow(() -> new AssertionError(LOG + name + " in " + all.keySet()));
            all.put(key, value);
            ConfigManager.applyServerValues(all);
        });
    }

    // ------------------------------------------------------------------------------------------------------------

    private UUID found(MinecraftServer server) {
        ServerLevel level = level(server);
        ServerPlayer player = player(server);
        BlockPos beacon = new BlockPos(0, this.y, 0);
        place(level, player, beacon, NeroColoniesBlocks.COLONY_BEACON.get().defaultBlockState());
        UUID id = ColonyApi.colonyAt(level, beacon).colonyId();
        for (int i = 0; i < 6; i++) {
            place(level, player, new BlockPos(-3 - i, this.y, 4),
                    NeroColoniesBlocks.STORAGE_CRATE.get().defaultBlockState());
        }
        for (int i = 0; i < 10; i++) {
            place(level, player, new BlockPos(-10 + i * 2, this.y, 12),
                    NeroColoniesBlocks.HABITAT_POD.get().defaultBlockState());
        }
        raise(level, id, "canteen", new BlockPos(-14, this.y - 1, -12));
        raise(level, id, "market_square", new BlockPos(-20, this.y - 1, -1));
        raise(level, id, "well_plaza", new BlockPos(-25, this.y - 1, -13));
        raise(level, id, "toolsmiths_forge", new BlockPos(14, this.y - 1, 2));
        ColonyBuildings.invalidate(id);
        give(server, id, Items.OAK_PLANKS, 320);
        give(server, id, Items.COBBLESTONE, 128);
        give(server, id, Items.OAK_LOG, 64);
        Blueprint inn = ColonyDefinitions.blueprintsForServer(server).get(
                Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "inn"));
        inn.materials().forEach(line -> line.item().ifPresent(item -> give(server, id,
                BuiltInRegistries.ITEM.getValue(item), line.count())));
        give(server, id, Items.IRON_INGOT, 16);
        give(server, id, Items.BREAD, 512);
        for (int i = 0; i < 4; i++) {
            Population.spawnFounders(level, colony(server, id));
            Population.invalidate(id);
        }
        ColonyConstruction.get(server).plan(id).enqueue(new ColonyConstruction.Planned(inn.id(), this.inn,
                Rotation.NONE));
        ColonyConstruction.get(server).touch();
        return id;
    }

    private long beds(MinecraftServer server) {
        return BlockPos.betweenClosedStream(this.inn, this.inn.offset(18, 12, 13))
                .filter(pos -> level(server).getBlockState(pos).getBlock() instanceof BedBlock).count();
    }

    private boolean inside(BlockPos pos) {
        BlockPos at = pos.subtract(this.inn);
        return at.getX() >= 0 && at.getX() < 19 && at.getZ() >= 0 && at.getZ() < 14;
    }

    /** A place from the Inn's corner. */
    private Vec3 middle(double x, double up, double z) {
        return new Vec3(this.inn.getX() + x, this.inn.getY() + up, this.inn.getZ() + z);
    }

    private static List<VisitorEntity> visitors(MinecraftServer server) {
        List<VisitorEntity> all = new java.util.ArrayList<>();
        level(server).getAllEntities().forEach(one -> {
            if (one instanceof VisitorEntity visitor && visitor.isAlive()) {
                all.add(visitor);
            }
        });
        return all;
    }

    private static ColonyVisitors.Account account(MinecraftServer server, UUID id) {
        return ColonyVisitors.get(server).peek(id);
    }

    private static String path(ColonistEntity neran) {
        return neran.professionId() == null ? "" : neran.professionId().getPath();
    }

    private static String told(MinecraftServer server, UUID id) {
        StringBuilder text = new StringBuilder("site ").append(Construction.progressPercent(server, id)).append("% ");
        for (VisitorEntity one : visitors(server)) {
            text.append(one.kind().id()).append(' ').append(one.doing()).append(' ')
                    .append(one.blockPosition().toShortString()).append("; ");
        }
        nerans(server, id).stream().filter(n -> "innkeeper".equals(path(n))).forEach(n -> text.append("innkeeper ")
                .append(n.blockPosition().toShortString()).append(' ').append(n.status()).append(' ')
                .append(za.co.neroland.nerocolonies.entity.ai.WorkGoal.whyNot(n, false)).append(" works at ")
                .append(n.jobStationPos()).append(" path ").append(n.getNavigation().getPath()).append("; "));
        ColonyVisitors.Account account = account(server, id);
        if (account != null) {
            text.append("guests ").append(account.guests().size()).append(" came ").append(account.came())
                    .append(" fame ").append(account.fame()).append(" till ").append(account.till())
                    .append(" parcels ").append(account.parcels());
        }
        return text.toString();
    }

    private static Identifier trade(String path) {
        return Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, path);
    }

    private static List<ColonistEntity> nerans(MinecraftServer server, UUID id) {
        return Population.colonistsOf(level(server), colony(server, id));
    }

    private static long count(MinecraftServer server, UUID id, String trade) {
        return nerans(server, id).stream().filter(n -> trade(trade).equals(n.professionId())).count();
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
