package za.co.neroland.nerocolonies.gallery;

import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;

import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyApi;
import za.co.neroland.nerocolonies.colony.ColonyConstruction;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.colony.Population;
import za.co.neroland.nerocolonies.colony.duty.Duties;
import za.co.neroland.nerocolonies.colony.duty.Duty;
import za.co.neroland.nerocolonies.colony.duty.NoticeDuty;
import za.co.neroland.nerocolonies.colony.duty.WatchDuty;
import za.co.neroland.nerocolonies.colony.orders.ColonyOrders;
import za.co.neroland.nerocolonies.colony.trade.Expeditions;
import za.co.neroland.nerocolonies.content.Blueprint;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.registry.NeroColoniesBlocks;
import za.co.neroland.nerolandcore.reputation.ReputationApi;

/**
 * DEV ONLY: every building job (since 1.15.0) with the mods it belongs to in one game: first by the colony alone, then
 * by Nerans of the trades. Run it with
 * {@code ./gradlew :fabric:26.4.1:checkJobs -PjobMods=<folder with their jars>}; the pictures go to
 * {@code build/jobs-check}. Buildings that do not exist yet are stood in for by NeroColonies' own, see
 * {@code fabric/src/gametestJobs}.
 */
@SuppressWarnings("UnstableApiUsage")
public final class JobsClientGameTest implements FabricClientGameTest {

    private static final String LOG = "[jobs-check] ";

    /** Every job's building and where it stands. */
    private static final Map<Duty, String> HOMES = new EnumMap<>(Map.of(Duty.MUSIC, "neronotes:bandstand_1",
            Duty.GAMES, "neroarcade:arcade_hall_1", Duty.CHARTS, "neromaps:survey_office_1", Duty.PATTERNS,
            "nerologistics:sorting_depot_1", Duty.NOTICES, "nerocolonies:needs_board_pavilion", Duty.WATCH,
            "nerocolonies:watchtower", Duty.RELICS, "nerocolonies:observatory", Duty.DELIVERIES,
            "nerocolonies:market_square", Duty.ROBOTS, "nerocolonies:golem_forge", Duty.TROPHIES,
            "nerocolonies:well_plaza"));
    private static final Identifier MINERS = Identifier.parse("nerofactions:miner_union");

    private Path out;
    private int y;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("neroland.jobs.check")) {
            return; // another client game test run of this source set
        }
        this.out = Path.of(System.getProperty("neroland.jobs.outDir"));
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

    private void play(ClientGameTestContext context, TestSingleplayerContext world) {
        world.getServer().runCommand("time set 3000");
        world.getServer().runCommand("gamerule spawn_mobs false");
        world.getServer().runCommand("gamerule advance_time false");
        world.getServer().runOnServer(server -> this.y = level(server).getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0));
        look(context, world, new Vec3(0, this.y + 26, 46), new Vec3(0, this.y, -4));
        context.waitTicks(100);
        UUID id = world.getServer().computeOnServer(this::found);
        context.waitTicks(40);
        check(world.getServer().computeOnServer(server -> Duties.posts(level(server), colony(server, id)).size())
                == Duty.values().length, "every job has its building");

        // Two founders and ten jobs: the colony does them by itself.
        await(context, world, "every job was tried", 2000, server -> HOMES.keySet().stream()
                .allMatch(duty -> Duties.last(id, duty) != null), id);
        report(world, id);
        check(state(world, id, Duty.MUSIC).equals("own_song"), "the band has a song of its own");
        check(state(world, id, Duty.DELIVERIES).equals("no_faction"), "nothing is delivered before the owner chose");
        look(context, world, new Vec3(0, this.y + 26, 46), new Vec3(0, this.y, -4));
        context.waitTicks(100); // no fresh totem effects
        shot(context, "jobs_colony");

        // Everything they need.
        world.getServer().runOnServer(server -> stock(server, id));
        world.getServer().runCommand("nerotrophies award @a minecraft:beaconator");
        world.getServer().runCommand("nerotrophies award @a minecraft:dragonslayer");
        command(context, "nerocolonies jobs embassy choose " + MINERS);
        int standing = world.getServer().computeOnServer(server -> ReputationApi.getReputation(
                player(server).getUUID(), MINERS));
        command(context, "nerocolonies orders make minecraft:bookshelf 2");
        await(context, world, "a chart in storage", 4000, server -> ColonyStorage.stacks(server, id).stream()
                .anyMatch(stack -> ids(stack).equals("neromaps:chart")), id);
        for (int i = 0; i < 30 && world.getServer().computeOnServer(server -> WatchDuty.warnings(id).isEmpty()); i++) {
            world.getServer().runCommand("neroevents start neroevents:core/supply_drop"); // no room is found at times
            context.waitTicks(320);
        }
        await(context, world, "the watch has seen the event", 2000, server -> !WatchDuty.warnings(id).isEmpty(), id);
        await(context, world, "goods for the faction", 9000, server -> ReputationApi.getReputation(
                player(server).getUUID(), MINERS) > standing, id);
        await(context, world, "the owner's trophies are honoured", 9000,
                server -> "honoured".equals(now(server, id, Duty.TROPHIES)), id);
        await(context, world, "bookshelves from a Pattern Card", 9000, server -> ColonyOrders.get(server).peek(id) != null
                && ColonyOrders.get(server).peek(id).goods().stream().anyMatch(stack -> stack.is(Items.BOOKSHELF)), id);
        await(context, world, "a mended golem", 4000, server -> golems(server).stream()
                .anyMatch(golem -> golem.getHealth() > 20.0F), id);
        await(context, world, "a disk is played", 9000, server -> "disk".equals(now(server, id, Duty.MUSIC)), id);
        check(world.getServer().computeOnServer(server -> Duties.morale(id)) > 0, "the jobs lift morale");

        // One notice by hand.
        world.getServer().runOnServer(server -> {
            NoticeDuty.Notice notice = NoticeDuty.notices(level(server), colony(server, id)).get(0);
            ItemStack asked = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM
                    .getValue(notice.job().goods().item().orElse(Identifier.withDefaultNamespace("red_wool"))));
            asked.setCount(notice.job().goods().count());
            player(server).getInventory().clearContent();
            player(server).getInventory().setItem(player(server).getInventory().getSelectedSlot(), asked);
        });
        command(context, "nerocolonies jobs deliver 1");
        check(world.getServer().computeOnServer(server -> NoticeDuty.notices(level(server), colony(server, id)).get(0)
                .done()), "the first notice is done");
        check(world.getServer().computeOnServer(server -> List.of(Items.EMERALD, Items.GOLD_INGOT,
                Items.EXPERIENCE_BOTTLE).stream().anyMatch(item -> player(server).getInventory().countItem(item) > 0)),
                "its reward is in the bag");

        // Nerans of every trade.
        world.getServer().runOnServer(server -> {
            Colony colony = colony(server, id);
            while (Population.colonistsOf(level(server), colony).size() < HOMES.size() + 4) {
                if (Population.spawnFounders(level(server), colony) == 0) {
                    break;
                }
                Population.invalidate(id);
            }
        });
        for (Duty duty : Duty.values()) {
            if (duty != Duty.PATTERNS) {
                worker(context, world, id, duty);
            }
        }
        context.runOnClient(mc -> mc.gui.hud.toggle());
        look(context, world, new Vec3(0, this.y + 26, 46), new Vec3(0, this.y, -4));
        context.waitTicks(700); // the trophy cards go
        context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(false));
        command(context, "nerocolonies jobs");
        context.waitTicks(10);
        shot(context, "jobs_command");
        context.runOnClient(mc -> mc.gui.hud.toggle());

        // A trip for relics: everybody comes home and the building's own finds with them.
        if (world.getServer().computeOnServer(server -> Expeditions.away(server, id)) == 0) {
            command(context, "nerocolonies jobs expedition 2");
        }
        check(world.getServer().computeOnServer(server -> Expeditions.away(server, id)) >= 2, "a party is out");
        context.waitTicks(700); // out of sight
        world.getServer().runOnServer(server -> ((ServerLevelData) server.overworld().getLevelData())
                .setGameTime(server.overworld().getGameTime() + 24_000L));
        await(context, world, "the party is home", 3000, server -> Expeditions.away(server, id) == 0
                && stored(server, id, Items.HEART_OF_THE_SEA) > 0, id);

        // Switched off means off.
        command(context, "nerocolonies jobs switch music off");
        context.waitTicks(110);
        check(state(world, id, Duty.MUSIC).equals("off"), "the band rests when it is switched off");
        report(world, id);
        System.out.println(LOG + "all checks passed");
    }

    /** Makes one Neran do a job, waits until it is at work in the building and takes its picture. */
    private void worker(ClientGameTestContext context, TestSingleplayerContext world, UUID id, Duty duty) {
        UUID who = world.getServer().computeOnServer(server -> {
            List<ColonistEntity> nerans = Population.colonistsOf(level(server), colony(server, id));
            ColonistEntity neran = nerans.stream().filter(one -> duty.trade().equals(one.professionId())).findFirst()
                    .orElseGet(() -> nerans.stream().filter(one -> !one.isChildNeran() && HOMES.keySet().stream()
                            .noneMatch(other -> other.trade().equals(one.professionId()))).findFirst().orElseThrow());
            neran.setProfession(duty.trade());
            return neran.getUUID();
        });
        await(context, world, "at work: " + duty.id(), 3000, server -> {
            ColonistEntity neran = neran(server, who);
            BlockPos centre = Duties.post(level(server), colony(server, id), duty).placed().centre();
            return neran != null && ids(neran.getMainHandItem()).equals(duty.held())
                    && neran.blockPosition().distSqr(centre) < 25.0D;
        }, id);
        Vec3[] view = world.getServer().computeOnServer(server -> view(server, neran(server, who)));
        look(context, world, view[0].subtract(0, 1.62D, 0), view[1]);
        shot(context, "job_" + duty.id());
    }

    /** A camera place near a Neran with nothing in between, and what to look at. */
    private static Vec3[] view(MinecraftServer server, ColonistEntity neran) {
        Vec3 face = neran.position().add(0, 1.1D, 0);
        Vec3 ahead = Vec3.directionFromRotation(0, neran.yBodyRot);
        Vec3 best = face.add(0, 1, 1);
        double most = -1;
        for (int i = 0; i < 24; i++) {
            Vec3 way = Vec3.directionFromRotation(-16.0F, i * 15.0F);
            BlockHitResult hit = level(server).clip(new ClipContext(face, face.add(way.scale(4.6D)),
                    ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, neran));
            double room = hit.getLocation().distanceTo(face);
            double score = room + way.dot(ahead) * 1.2D; // from the front if there is room
            if (score > most) {
                most = score;
                best = face.add(way.scale(Math.max(0.6D, room - 0.4D)));
            }
        }
        return new Vec3[] {best, face};
    }

    // ------------------------------------------------------------------------------------------------------------

    private UUID found(MinecraftServer server) {
        ServerLevel level = level(server);
        ServerPlayer player = player(server);
        BlockPos beacon = new BlockPos(0, this.y, 0);
        place(level, player, beacon, NeroColoniesBlocks.COLONY_BEACON.get().defaultBlockState());
        UUID id = ColonyApi.colonyAt(level, beacon).colonyId();
        for (int i = 0; i < 4; i++) {
            place(level, player, new BlockPos(4 + i, this.y, 4),
                    NeroColoniesBlocks.STORAGE_CRATE.get().defaultBlockState());
        }
        place(level, player, new BlockPos(-5, this.y, 4), NeroColoniesBlocks.PICKUP_COUNTER.get().defaultBlockState());
        row(server, id, 11, List.of("neronotes:bandstand_1", "neroarcade:arcade_hall_1", "neromaps:survey_office_1",
                "nerologistics:sorting_depot_1", "nerocolonies:needs_board_pavilion", "nerocolonies:watchtower"));
        row(server, id, -24, List.of("nerocolonies:observatory", "nerocolonies:market_square",
                "nerocolonies:golem_forge", "nerocolonies:well_plaza"));
        row(server, id, 30, List.of("nerocolonies:longhouse", "nerocolonies:longhouse", "nerocolonies:longhouse"));
        give(server, id, Items.BREAD, 256);
        return id;
    }

    private void row(MinecraftServer server, UUID id, int z, List<String> names) {
        int x = -40;
        for (String name : names) {
            Blueprint blueprint = blueprint(server, name);
            raise(server, id, blueprint, new BlockPos(x, this.y - 1, z));
            x += blueprint.width() + 4;
        }
    }

    private static Blueprint blueprint(MinecraftServer server, String name) {
        Blueprint blueprint = ColonyDefinitions.blueprintsForServer(server).get(Identifier.parse(name));
        if (blueprint == null) {
            throw new AssertionError(LOG + "no blueprint " + name);
        }
        return blueprint;
    }

    private static void stock(MinecraftServer server, UUID id) {
        give(server, id, Items.BREAD, 512);
        give(server, id, Items.PAPER, 64);
        give(server, id, Items.IRON_INGOT, 256);
        give(server, id, Items.OAK_PLANKS, 64);
        give(server, id, Items.BOOK, 16);
        give(server, id, Items.LANTERN, 2);
        String plank = "{id:\"minecraft:oak_planks\",count:1}";
        String book = "{id:\"minecraft:book\",count:1}";
        String planks = plank + "," + plank + "," + plank;
        special(server, id, "{id:\"nerologistics:pattern_card\",count:1,components:{\"nerologistics:crafting_pattern\":"
                + "{grid:[" + planks + "," + book + "," + book + "," + book + "," + planks
                + "],output:{id:\"minecraft:bookshelf\",count:1},crafting:1b}}}");
        special(server, id, "{id:\"neronotes:custom_disk\",count:1,components:{\"neronotes:disk_contents\":"
                + "{title:\"Test\",author:[I;0,0,0,0],anonymous:1b,score:{v:1,tempo:150,tpb:4,loop_start:0,"
                + "loop_end:32,layers:[{voice:\"neronotes:pulse_lead\",notes:[I;0,72,100,2,4,76,100,2,8,79,100,2]}]}}}}");
        BlockPos forge = Duties.post(level(server), colony(server, id), Duty.ROBOTS).placed().centre();
        IronGolem golem = EntityTypes.IRON_GOLEM.create(level(server), EntitySpawnReason.COMMAND);
        golem.snapTo(forge.getX() + 0.5D, forge.getY(), forge.getZ() + 8.5D, 0, 0);
        golem.setHealth(20.0F);
        golem.setNoAi(true);
        level(server).addFreshEntity(golem);
    }

    /** An item of another mod, as a command would write it. */
    private static void special(MinecraftServer server, UUID id, String text) {
        try {
            ItemStack stack = ItemStack.CODEC.parse(server.registryAccess().createSerializationContext(NbtOps.INSTANCE),
                    TagParser.parseCompoundFully(text)).getOrThrow();
            ColonyStorage.insertAnywhere(server, id, stack);
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            throw new AssertionError(LOG + text, e);
        }
    }

    private static String ids(ItemStack stack) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    private static List<IronGolem> golems(MinecraftServer server) {
        return level(server).getEntitiesOfClass(IronGolem.class, new AABB(-60, -64, -60, 60, 320, 60));
    }

    private static ColonistEntity neran(MinecraftServer server, UUID who) {
        return level(server).getEntity(who) instanceof ColonistEntity neran ? neran : null;
    }

    private static String now(MinecraftServer server, UUID id, Duty duty) {
        return Duties.state(level(server), colony(server, id), duty);
    }

    private static String state(TestSingleplayerContext world, UUID id, Duty duty) {
        return world.getServer().computeOnServer(server -> now(server, id, duty));
    }

    private static void report(TestSingleplayerContext world, UUID id) {
        world.getServer().runOnServer(server -> {
            for (Duty duty : Duty.values()) {
                System.out.println(LOG + duty.id() + ": " + now(server, id, duty));
            }
            System.out.println(LOG + "morale " + Duties.morale(id));
        });
    }

    /** Puts a finished building up and files it, as the colony's own Builders would have. */
    private static void raise(MinecraftServer server, UUID id, Blueprint blueprint, BlockPos origin) {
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
            context.waitTicks(5);
        }
        shot(context, "timed_out");
        report(world, id);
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

    private void shot(ClientGameTestContext context, String name) {
        context.getInput().setCursorPos(2, 2); // no hover text in the picture
        context.waitTicks(2);
        context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix().withSize(1920, 1080)
                .withDestinationDir(this.out));
    }
}
