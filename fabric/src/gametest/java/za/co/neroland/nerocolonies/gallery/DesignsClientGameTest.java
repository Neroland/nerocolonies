package za.co.neroland.nerocolonies.gallery;

import java.lang.reflect.Method;
import java.nio.file.Files;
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
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import za.co.neroland.nerolandcore.config.ConfigValue;
import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.client.screen.DesignBookScreen;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyApi;
import za.co.neroland.nerocolonies.colony.ColonyBuildings;
import za.co.neroland.nerocolonies.colony.ColonyConstruction;
import za.co.neroland.nerocolonies.colony.ColonyPlanner;
import za.co.neroland.nerocolonies.colony.ColonyProgress;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.colony.Population;
import za.co.neroland.nerocolonies.colony.designs.ColonyDesigns;
import za.co.neroland.nerocolonies.colony.designs.Design;
import za.co.neroland.nerocolonies.colony.designs.DesignBlockChecks;
import za.co.neroland.nerocolonies.colony.designs.DesignBlueprints;
import za.co.neroland.nerocolonies.colony.designs.DesignCosts;
import za.co.neroland.nerocolonies.colony.designs.DesignDesk;
import za.co.neroland.nerocolonies.colony.designs.ExampleHouse;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.Blueprint;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.registry.NeroColoniesBlocks;
import za.co.neroland.nerocolonies.registry.NeroColoniesItems;

/**
 * DEV ONLY: a player marks a house, the colony builds it again, lives in it, mends it and makes it larger. Every item
 * is counted: a building costs exactly what it is made of, and never gives more back. Run it with
 * {@code ./gradlew :fabric:26.4.1:checkDesigns}; the pictures go to {@code build/design-check}.
 */
@SuppressWarnings("UnstableApiUsage")
public final class DesignsClientGameTest implements FabricClientGameTest {

    private static final String LOG = "[design-check] ";

    private Path out;
    private int y;
    /** The lowest north-west corner of the house, of its larger version and of the place the colony builds at. */
    private BlockPos house;
    private BlockPos larger;
    private BlockPos site;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("neroland.design.check")) {
            return; // another client game test run of this source set
        }
        this.out = Path.of(System.getProperty("neroland.design.outDir"));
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
            designs(context, world);
        }
    }

    private void designs(ClientGameTestContext context, TestSingleplayerContext world) {
        world.getServer().runCommand("time set 1000");
        world.getServer().runCommand("gamerule spawn_mobs false");
        world.getServer().runCommand("gamerule advance_time false");
        world.getServer().runOnServer(server -> {
            DesignBlockChecks.run(level(server));
            set(NeroColoniesConfig.CONSTRUCTION_BLOCKS_PER_CYCLE, "16");
            set(NeroColoniesConfig.COLONY_TICK_INTERVAL_TICKS, "40");
            set(NeroColoniesConfig.HOUSING_SCAN_INTERVAL_TICKS, "100");
            this.y = level(server).getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
        });
        System.out.println(LOG + "ok: no block gives more than it costs");
        this.house = new BlockPos(-20, this.y - 1, 10);
        this.larger = new BlockPos(-32, this.y - 1, 10);
        this.site = new BlockPos(-8, this.y, 10); // like every building of a colony, on the ground and not in it
        UUID id = world.getServer().computeOnServer(this::found);
        context.waitTicks(40);
        check(world.getServer().computeOnServer(server -> ColonyProgress.starterWorksDone(server, colony(server, id))),
                "the Starter Works stand");

        // The player marks the house with the book in hand, and the side its door is on.
        Vec3 view = new Vec3(-12.5D, this.y + 4.5D, 24.5D);
        look(context, world, view, Vec3.atCenterOf(this.house.offset(3, 3, 3)));
        shot(context, "design_house");
        mark(context, world, this.house);
        look(context, world, view, Vec3.atCenterOf(this.house.offset(3, 3, 3)));
        context.waitTicks(20);
        shot(context, "design_marks");
        context.getInput().resizeWindow(1920, 1080);
        openBook(context);
        shot(context, "design_book_empty");
        // By mouse, as a player does it: the tab, Read, the kinds of use, and Add.
        click(context, 648, 188);
        shot(context, "design_book_marked");
        click(context, 972, 488);
        context.runOnClient(mc -> book(mc).typeName("Cottage"));
        context.waitTicks(25);
        click(context, 768, 344);
        shot(context, "design_book_trades");
        click(context, 620, 344); // the Beastkeeper, and then a home after all
        click(context, 620, 344);
        shot(context, "design_book_new");
        click(context, 1420, 676);
        check(designs(world, id).size() == 1, "the cottage is a design");
        Design cottage = designs(world, id).get(0);
        shot(context, "design_book_first");
        click(context, 1248, 380);
        shot(context, "design_book_bill");
        context.runOnClient(mc -> mc.player.closeContainer());
        check(!new String(cottage.levels().get(0), java.nio.charset.StandardCharsets.ISO_8859_1).contains("diamond"),
                "what lies in the chest is not in the design");

        // Exactly its bill in storage, and two more of a few things nobody else uses.
        Map<Item, Integer> bill = world.getServer().computeOnServer(server -> DesignCosts.total(blueprint(server,
                cottage, 1)));
        world.getServer().runOnServer(server -> bill.forEach((item, count) -> give(server, id, item, count)));
        List<Item> own = List.of(Items.OAK_DOOR, red_bed(), candle(), Items.SPRUCE_STAIRS, Items.CHEST, Items.LANTERN);
        world.getServer().runOnServer(server -> own.forEach(item -> give(server, id, item, 2)));
        Map<Item, Integer> before = world.getServer().computeOnServer(server -> counts(server, id, own));
        world.getServer().runOnServer(server -> plan(server, id, cottage));
        check(world.getServer().computeOnServer(server -> ColonyConstruction.get(server).peek(id).queue().size()) == 1,
                "the cottage is planned");
        context.getInput().resizeWindow(854, 480);
        await(context, world, id, "a cottage half built", 12_000, server -> progress(server, id, cottage) >= 45);
        look(context, world, new Vec3(0.5D, this.y + 4.5D, 24.5D), Vec3.atCenterOf(this.site.offset(3, 2, 3)));
        shot(context, "design_building");
        await(context, world, id, "the cottage", 24_000, server -> standing(server, id, cottage, 1) == 1);
        look(context, world, new Vec3(0.5D, this.y + 4.5D, 24.5D), Vec3.atCenterOf(this.site.offset(3, 3, 3)));
        shot(context, "design_built");
        Map<Item, Integer> after = world.getServer().computeOnServer(server -> counts(server, id, own));
        own.forEach(item -> check(before.get(item) - after.get(item) == bill.get(item),
                item + ": " + before.get(item) + " before, " + after.get(item) + " after, bill " + bill.get(item)));
        check(world.getServer().computeOnServer(server -> same(server, this.house, this.site)),
                "it is the same house, block by block");
        check(world.getServer().computeOnServer(server -> level(server).getBlockEntity(this.site.offset(3, 1, 1))
                instanceof Container chest && chest.isEmpty()), "its chest is empty");

        // From here on the colony starts nothing by itself, and nobody hovers where it builds.
        world.getServer().runOnServer(server -> set(NeroColoniesConfig.MAX_AUTO_STRUCTURES, "0"));
        look(context, world, new Vec3(0.5D, this.y + 24.5D, 24.5D), Vec3.atCenterOf(this.site.offset(3, 3, 3)));

        // Its beds are homes.
        await(context, world, id, "somebody who lives in the cottage", 4000, server -> {
            return Population.colonistsOf(level(server), colony(server, id)).stream().anyMatch(neran -> neran.homePos() != null
                    && neran.homePos().distSqr(this.site.offset(3, 1, 3)) < 20);
        });

        // A broken door costs one door, whichever half went.
        int doors = world.getServer().computeOnServer(server -> stored(server, id, Items.OAK_DOOR));
        world.getServer().runOnServer(server -> level(server).destroyBlock(this.site.offset(ExampleHouse.DOOR), false));
        context.waitTicks(5);
        check(world.getServer().computeOnServer(server -> level(server).getBlockState(
                this.site.offset(ExampleHouse.DOOR).above()).isAir()), "the whole door is gone");
        await(context, world, id, "a new door", 6000, server -> level(server).getBlockState(
                this.site.offset(ExampleHouse.DOOR).above()).is(net.minecraft.world.level.block.Blocks.OAK_DOOR));
        context.waitTicks(100);
        check(world.getServer().computeOnServer(server -> stored(server, id, Items.OAK_DOOR)) == doors - 1,
                "the new door cost one door");

        // The larger house as its second level: what it replaces comes back, what stays costs nothing.
        mark(context, world, this.larger);
        command(context, "nerocolonies designs read");
        command(context, "nerocolonies designs add level 1");
        Design both = designs(world, id).get(0);
        check(both.levels().size() == 2, "the cottage has a second level");
        List<Item> paid = List.of(Items.BRICKS, Items.BOOKSHELF, red_bed(), candle(), Items.SPRUCE_SLAB,
                Items.GLASS_PANE, Items.SPRUCE_STAIRS, Items.OAK_DOOR, Items.CHEST);
        Map<Item, Integer> shell = world.getServer().computeOnServer(server -> DesignCosts.left(
                blueprint(server, both, 2), 0, blueprint(server, both, 1)));
        check(!shell.containsKey(Items.OAK_DOOR) && !shell.containsKey(Items.CHEST)
                && !shell.containsKey(Items.SPRUCE_STAIRS), "what stays costs nothing: " + shell);
        world.getServer().runOnServer(server -> shell.forEach((item, count) -> give(server, id, item, count)));
        Map<Item, Integer> first = world.getServer().computeOnServer(server -> counts(server, id, paid));
        await(context, world, id, "the brick cottage", 24_000, server -> standing(server, id, both, 2) == 1);
        Map<Item, Integer> then = world.getServer().computeOnServer(server -> counts(server, id, paid));
        // The single slab and the three candles under the new ones went back into storage.
        Map<Item, Integer> back = Map.of(Items.SPRUCE_SLAB, 1, candle(), 3);
        paid.forEach(item -> check(first.get(item) - then.get(item) == shell.getOrDefault(item, 0)
                - back.getOrDefault(item, 0), item + ": " + first.get(item) + " before, " + then.get(item)
                + " after, bill " + shell.getOrDefault(item, 0)));
        check(world.getServer().computeOnServer(server -> same(server, this.larger, this.site)),
                "it is the larger house now");
        look(context, world, new Vec3(0.5D, this.y + 4.5D, 24.5D), Vec3.atCenterOf(this.site.offset(3, 3, 3)));
        shot(context, "design_upgraded");

        // Shared as a code and as files; neither says who or where.
        String code = world.getServer().computeOnServer(server -> DesignDesk.code(player(server), colony(server, id),
                both.number(), 2));
        check(code != null && code.startsWith("NP1-"), "a share code of " + (code == null ? 0 : code.length()));
        command(context, "nerocolonies designs save 1");
        Path folder = world.getServer().computeOnServer(server -> server.getWorldPath(LevelResource.ROOT)
                .resolve("nerocolonies/designs"));
        try (java.util.stream.Stream<Path> files = Files.list(folder)) {
            check(files.count() == 2, "a file for each level");
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
        check(DesignDesk.ADDED.equals(world.getServer().computeOnServer(server -> {
            DesignDesk.paste(player(server), colony(server, id), code);
            return DesignDesk.add(player(server), colony(server, id));
        })), "the code is a design again");
        command(context, "nerocolonies designs load Cottage");
        command(context, "nerocolonies designs add home Cottage again");
        check(designs(world, id).size() == 3, "the files are a design again");
        check(designs(world, id).get(2).levels().size() == 2, "with both levels");
        context.getInput().resizeWindow(1920, 1080);
        openBook(context);
        shot(context, "design_book_list");
        page(context, DesignBookScreen.Page.FILES);
        shot(context, "design_book_files");
        context.runOnClient(mc -> mc.player.closeContainer());

        // Taken out of the book while it stands: the building stays a home and nobody can plan it any more.
        command(context, "nerocolonies designs delete 1");
        check(designs(world, id).size() == 2, "the cottage is out of the book");
        check(world.getServer().computeOnServer(server -> standing(server, id, both, 2)) == 1, "and still stands");
        context.waitTicks(400);
        check(world.getServer().computeOnServer(server -> standing(server, id, both, 2)) == 1,
                "it stands after the next survey, too");
        System.out.println(LOG + "all checks passed");
    }

    // ------------------------------------------------------------------------------------------------------------

    private UUID found(MinecraftServer server) {
        ServerLevel level = level(server);
        ServerPlayer player = player(server);
        BlockPos beacon = new BlockPos(0, this.y, 0);
        place(level, player, beacon, NeroColoniesBlocks.COLONY_BEACON.get().defaultBlockState());
        UUID id = ColonyApi.colonyAt(level, beacon).colonyId();
        for (int i = 0; i < 6; i++) {
            place(level, player, new BlockPos(-4 - i, this.y, 0),
                    NeroColoniesBlocks.STORAGE_CRATE.get().defaultBlockState());
        }
        int x = -24;
        for (Blueprint work : ColonyProgress.missingStarterWorks(server, colony(server, id))) {
            raise(level, id, work.id().getPath(), new BlockPos(x, this.y - 1, -24));
            x += 13;
        }
        ColonyBuildings.invalidate(id);
        stand(level, this.house, 1);
        stand(level, this.larger, 2);
        if (level.getBlockEntity(this.house.offset(3, 1, 1)) instanceof Container chest) {
            chest.setItem(0, new ItemStack(Items.DIAMOND, 64));
        }
        give(server, id, Items.BREAD, 1536);
        Population.spawnFounders(level, colony(server, id));
        Population.invalidate(id);
        Population.spawnFounders(level, colony(server, id));
        Population.invalidate(id);
        return id;
    }

    private static void stand(ServerLevel level, BlockPos corner, int storey) {
        ExampleHouse.cells(storey).forEach((cell, state) -> level.setBlock(corner.offset(cell), state,
                Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
    }

    /** Uses the book on two corners and, sneaking, on the door. */
    private void mark(ClientGameTestContext context, TestSingleplayerContext world, BlockPos corner) {
        world.getServer().runOnServer(server -> {
            player(server).getInventory().setItem(0, new ItemStack(NeroColoniesItems.DESIGN_BOOK.get()));
            DesignDesk.clearMarks(player(server));
        });
        context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0));
        BlockPos low = corner.offset(0, 0, 6);
        look(context, world, Vec3.atBottomCenterOf(low.offset(0, 1, 3)), Vec3.atCenterOf(low));
        click(context, low);
        BlockPos high = corner.offset(6, 7, 0);
        look(context, world, Vec3.atBottomCenterOf(high.offset(0, 1, -3)), Vec3.atCenterOf(high));
        world.getServer().runOnServer(server -> DesignDesk.mark(player(server), high)); // thin air: nothing to click
        BlockPos door = corner.offset(ExampleHouse.DOOR);
        look(context, world, Vec3.atBottomCenterOf(door.offset(0, 0, 3)), Vec3.atCenterOf(door));
        context.getInput().holdKey(options -> options.keyShift);
        context.waitTicks(3);
        click(context, door);
        context.getInput().releaseKey(options -> options.keyShift);
        context.waitTicks(3);
    }

    private static void click(ClientGameTestContext context, BlockPos pos) {
        context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.SOUTH, pos, false)));
        context.waitTicks(3);
    }

    private static void openBook(ClientGameTestContext context) {
        context.runOnClient(mc -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND));
        context.waitForScreen(DesignBookScreen.class);
        context.waitTicks(25);
    }

    private static DesignBookScreen book(net.minecraft.client.Minecraft mc) {
        return (DesignBookScreen) mc.gui.screen();
    }

    /** A click at a place of the 1920 x 1080 pictures. */
    private static void click(ClientGameTestContext context, int x, int y) {
        context.getInput().setCursorPos(x, y);
        context.waitTicks(1);
        context.getInput().pressMouse(0);
        context.waitTicks(1);
        context.getInput().setCursorPos(2, 2); // no hover text in the picture
        context.waitTicks(25);
    }

    private static void page(ClientGameTestContext context, DesignBookScreen.Page page) {
        context.runOnClient(mc -> book(mc).turnTo(page));
        context.waitTicks(5);
    }

    /** What the Colony Planner does in a player's hand: pick the building, show it, and confirm. */
    private void plan(MinecraftServer server, UUID id, Design design) {
        List<Blueprint> options = ColonyPlanner.options(server, colony(server, id));
        int place = options.stream().map(Blueprint::id).toList().indexOf(design.id(1));
        if (place < 0) {
            throw new AssertionError(LOG + "the planner does not offer it");
        }
        for (int i = 0; i <= place; i++) {
            ColonyPlanner.cycle(level(server), player(server), false);
        }
        BlockPos spot = this.site.offset(3, -1, 3);
        ColonyPlanner.previewOrConfirm(level(server), player(server), spot);
        ColonyPlanner.previewOrConfirm(level(server), player(server), spot);
    }

    private static List<Design> designs(TestSingleplayerContext world, UUID id) {
        return world.getServer().computeOnServer(server -> ColonyDesigns.get(server).of(id));
    }

    private static Blueprint blueprint(MinecraftServer server, Design design, int level) {
        return ColonyDefinitions.blueprintsForServer(server).get(design.id(level));
    }

    private static int progress(MinecraftServer server, UUID id, Design design) {
        return ColonyConstruction.get(server).peek(id).builds().stream()
                .filter(build -> DesignBlueprints.number(build.active()) == design.number())
                .mapToInt(ColonyConstruction.Plan.Build::progressPercent).findFirst().orElse(0);
    }

    private static long standing(MinecraftServer server, UUID id, Design design, int level) {
        return ColonyConstruction.get(server).peek(id).structures().stream()
                .filter(built -> built.blueprint().equals(design.id(level))).count();
    }

    private static boolean same(MinecraftServer server, BlockPos a, BlockPos b) {
        boolean same = true;
        for (BlockPos cell : BlockPos.betweenClosed(0, 0, 0, ExampleHouse.SIZE - 1, ExampleHouse.HEIGHT - 1,
                ExampleHouse.SIZE - 1)) {
            BlockState here = level(server).getBlockState(a.offset(cell));
            BlockState there = level(server).getBlockState(b.offset(cell));
            if (!here.is(there.getBlock())) {
                System.out.println(LOG + cell.toShortString() + ": " + here + " / " + there);
                same = false;
            }
        }
        return same;
    }

    private static Map<Item, Integer> counts(MinecraftServer server, UUID id, List<Item> items) {
        Map<Item, Integer> out = new HashMap<>();
        items.forEach(item -> out.put(item, stored(server, id, item)));
        return out;
    }

    private static Item red_bed() {
        return BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace("red_bed"));
    }

    private static Item candle() {
        return BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace("candle"));
    }

    /** Only for this run: a colony that works faster than players may set it to. */
    private static void set(ConfigValue<?> value, String to) {
        try {
            Method load = ConfigValue.class.getDeclaredMethod("loadFrom", String.class);
            load.setAccessible(true);
            load.invoke(value, to);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static String told(MinecraftServer server, UUID id) {
        StringBuilder text = new StringBuilder();
        for (ColonistEntity neran : Population.colonistsOf(level(server), colony(server, id))) {
            text.append(neran.professionId()).append(' ').append(neran.status()).append(' ')
                    .append(neran.blockPosition().toShortString()).append(" post ").append(neran.jobStationPos())
                    .append(' ').append(za.co.neroland.nerocolonies.entity.ai.WorkGoal.whyNot(neran, true))
                    .append(" to ").append(neran.workMemory().activeTarget(neran.level().getGameTime()))
                    .append(" home ").append(neran.homePos()).append("; ");
        }
        ColonyConstruction.Plan plan = ColonyConstruction.get(server).peek(id);
        plan.builds().forEach(build -> text.append("| ").append(build.active()).append(' ')
                .append(build.progressPercent()).append("% at ").append(build.origin()).append(" near ")
                .append(level(server).getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                        new net.minecraft.world.phys.AABB(build.origin()).inflate(10.0D, 4.0D, 10.0D)).stream()
                        .map(one -> one.getType().toShortString() + one.position()).toList()).append(' '));
        plan.structures().forEach(built -> text.append("| has ").append(built.blueprint()).append(' '));
        text.append("| repairs ").append(za.co.neroland.nerocolonies.colony.ColonyRepairs.counts(id)).append(' ');
        text.append(za.co.neroland.nerocolonies.colony.ColonyRepairs.shortfalls(id)).append(' ');
        text.append("morale ").append(colony(server, id).morale()).append("| ");
        ColonyStorage.stacks(server, id).forEach(stack -> text.append(stack).append(' '));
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

    private static int stored(MinecraftServer server, UUID id, Item item) {
        return count(ColonyStorage.stacks(server, id), item);
    }

    private static int count(List<ItemStack> stacks, Item item) {
        return stacks.stream().filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    private static void await(ClientGameTestContext context, TestSingleplayerContext world, UUID id, String what,
            int ticks, Predicate<MinecraftServer> until) {
        for (int i = 0; i < ticks; i += 5) {
            if (world.getServer().computeOnServer(until::test)) {
                System.out.println(LOG + what + " after " + i + " ticks");
                return;
            }
            if (i % 200 == 0) {
                System.out.println(LOG + i + ": " + world.getServer().computeOnServer(server -> told(server, id)));
            }
            context.waitTicks(5);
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

    private void shot(ClientGameTestContext context, String name) {
        context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix().withSize(1920, 1080)
                .withDestinationDir(this.out));
    }
}
