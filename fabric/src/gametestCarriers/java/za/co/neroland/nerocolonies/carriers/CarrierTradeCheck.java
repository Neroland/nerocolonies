package za.co.neroland.nerocolonies.carriers;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.IntStream;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;

import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ServerLevelData;

import za.co.neroland.nerocolonies.block.TradeDockBlock;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyApi;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.colony.Population;
import za.co.neroland.nerocolonies.colony.trade.ColonyTrade;
import za.co.neroland.nerocolonies.colony.trade.Load;
import za.co.neroland.nerocolonies.menu.TradeDockMenu;
import za.co.neroland.nerocolonies.registry.NeroColoniesBlocks;
import za.co.neroland.nerolandcore.freight.Freight;
import za.co.neroland.nerolandcore.freight.FreightPlace;
import za.co.neroland.nerolandcore.freight.FreightQuote;
import za.co.neroland.nerolandcore.freight.FreightState;
import za.co.neroland.nerolandcore.freight.FreightStatus;
import za.co.neroland.nerologistics.rail.FreightTrackBlock;
import za.co.neroland.neroships.block.BerthMarkerBlockEntity;
import za.co.neroland.neroships.block.FittingBlock;
import za.co.neroland.neroships.command.Workboat;
import za.co.neroland.neroships.server.ShipFreight;
import za.co.neroland.neroships.server.ShipPilots;
import za.co.neroland.neroships.server.ShipSailing;
import za.co.neroland.neroships.server.ShipServer;
import za.co.neroland.neroships.ship.ShipRecord;
import za.co.neroland.neroships.ship.berth.BerthPlan;
import za.co.neroland.neroships.ship.berth.Lie;
import za.co.neroland.neroships.ship.hull.Cell;
import za.co.neroland.neroships.ship.motion.Throttle;
import za.co.neroland.neroships.ship.storage.ShipStore;
import za.co.neroland.neroships.ship.transfer.ShipTransfer;
import za.co.neroland.neroships.ship.voyage.Stop;
import za.co.neroland.neroships.ship.voyage.Voyage;
import za.co.neroland.nerospace.route.CargoRocketEntity;
import za.co.neroland.nerospace.route.CargoPadBlockEntity;

/**
 * DEV ONLY: trade between real colonies by every carrier, with NeroLogistics, NeroShips and Nerospace in one game:
 * a caravan, a ship sailed from berth to berth, a Cargo Rocket, a train without and with Freight Track (and the world
 * closed and opened while it is under way), a train whose station is broken, and a rocket to a colony on Luna. Every
 * item is counted at each step: goods are never lost and never doubled.
 *
 * <p>{@code ./gradlew :fabric:26.4.1:checkCarriers -PwithCarriers}; {@code -PcarrierTrips=ship,luna} runs only some of
 * the trips (caravan, ship, rocket, train, broken, luna).
 */
@SuppressWarnings("UnstableApiUsage")
public final class CarrierTradeCheck implements FabricClientGameTest {

    private static final String LOG = "[carrier-check] ";
    private static final Item GOOD = Items.LAPIS_LAZULI; // nothing in a colony uses it, so the count must hold
    private static final int APART = 200;
    private static final int GOODS = 40 * 64;
    /** A full load of a first-level Trade Dock. */
    private static final int LOAD = 4 * 64;
    private static final int LONG = 8_000;

    private static final Identifier CARAVAN = Identifier.parse("nerocolonies:caravan");
    private static final Identifier SHIP = Identifier.parse("neroships:ship");
    private static final Identifier ROCKET = Identifier.parse("nerospace:cargo_rocket");
    private static final Identifier TRAIN = Identifier.parse("nerologistics:train");
    private static final ResourceKey<Level> LUNA =
            ResourceKey.create(Registries.DIMENSION, Identifier.parse("nerospace:luna"));

    private ClientGameTestContext context;
    private TestSingleplayerContext world;
    private int y;
    private int lunaY;
    private int ship;
    private boolean pads;
    /** The sender, the far colony and, once it is founded, the one on Luna. */
    private final List<UUID> ids = new ArrayList<>();
    private int ordered;

    @Override
    public void runTest(ClientGameTestContext test) {
        this.context = test;
        this.world = test.worldBuilder().adjustSettings(settings -> {
            settings.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
            settings.setAllowCommands(true);
        }).create();
        try {
            this.world.getConnection().waitForChunksRender();
            found();
            leg("caravan", this::caravan);
            leg("ship", this::ship);
            leg("rocket", this::rocket);
            leg("train", this::train);
            leg("broken", this::brokenStation);
            leg("luna", this::luna);
            System.out.println(LOG + "all checks passed");
        } finally {
            this.world.close();
        }
    }

    /** Every trip stands on its own, so one that fails can be run alone. */
    private static void leg(String name, Runnable trip) {
        String wanted = System.getProperty("neroland.carriers.trips", "");
        if (wanted.isEmpty() || List.of(wanted.split(",")).contains(name)) {
            System.out.println(LOG + "--- " + name);
            trip.run();
        }
    }

    // --- the trips ----------------------------------------------------------------------------------------------

    private void found() {
        command("time set noon");
        command("gamerule spawn_mobs false");
        run(server -> this.y = server.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0));
        run(server -> {
            keepLoaded(server.overworld(), 0);
            keepLoaded(server.overworld(), APART);
        });
        standAtHome();
        this.context.waitTicks(100);
        run(server -> {
            this.ids.add(found(server, server.overworld(), 0, this.y));
            this.ids.add(found(server, server.overworld(), APART, this.y));
            give(server, home(), GOOD, GOODS);
            give(server, home(), Items.BREAD, 512);
        });
        openLane(this.ids.get(1));
    }

    private void caravan() {
        check(quotes(1).equals(List.of(CARAVAN)), "without stations, berths or pads only the caravan offers a run");
        order();
        await("a load on the caravan", LONG, server -> on(server, CARAVAN));
        delivered();
    }

    /** A canal between the two colonies, a berth at each end and a workboat. */
    private void launch() {
        BlockPos west = new BlockPos(23, this.y + 3, 30);
        BlockPos east = new BlockPos(177, this.y + 3, 30);
        this.ship = ask(server -> {
            ServerLevel level = server.overworld();
            for (BlockPos pos : BlockPos.betweenClosed(west.offset(0, -3, -7), east.offset(0, -1, 7))) {
                boolean wall = pos.getX() == west.getX() || pos.getX() == east.getX()
                        || Math.abs(pos.getZ() - west.getZ()) == 7;
                level.setBlock(pos, (wall ? Blocks.STONE : Blocks.WATER).defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            berth(level, west, Direction.EAST, Lie.STERN_IN);
            berth(level, east, Direction.WEST, Lie.BOW_IN);
            BlockPos boat = new BlockPos(38, this.y + 3, 28);
            Workboat.build(level, boat);
            ServerPlayer player = player(server);
            ShipTransfer.Result launched = ShipTransfer.launch(level, boat.offset(Workboat.HELM),
                    ShipTransfer.StopAt.NONE, player);
            check(launched.ok(), "the workboat is afloat: " + launched.message().getString());
            ShipStore.get(server).setVoyage(launched.shipId(), Voyage.EMPTY.with(stop(west)).with(stop(east)));
            return launched.shipId();
        });
    }

    /** The player sails the workboat from one berth to the other. */
    private void ship() {
        launch();
        check(quotes(1).contains(SHIP), "a ship that calls at both colonies offers a run");
        order();
        await("a load waiting for the ship", LONG, server -> on(server, SHIP));

        teleport("minecraft:overworld", 42.5, this.y + 4.2, 30.5);
        run(server -> ShipPilots.take(player(server), ShipStore.get(server).ship(this.ship).orElseThrow()));
        sail( Throttle.SLOW_ASTERN, 27.5);
        check(ask(server -> ShipFreight.aboard(server, this.ship)) == 1, "the goods came aboard at the near berth");
        sail(Throttle.FULL_AHEAD, 167.5);
        delivered();
    }

    private void pads() {
        standAtHome();
        run(server -> {
            pad(server.overworld(), nearPad());
            pad(server.overworld(), new BlockPos(APART + 30, this.y, -30));
        });
        this.context.waitTicks(40);
        run(server -> standRocket(server.overworld(), nearPad()));
        this.context.waitTicks(10);
        this.pads = true;
    }

    private void rocket() {
        pads();
        check(firstChoice().equals(ROCKET), "a rocket with a known time goes first");
        order();
        await("a load on the rocket", LONG, server -> on(server, ROCKET));
        hurry();
        delivered();
        await("the rocket is home", LONG, server -> rocket(server) != null);
    }

    private void stations() {
        run(server -> {
            station(server.overworld(), nearStation());
            station(server.overworld(), farStation());
        });
        this.context.waitTicks(20);
    }

    private void train() {
        if (this.ship == 0) {
            launch();
        }
        if (!this.pads) {
            pads();
        }
        stations();
        List<Identifier> all = quotes(1);
        check(all.containsAll(List.of(TRAIN, ROCKET, SHIP, CARAVAN)), "all four carriers offer a run");
        // One carrier less at the near end, so the train is the one to go whichever is quicker.
        run(server -> {
            rocket(server).discard();
            clearPad(server.overworld(), nearPad());
            ShipPilots.release(player(server));
            check(ShipServer.moor(server, this.ship).ok(), "the workboat is moored");
        });
        this.context.waitTicks(20);
        check(firstChoice().equals(TRAIN), "the train is the first choice");
        long timed = trainTicks();
        order();
        await("a load on the train without track", LONG, server -> on(server, TRAIN));
        delivered();

        run(server -> {
            BlockState air = Blocks.AIR.defaultBlockState();
            for (int x = nearStation().getX() + 1; x < farStation().getX(); x++) {
                BlockPos pos = new BlockPos(x, this.y, nearStation().getZ());
                server.overworld().setBlockAndUpdate(pos.above(), air);
                server.overworld().setBlockAndUpdate(pos,
                        FreightTrackBlock.shaped(server.overworld(), pos, Direction.EAST));
            }
        });
        this.context.waitTicks(20);
        check(trainTicks() != timed, "the train now goes by the track");
        order();
        await("a load on the train with track", LONG, server -> on(server, TRAIN));
        TestWorldSave save = this.world.getWorldSave();
        this.world.close();
        this.world = save.open();
        this.world.getConnection().waitForChunksRender();
        check(ask(server -> all(server, this.ids)) == GOODS, "a restart keeps every item");
        delivered();
    }

    /** The far station goes while the train is out: the goods come home, and another carrier brings them. */
    private void brokenStation() {
        standAtHome();
        stations();
        order();
        await("a load on the train to a station that goes", LONG, server -> on(server, TRAIN));
        run(server -> server.overworld().setBlockAndUpdate(farStation(), Blocks.AIR.defaultBlockState()));
        await("the goods by caravan instead", LONG, server -> on(server, CARAVAN));
        delivered();
    }

    private void luna() {
        run(server -> keepLoaded(server.getLevel(LUNA), 0));
        this.context.waitTicks(100);
        run(server -> {
            ServerLevel luna = server.getLevel(LUNA);
            int top = luna.getMinY();
            for (BlockPos pos : BlockPos.betweenClosed(-36, 0, -36, 16, 0, 16)) {
                top = Math.max(top, luna.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()));
            }
            this.lunaY = top + 1;
            for (BlockPos pos : BlockPos.betweenClosed(-36, top, -36, 16, top, 16)) {
                luna.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        });
        teleport("nerospace:luna", 8.5, this.lunaY + 1, 11.5);
        this.context.waitTicks(100);
        run(server -> {
            this.ids.add(found(server, server.getLevel(LUNA), 0, this.lunaY));
            pad(server.getLevel(LUNA), new BlockPos(-30, this.lunaY, -30));
            pad(server.overworld(), nearPad());
        });
        standAtHome();
        this.context.waitTicks(40);
        run(server -> standRocket(server.overworld(), nearPad()));
        this.context.waitTicks(10);
        trade("lane close " + name(1));
        openLane(this.ids.get(2));
        this.ordered = 0;
        check(quotes(2).equals(List.of(ROCKET)), "only the rocket reaches Luna");
        order(2);
        await("a load on the way to Luna", LONG, server -> on(server, ROCKET));
        hurry();
        await(LOAD + " at the colony on Luna", LONG, server -> goods(server, this.ids.get(2)) >= LOAD);
        settled(2);
    }

    // --- steps --------------------------------------------------------------------------------------------------

    private void openLane(UUID to) {
        String name = name(this.ids.indexOf(to));
        trade("link " + name);
        trade("lane open " + name);
        check(ask(server -> ColonyTrade.get(server).peek(home()).lanes().stream().anyMatch(l -> l.to().equals(to))),
                "a lane to " + name);
    }

    private void order() {
        order(1);
    }

    /** One full load more at the far end. */
    private void order(int to) {
        this.ordered += LOAD;
        trade("order \"" + name(to) + "\" " + "minecraft:lapis_lazuli " + this.ordered);
    }

    private void delivered() {
        await(this.ordered + " at the far colony", LONG, server -> goods(server, this.ids.get(1)) >= this.ordered);
        settled(1);
    }

    /** Most of a long flight passes at once; the last ten seconds are played. */
    private void hurry() {
        await("the rocket has left", LONG, server -> arrives(server) > 0);
        run(server -> ((ServerLevelData) server.overworld().getLevelData()).setGameTime(
                Math.max(server.overworld().getGameTime(), arrives(server) - 200)));
    }

    private static long arrives(MinecraftServer server) {
        return ColonyTrade.get(server).loads().stream().map(load -> Freight.status(server, load.ticket()))
                .filter(status -> status.state() == FreightState.MOVING).mapToLong(FreightStatus::arrives).max()
                .orElse(0L);
    }

    private void settled(int to) {
        this.context.waitTicks(40);
        check(ask(server -> goods(server, this.ids.get(to))) == this.ordered, "exactly what was ordered arrived");
        check(ask(server -> ColonyTrade.get(server).loads().isEmpty()), "nothing is left on the road");
        check(ask(server -> all(server, this.ids)) == GOODS, "every item is still there");
    }

    private void sail(Throttle throttle, double helmX) {
        run(server -> ShipSailing.weigh(server, this.ship));
        boolean ahead = throttle.fraction() > 0;
        for (int i = 0; i < 4_000; i += 5) {
            counted();
            boolean done = ask(server -> {
                ShipRecord record = ShipStore.get(server).ship(this.ship).orElseThrow();
                if (record.anchored() && !ShipSailing.docking(this.ship)) {
                    return true;
                }
                double left = (helmX - ShipSailing.pose(record).x()) * (ahead ? 1 : -1);
                ShipSailing.setThrottle(server, this.ship, left > 4 ? throttle : Throttle.STOP);
                return false;
            });
            if (done) {
                double at = ask(server -> ShipSailing.pose(ShipStore.get(server).ship(this.ship).orElseThrow()).x());
                check(Math.abs(at - helmX) < 0.01, "the ship lies in her berth after " + i + " ticks, at " + at);
                return;
            }
            this.context.waitTicks(5);
        }
        throw new AssertionError(LOG + "the ship never docked, she is at "
                + ask(server -> ShipSailing.pose(ShipStore.get(server).ship(this.ship).orElseThrow())));
    }

    private void await(String what, int ticks, Predicate<MinecraftServer> until) {
        for (int i = 0; i < ticks; i += 5) {
            counted();
            if (ask(until::test)) {
                System.out.println(LOG + what + " after " + i + " ticks");
                return;
            }
            this.context.waitTicks(5);
        }
        throw new AssertionError(LOG + "timed out: " + what + "; " + ask(this::state));
    }

    private void counted() {
        int now = ask(server -> all(server, this.ids));
        if (now != GOODS) {
            throw new AssertionError(LOG + "goods went from " + GOODS + " to " + now + "; " + ask(this::state));
        }
    }

    private String state(MinecraftServer server) {
        StringBuilder out = new StringBuilder("loads " + ColonyTrade.get(server).loads().stream()
                .map(load -> load.ticket().provider() + " " + load.items() + " "
                        + Freight.status(server, load.ticket()).state()).toList());
        for (UUID id : this.ids) {
            ColonyTrade.Account account = ColonyTrade.get(server).peek(id);
            out.append("; ").append(colony(server, id).name()).append(": stored ").append(goods(server, id));
            if (account != null) {
                out.append(", on the dock ").append(account.waiting()).append(", lanes ")
                        .append(account.lanes().stream().map(lane -> lane.cargoItems()).toList());
            }
        }
        return out.toString();
    }

    /** Whether a load is under way with {@code carrier}. */
    private static boolean on(MinecraftServer server, Identifier carrier) {
        return ColonyTrade.get(server).loads().stream().map(Load::ticket)
                .anyMatch(ticket -> ticket.provider().equals(carrier));
    }

    private long trainTicks() {
        return ask(server -> Freight.quotes(server, place(server, home()), place(server, this.ids.get(1))).stream()
                .filter(quote -> quote.provider().equals(TRAIN)).findFirst().orElseThrow().ticks());
    }

    private List<Identifier> quotes(int to) {
        List<FreightQuote> quotes = ask(server -> Freight.quotes(server, place(server, home()),
                place(server, this.ids.get(to))));
        System.out.println(LOG + "quotes: " + quotes);
        return quotes.stream().map(FreightQuote::provider).toList();
    }

    /** Whoever a lane takes: the first offer that is not the colony's own caravan. */
    private Identifier firstChoice() {
        return quotes(1).stream().filter(id -> !id.equals(CARAVAN)).findFirst().orElse(CARAVAN);
    }

    // --- building -----------------------------------------------------------------------------------------------

    private static UUID found(MinecraftServer server, ServerLevel level, int x, int y) {
        ServerPlayer player = player(server);
        BlockPos beacon = new BlockPos(x, y, 0);
        put(level, player, beacon, NeroColoniesBlocks.COLONY_BEACON.get().defaultBlockState());
        UUID id = ColonyApi.colonyAt(level, beacon).colonyId();
        for (int i = 0; i < 3; i++) {
            put(level, player, new BlockPos(x + 4 + i, y, 4),
                    NeroColoniesBlocks.STORAGE_CRATE.get().defaultBlockState());
        }
        BlockPos dock = new BlockPos(x + 8, y, 8);
        put(level, player, dock, NeroColoniesBlocks.TRADE_DOCK.get().defaultBlockState()
                .setValue(TradeDockBlock.FACING, Direction.SOUTH));
        TradeDockMenu.open(player, dock); // the first look makes it the colony's dock
        player.closeContainer();
        return id;
    }

    private static void put(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
        level.setBlockAndUpdate(pos, state);
        state.getBlock().setPlacedBy(level, pos, state, player, new ItemStack(state.getBlock()));
    }

    private static void keepLoaded(ServerLevel level, int x) {
        for (int cx = (x - 48) >> 4; cx <= (x + 48) >> 4; cx++) {
            for (int cz = -3; cz <= 3; cz++) {
                level.setChunkForced(cx, cz, true);
            }
        }
    }

    private static void give(MinecraftServer server, UUID id, Item item, int count) {
        for (int left = count; left > 0;) {
            ItemStack stack = new ItemStack(item, Math.min(left, item.getDefaultMaxStackSize()));
            left -= stack.getCount();
            ColonyStorage.insertAnywhere(server, id, stack);
        }
    }

    private static void berth(ServerLevel level, BlockPos pos, Direction out, Lie lie) {
        level.setBlock(pos, za.co.neroland.neroships.registry.ModBlocks.block("berth_marker").defaultBlockState()
                .setValue(FittingBlock.FACING, out), Block.UPDATE_CLIENTS);
        ((BerthMarkerBlockEntity) level.getBlockEntity(pos)).setPlan(new BerthPlan(lie, 13, 7, 1));
    }

    private static Stop stop(BlockPos pos) {
        return new Stop("minecraft:overworld", new Cell(pos.getX(), pos.getY(), pos.getZ()), "");
    }

    private static void station(ServerLevel level, BlockPos pos) {
        level.setBlockAndUpdate(pos, za.co.neroland.nerologistics.registry.ModBlocks.TRAIN_STATION.get()
                .defaultBlockState());
    }

    private static void pad(ServerLevel level, BlockPos centre) {
        for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-1, 0, -1), centre.offset(1, 0, 1))) {
            level.setBlockAndUpdate(pos.immutable(), (pos.equals(centre)
                    ? za.co.neroland.nerospace.registry.ModBlocks.CARGO_PAD
                    : za.co.neroland.nerospace.registry.ModBlocks.ROCKET_LAUNCH_PAD).get().defaultBlockState());
        }
    }

    private static void clearPad(ServerLevel level, BlockPos centre) {
        for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-1, 0, -1), centre.offset(1, 0, 1))) {
            level.setBlockAndUpdate(pos.immutable(), Blocks.AIR.defaultBlockState());
        }
    }

    private static void standRocket(ServerLevel level, BlockPos pad) {
        CargoRocketEntity rocket = CargoRocketEntity.standOn(level, pad);
        rocket.addFuel(CargoRocketEntity.FUEL_CAPACITY);
        level.addFreshEntity(rocket);
    }

    private CargoRocketEntity rocket(MinecraftServer server) {
        return ((CargoPadBlockEntity) server.overworld().getBlockEntity(nearPad())).dockedRocket();
    }

    private BlockPos nearPad() {
        return new BlockPos(-30, this.y, -30);
    }

    private BlockPos nearStation() {
        return new BlockPos(40, this.y, -20);
    }

    private BlockPos farStation() {
        return new BlockPos(APART - 40, this.y, -20);
    }

    // --- counting -----------------------------------------------------------------------------------------------

    private UUID home() {
        return this.ids.get(0);
    }

    private String name(int index) {
        return ask(server -> colony(server, this.ids.get(index)).name());
    }

    private static Colony colony(MinecraftServer server, UUID id) {
        return ColonyState.get(server).colony(id);
    }

    private static FreightPlace place(MinecraftServer server, UUID id) {
        Colony colony = colony(server, id);
        return new FreightPlace(colony.dimension(), colony.beaconPos(), colony.claimRadius());
    }

    private static int goods(MinecraftServer server, UUID id) {
        return ColonyStorage.stacks(server, id).stream().filter(s -> s.is(GOOD)).mapToInt(ItemStack::getCount).sum();
    }

    /** The traded goods in every storage, in hands, on docks and on the road. */
    private static int all(MinecraftServer server, List<UUID> ids) {
        int sum = ColonyTrade.get(server).loads().stream().mapToInt(Load::items).sum();
        for (UUID id : ids) {
            sum += goods(server, id);
            ColonyTrade.Account account = ColonyTrade.get(server).peek(id);
            if (account != null) {
                sum += account.waiting() + account.lanes().stream().mapToInt(lane -> lane.cargoItems()).sum();
            }
            Colony colony = colony(server, id);
            sum += Population.colonistsOf(server.getLevel(colony.dimension()), colony).stream()
                    .flatMap(neran -> IntStream.range(0, neran.inventory().getContainerSize())
                            .mapToObj(neran.inventory()::getItem))
                    .filter(s -> s.is(GOOD)).mapToInt(ItemStack::getCount).sum();
        }
        return sum;
    }

    // --- the game -----------------------------------------------------------------------------------------------

    private interface Ask<T> {
        T of(MinecraftServer server);
    }

    private <T> T ask(Ask<T> question) {
        return this.world.getServer().computeOnServer(question::of);
    }

    private void run(java.util.function.Consumer<MinecraftServer> step) {
        this.world.getServer().runOnServer(step::accept);
    }

    private void command(String command) {
        this.world.getServer().runCommand(command);
    }

    /** A trade command typed by the player, who stands in the sender's colony. */
    private void trade(String command) {
        this.context.runOnClient(mc -> mc.player.connection.sendCommand("nerocolonies trade " + command));
        this.context.waitTicks(5);
    }

    private void standAtHome() {
        teleport("minecraft:overworld", 8.5, this.y + 1, 11.5);
    }

    private void teleport(String dimension, double x, double height, double z) {
        command(String.format(Locale.ROOT, "execute in %s run tp @a %.2f %.2f %.2f 0 0", dimension, x, height, z));
        this.context.waitTicks(20);
    }

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().get(0);
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(LOG + "failed: " + what);
        }
        System.out.println(LOG + "ok: " + what);
    }
}
