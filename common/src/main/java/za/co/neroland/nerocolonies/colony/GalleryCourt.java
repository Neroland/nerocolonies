package za.co.neroland.nerocolonies.colony;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.block.BeaconLight;
import za.co.neroland.nerocolonies.block.ColonyBeaconBlock;
import za.co.neroland.nerocolonies.block.MineDeskBlock;
import za.co.neroland.nerocolonies.block.OrderBoardBlock;
import za.co.neroland.nerocolonies.block.PickupCounterBlock;
import za.co.neroland.nerocolonies.block.ReceptionDeskBlock;
import za.co.neroland.nerocolonies.block.SchoolBoardBlock;
import za.co.neroland.nerocolonies.block.TradeDockBlock;
import za.co.neroland.nerocolonies.block.TramStopBlock;
import za.co.neroland.nerocolonies.block.TramTrackBlock;
import za.co.neroland.nerocolonies.colony.GalleryKit.Site;
import za.co.neroland.nerocolonies.colony.GalleryKit.Tally;
import za.co.neroland.nerocolonies.colony.designs.ExampleHouse;
import za.co.neroland.nerocolonies.colony.machines.MachineRules;
import za.co.neroland.nerocolonies.colony.streets.StreetRules;
import za.co.neroland.nerocolonies.colony.streets.StreetWork;
import za.co.neroland.nerocolonies.colony.streets.TrackShape;
import za.co.neroland.nerocolonies.colony.streets.TramRules;
import za.co.neroland.nerocolonies.colony.mine.MineExhibit;
import za.co.neroland.nerocolonies.colony.school.SchoolExhibit;
import za.co.neroland.nerocolonies.colony.visitors.InnExhibit;
import za.co.neroland.nerocolonies.colony.walls.WallExhibit;
import za.co.neroland.nerocolonies.colony.walls.WallGrade;
import za.co.neroland.nerocolonies.content.Blueprint;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.content.ProfessionDefinition;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.TramEntity;
import za.co.neroland.nerocolonies.entity.ai.profession.WorkGeometry;
import za.co.neroland.nerocolonies.registry.NeroColoniesBlocks;

/**
 * The court at the middle of the gallery: the beacon and the three colony blocks, a stall for every
 * trade, the AI course and the guard demo.
 *
 * <p>Everything here sits at a <b>fixed offset from the beacon</b>, which is what lets
 * {@code gallery release} find the pen and the kennel gate again after a restart with nothing saved
 * but the sandbox colony itself. Only the two building copies (a guard post and a kennel) vary in
 * size, and they are placed so that growing them only ever pushes outwards.
 *
 * <h2>What each part shows</h2>
 *
 * <ul>
 *   <li><b>Trade stalls</b> — one Neran per profession, holding its tool, standing at a small work
 *       area its behaviour acts on: ripe wheat for the farmer, trunks for the forester, a wounded
 *       patient for the medic, a wounded guardian wolf for the beastkeeper, a half-built site for
 *       the builder (which is also where the hauler carries to, from the beacon), a pond for the
 *       fisher, a penned sheep for the rancher, a short path for the lamplighter.</li>
 *   <li><b>Door house</b> — a Neran's home is inside and its workbench outside, so it has to use
 *       the door at dawn and at dusk.</li>
 *   <li><b>Maze</b> — the workbench at the end is glassed in. The Neran walks the maze, cannot get
 *       there, and works down the recovery ladder to "no path" instead of pushing at the glass.</li>
 *   <li><b>Claim edge</b> — a Neran held just outside the claim, which walks back in when released.</li>
 *   <li><b>Guard demo</b> — hostile mobs sealed in a glass pen with their AI off, a guard post and a
 *       guard, a kennel yard with guardian wolves. Releasing opens the pen and the yard.</li>
 *   <li><b>Work sites and paths</b> — along the south of the court ({@link GalleryWorks}): a level-3
 *       quarry (fenced, lit, a gap by the stair, its pit dug a few layers into a stone mound that stands
 *       on the floor), a level-3 field (tilled, watered, sown, fenced and lit), a level-3 animal pen
 *       (whole ring, closed gate, lights, a few animals of the penned kinds inside) and two strips of
 *       path, trodden and paved, and a lit path with a Lamplighter's lights beside it. They are placed as
 *       they look, not run: the sandbox keeps no work-site or path records.</li>
 * </ul>
 */
final class GalleryCourt {

    // --- trade stalls -------------------------------------------------------------

    private static final int PER_ROW = 6;
    private static final int STALL = 9;
    private static final int PITCH = 11;

    /** Distance from the centre to the first row's front line. */
    private static final int ROW_FRONT = 9;
    private static final int COL_START = -32;

    /** A bound on stalls, so a datapack with a hundred trades cannot grow the court without limit. */
    static final int MAX_TRADES = 36;

    private static final int HALF_WIDTH = 34;

    /** The behaviours with a stall of their own; anything else gets the plain "stands at its post" one. */
    private static final Set<String> KINDS = Set.of("farmer", "forester", "miner", "builder", "hauler", "cook",
            "toolsmith", "guard", "beastkeeper", "researcher", "quartermaster", "medic", "fisher", "rancher",
            "miller", "mason", "lamplighter", "porter", "engineer", "scout", "lookout", "clerk",
            "cartographer", "musician", "envoy", "curator", "host", "mechanic");

    // --- trade road ---------------------------------------------------------------

    /** The road west of the beacon, where a caravan and an expedition party stand. */
    private static final int BEACONS_X = -3;
    private static final int BEACONS_Z = -5;
    private static final int ROAD_WEST = -18;
    private static final int ROAD_EAST = -4;
    private static final int ROAD_Z = 0;
    private static final int CARAVAN_X = -14;
    private static final int PARTY_X = -6;
    private static final float EASTWARD = -90.0F;

    // --- AI course ----------------------------------------------------------------

    private static final int HOUSE_X = -32;
    private static final int HOUSE_Z = 9;
    private static final int HOUSE = 7;

    private static final int MAZE_X = -22;
    private static final int MAZE_Z = 9;

    /** '#' wall, 'G' glass, 'S' start (and home), 'T' the workbench nobody can reach. */
    private static final String[] MAZE = {
        "#########",
        "#S......#",
        "#######.#",
        "#.......#",
        "#.#######",
        "#.......#",
        "#.GGGGG.#",
        "#.G...G.#",
        "#.G.T.G.#",
        "#.G...G.#",
        "#.GGGGG.#",
        "#.......#",
        "#########",
    };

    /** Half-width of the strip that sticks out past the claim edge, and how far it sticks out. */
    static final int STRIP_HALF = 3;
    static final int STRIP_OUT = 8;

    // --- guard demo ---------------------------------------------------------------

    static final int PEN_X = 4;
    static final int PEN_Z = 9;
    static final int PEN = 7;
    static final int PEN_HEIGHT = 3;

    private static final int GUARD_X = 13;
    private static final int GUARD_Z = 12;
    private static final int GUARD_POST_Z = 9;

    private static final int YARD_X = 4;
    private static final int YARD_Z = 19;
    private static final int KENNEL_X = 6;
    private static final int KENNEL_Z = 21;

    /** The kennel yard's gate, which {@code gallery release} opens. */
    static final int GATE_X = 5;
    static final int GATE_Z = YARD_Z;

    private GalleryCourt() {
    }

    // --- sizing -------------------------------------------------------------------

    /** The professions that get a stall, in stall order. */
    static List<ProfessionDefinition> trades(MinecraftServer server) {
        List<ProfessionDefinition> sorted = new ArrayList<>(ColonyDefinitions.professionsForServer(server).values());
        sorted.sort(Comparator.comparingInt(ProfessionDefinition::priority)
                .thenComparing(trade -> trade.id().toString()));
        if (sorted.size() > MAX_TRADES) {
            sorted = new ArrayList<>(sorted.subList(0, MAX_TRADES));
        }
        // The hauler walks between the beacon and the building site, and the builder's stall is that
        // site, so those two take the middle of the first row, nearest the beacon and each other.
        ProfessionDefinition hauler = first(sorted, "hauler");
        ProfessionDefinition builder = first(sorted, "builder");
        sorted.remove(hauler);
        sorted.remove(builder);
        if (hauler != null) {
            sorted.add(Math.min(2, sorted.size()), hauler);
        }
        if (builder != null) {
            sorted.add(Math.min(3, sorted.size()), builder);
        }
        return sorted;
    }

    @Nullable
    private static ProfessionDefinition first(List<ProfessionDefinition> trades, String kind) {
        for (ProfessionDefinition trade : trades) {
            if (kind.equals(kind(trade))) {
                return trade;
            }
        }
        return null;
    }

    /** The stall a trade gets, from its behaviour id. */
    private static String kind(ProfessionDefinition trade) {
        // The trades of 2.0.0 share one behaviour, so their stalls go by the trade's own name.
        Identifier behaviour = "duty".equals(trade.behaviour().getPath()) ? trade.id() : trade.behaviour();
        return NeroColoniesCommon.MOD_ID.equals(behaviour.getNamespace()) && KINDS.contains(behaviour.getPath())
                ? behaviour.getPath() : "default";
    }

    /** The smallest blueprint carrying a role, or null if none does. */
    @Nullable
    static Blueprint smallest(Map<Identifier, Blueprint> blueprints, String role) {
        Blueprint best = null;
        for (Blueprint blueprint : blueprints.values()) {
            if (blueprint.hasGrid() && blueprint.hasRole(role) && (best == null || smaller(blueprint, best))) {
                best = blueprint;
            }
        }
        return best;
    }

    /** The smallest blueprint that fits a stall's back corner, for the builder's half-built site. */
    @Nullable
    private static Blueprint smallSite(Map<Identifier, Blueprint> blueprints) {
        Blueprint best = null;
        for (Blueprint blueprint : blueprints.values()) {
            if (blueprint.hasGrid() && blueprint.width() <= 5 && blueprint.depth() <= 5
                    && (best == null || GalleryLayout.ORDER.compare(blueprint, best) < 0)) {
                best = blueprint;
            }
        }
        return best;
    }

    private static boolean smaller(Blueprint a, Blueprint b) {
        int areaA = a.width() * a.depth();
        int areaB = b.width() * b.depth();
        return areaA != areaB ? areaA < areaB : a.id().toString().compareTo(b.id().toString()) < 0;
    }

    private static int guardPostX(@Nullable Blueprint kennel) {
        int yardEast = kennel == null ? YARD_X : KENNEL_X + kennel.width() + 1;
        return Math.max(16, yardEast + 3);
    }

    /** How much room the court needs for this many trades and these two building copies. */
    static GalleryLayout.Court extent(int trades, @Nullable Blueprint guardPost, @Nullable Blueprint kennel) {
        int rows = Math.max(1, (Math.min(trades, MAX_TRADES) + PER_ROW - 1) / PER_ROW);
        int north = ROW_FRONT + PITCH * rows;
        int east = guardPostX(kennel) + (guardPost == null ? 0 : guardPost.width()) + 2;
        int south = MAZE_Z + MAZE.length + 2;
        if (guardPost != null) {
            south = Math.max(south, GUARD_POST_Z + guardPost.depth() + 2);
        }
        if (kennel != null) {
            south = Math.max(south, KENNEL_Z + kennel.depth() + 4);
        }
        // The work-site and path exhibits run along the south of everything else.
        south = GalleryWorks.south(south);
        east = Math.max(east, GalleryWorks.east() + 2);
        return new GalleryLayout.Court(Math.max(HALF_WIDTH, east), north, south);
    }

    // --- building -----------------------------------------------------------------

    /** Builds the whole court. {@code radius} is the claim radius, for the strip at the claim edge. */
    static void build(Site site, Tally tally, GalleryLayout.Court court, int radius) {
        MinecraftServer server = site.level().getServer();
        Map<Identifier, Blueprint> blueprints = ColonyDefinitions.blueprintsForServer(server);

        for (int dx = -court.halfWidth(); dx <= court.halfWidth(); dx++) {
            for (int dz = -court.north(); dz <= court.south(); dz++) {
                pave(site, dx, dz, "minecraft:polished_andesite");
            }
        }

        colonyBlocks(site, tally);
        tradeRoad(site, tally);
        List<ProfessionDefinition> trades = trades(server);
        for (int i = 0; i < trades.size(); i++) {
            stall(site, tally, trades.get(i), i, blueprints);
        }
        doorHouse(site, tally);
        maze(site, tally);
        claimEdge(site, tally, radius);
        guardDemo(site, tally, blueprints);
        works(site, tally, GalleryWorks.northOfRow(court.south()));
    }

    /** Re-surfaces one floor cell, leaving the light grid alone. */
    private static void pave(Site site, int dx, int dz, String text) {
        if (ColonyGallery.lit(dx, dz)) {
            return;
        }
        BlockState state = GalleryKit.state(text);
        if (!state.isAir()) {
            site.level().setBlock(site.at(dx, -1, dz), state, GalleryKit.QUIET);
        }
    }

    private static Component lines(Component... parts) {
        return GalleryKit.lines(parts);
    }

    private static Component heading(String key) {
        return GalleryKit.heading(key);
    }

    /** A heading from {@code key} over the explanation at {@code key.text}. */
    private static Component titled(String key) {
        return lines(heading(key), Component.translatable(key + ".text"));
    }

    // --- the beacon and the four colony blocks -------------------------------------

    private static void colonyBlocks(Site site, Tally tally) {
        GalleryKit.label(site, tally, 0, 3.6D, 0, lines(
                Component.translatable("gallery.nerocolonies.title").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD),
                Component.translatable("gallery.nerocolonies.title.text")), 2.0F);

        beacons(site, tally);
        block(site, tally, 3, NeroColoniesBlocks.GRATITUDE_CACHE.get(), "gallery.nerocolonies.demo.cache");
        block(site, tally, 5, NeroColoniesBlocks.NEEDS_BOARD.get(), "gallery.nerocolonies.demo.needs_board");
        block(site, tally, 7, NeroColoniesBlocks.PLANNING_TABLE.get(), "gallery.nerocolonies.demo.planning_table");
        block(site, tally, 9, NeroColoniesBlocks.TRADE_DOCK.get(), "gallery.nerocolonies.demo.trade_dock");
        block(site, tally, 11, NeroColoniesBlocks.ORDER_BOARD.get().defaultBlockState()
                .setValue(OrderBoardBlock.FACING, Direction.SOUTH), "gallery.nerocolonies.demo.order_board");
        block(site, tally, 13, NeroColoniesBlocks.PICKUP_COUNTER.get().defaultBlockState()
                .setValue(PickupCounterBlock.FACING, Direction.SOUTH), "gallery.nerocolonies.demo.pickup_counter");
        GalleryKit.fillCounter(site.level(), site.at(13, 0, -2));
        block(site, tally, 15, NeroColoniesBlocks.MINE_DESK.get().defaultBlockState()
                .setValue(MineDeskBlock.FACING, Direction.SOUTH), "gallery.nerocolonies.demo.mine_desk");
        block(site, tally, 17, NeroColoniesBlocks.SCHOOL_BOARD.get().defaultBlockState()
                .setValue(SchoolBoardBlock.FACING, Direction.SOUTH), "gallery.nerocolonies.demo.school_board");
        block(site, tally, 19, NeroColoniesBlocks.RECEPTION_DESK.get().defaultBlockState()
                .setValue(ReceptionDeskBlock.FACING, Direction.SOUTH), "gallery.nerocolonies.demo.reception_desk");
    }

    /** How a beacon looks at every stage, and with each of its lights (2.0.0). They belong to no colony. */
    private static void beacons(Site site, Tally tally) {
        BlockState beacon = NeroColoniesBlocks.COLONY_BEACON.get().defaultBlockState();
        for (ColonyStage stage : ColonyStage.values()) {
            int dx = BEACONS_X - 2 * stage.ordinal();
            GalleryKit.place(site, tally, dx, 0, BEACONS_Z, beacon.setValue(ColonyBeaconBlock.STAGE, stage.ordinal()));
            GalleryKit.label(site, tally, dx, 2.5D, BEACONS_Z, lines(Component.translatable("stage.nerocolonies." + stage.key())
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)), 0.7F);
        }
        for (BeaconLight light : new BeaconLight[] {BeaconLight.HELP, BeaconLight.ALARM}) {
            int dx = BEACONS_X - 2 * (ColonyStage.values().length - 1 + light.ordinal());
            GalleryKit.place(site, tally, dx, 0, BEACONS_Z, beacon.setValue(ColonyBeaconBlock.STAGE, 2)
                    .setValue(ColonyBeaconBlock.LIGHT, light));
            GalleryKit.label(site, tally, dx, 2.5D, BEACONS_Z, lines(
                    Component.translatable("gallery.nerocolonies.demo.beacon_" + light.getSerializedName())), 0.7F);
        }
    }

    /**
     * Trade on show (1.10.0): a full Trade Dock beside a trodden road, with a caravan leaving on it and an
     * expedition party ahead. They are pictures standing still; the sandbox colony never trades.
     */
    private static void tradeRoad(Site site, Tally tally) {
        BlockState road = Blocks.DIRT_PATH.defaultBlockState();
        for (int dx = ROAD_WEST; dx <= ROAD_EAST; dx++) {
            for (int dz = ROAD_Z; dz <= ROAD_Z + 1; dz++) {
                GalleryKit.put(site, tally, dx, -1, dz, road);
            }
        }
        GalleryKit.place(site, tally, CARAVAN_X, 0, ROAD_Z - 3, NeroColoniesBlocks.TRADE_DOCK.get().defaultBlockState()
                .setValue(TradeDockBlock.FACING, Direction.SOUTH).setValue(TradeDockBlock.LOAD, 3));
        GalleryKit.travellers(site, CARAVAN_X, ROAD_Z, EASTWARD, false, 2, 3);
        GalleryKit.travellers(site, PARTY_X, ROAD_Z, EASTWARD, true, 3, 0);
        GalleryKit.label(site, tally, CARAVAN_X, 3.2D, ROAD_Z, titled("gallery.nerocolonies.demo.caravan"), 0.8F);
        GalleryKit.label(site, tally, PARTY_X - 1, 3.2D, ROAD_Z, titled("gallery.nerocolonies.demo.expedition"), 0.8F);
    }

    private static void block(Site site, Tally tally, int dx, Block block, String textKey) {
        block(site, tally, dx, block.defaultBlockState(), textKey);
    }

    private static void block(Site site, Tally tally, int dx, BlockState state, String textKey) {
        GalleryKit.place(site, tally, dx, 0, -2, state);
        GalleryKit.label(site, tally, dx, 1.6D, -2, lines(
                Component.translatable(state.getBlock().getDescriptionId()).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                Component.translatable(textKey)), 0.7F);
    }

    // --- trade stalls -------------------------------------------------------------

    private static void stall(Site site, Tally tally, ProfessionDefinition trade, int index,
            Map<Identifier, Blueprint> blueprints) {
        int x0 = COL_START + PITCH * (index % PER_ROW);
        int front = -(ROW_FRONT + PITCH * (index / PER_ROW));
        int z0 = front - (STALL - 1);
        for (int sx = 0; sx < STALL; sx++) {
            for (int sz = 0; sz < STALL; sz++) {
                pave(site, x0 + sx, z0 + sz, "minecraft:stone_bricks");
            }
        }

        String kind = kind(trade);
        BlockPos station = site.at(x0 + 4, 0, z0 + 6);
        Identifier job = trade.id();
        switch (kind) {
            case "farmer" -> {
                for (int sx = 2; sx <= 6; sx++) {
                    for (int sz = 1; sz <= 3; sz++) {
                        GalleryKit.put(site, tally, x0 + sx, -1, z0 + sz, "minecraft:farmland[moisture=7]");
                        GalleryKit.put(site, tally, x0 + sx, 0, z0 + sz, "minecraft:wheat[age=7]");
                    }
                }
            }
            case "forester" -> {
                trunk(site, tally, x0 + 2, z0 + 1);
                trunk(site, tally, x0 + 4, z0 + 2);
                trunk(site, tally, x0 + 6, z0 + 1);
            }
            case "miner" -> {
                String[] face = {"stone", "coal_ore", "stone", "iron_ore", "cobblestone"};
                for (int i = 0; i < face.length; i++) {
                    GalleryKit.put(site, tally, x0 + 2 + i, 0, z0, "minecraft:" + face[i]);
                    GalleryKit.put(site, tally, x0 + 2 + i, 1, z0, "minecraft:" + face[face.length - 1 - i]);
                }
            }
            case "builder" -> {
                BlockPos access = buildingSite(site, tally, blueprints, x0 + 2, z0);
                if (access != null) {
                    station = access;
                    job = Construction.BUILDER_JOB;
                }
            }
            case "hauler" -> dress(site, tally, x0, z0, "chest", "barrel", "chest");
            case "cook" -> dress(site, tally, x0, z0, "smoker", "barrel", "cauldron");
            case "toolsmith" -> dress(site, tally, x0, z0, "anvil", "smithing_table", "barrel");
            case "researcher" -> {
                dress(site, tally, x0, z0, "bookshelf", "lectern", "bookshelf");
                GalleryKit.put(site, tally, x0 + 3, 1, z0 + 1, "minecraft:bookshelf");
                GalleryKit.put(site, tally, x0 + 5, 1, z0 + 1, "minecraft:bookshelf");
            }
            case "quartermaster" -> {
                dress(site, tally, x0, z0, "barrel", "barrel", "barrel");
                GalleryKit.put(site, tally, x0 + 4, 1, z0 + 1, "minecraft:barrel");
            }
            case "medic" -> {
                dress(site, tally, x0, z0, "hay_block", "hay_block", "hay_block");
                ColonistEntity patient = GalleryKit.neran(site, tally, x0 + 4, z0 + 3, null);
                if (patient != null) {
                    patient.setHomePos(site.at(x0 + 4, 0, z0 + 3));
                    patient.setHealth(Math.max(1.0F, patient.getMaxHealth() * 0.3F));
                }
            }
            case "guard" -> {
                GalleryKit.put(site, tally, x0 + 4, 0, z0 + 1, "minecraft:hay_block");
                GalleryKit.put(site, tally, x0 + 4, 1, z0 + 1, "minecraft:hay_block");
            }
            case "beastkeeper" -> woundedWolf(site, tally, x0 + 4, z0 + 1);
            case "fisher" -> {
                // A pond of nine source cells set into the floor, with the Neran's shore in front of it.
                for (int sx = 3; sx <= 5; sx++) {
                    for (int sz = 1; sz <= 3; sz++) {
                        GalleryKit.put(site, tally, x0 + sx, -1, z0 + sz, "minecraft:water");
                    }
                }
                GalleryKit.put(site, tally, x0 + 2, 0, z0 + 1, "minecraft:barrel");
                station = site.at(x0 + 4, 0, z0 + 5);
            }
            case "rancher" -> {
                GalleryKit.put(site, tally, x0 + 1, 0, z0 + 1, "minecraft:hay_block");
                GalleryKit.put(site, tally, x0 + 7, 0, z0 + 1, "minecraft:cauldron");
                woolSheep(site, tally, x0 + 4, z0 + 2);
            }
            case "miller" -> dress(site, tally, x0, z0, "hay_block", "grindstone[face=floor,facing=south]",
                    "composter");
            case "mason" -> dress(site, tally, x0, z0, "cobblestone", "stonecutter", "stone_bricks");
            case "lamplighter" -> {
                for (int sx = 1; sx <= 7; sx++) {
                    GalleryKit.put(site, tally, x0 + sx, -1, z0 + 3, "minecraft:dirt_path");
                }
                GalleryKit.put(site, tally, x0 + 4, 0, z0 + 2, "minecraft:spruce_fence");
                GalleryKit.put(site, tally, x0 + 4, 1, z0 + 2, "minecraft:lantern[hanging=false]");
                GalleryKit.put(site, tally, x0 + 1, 0, z0 + 2, "minecraft:torch");
            }
            case "porter" -> dress(site, tally, x0, z0, "barrel", "hay_block", "barrel");
            // Two machines with a Machine Tag over them (2.0.0), one well and one waiting.
            case "engineer" -> {
                dress(site, tally, x0, z0, "furnace[facing=south,lit=true]", "barrel", "smoker[facing=south]");
                GalleryKit.machineTag(site, x0 + 3, 0, z0 + 1, MachineRules.Light.GREEN);
                GalleryKit.machineTag(site, x0 + 5, 0, z0 + 1, MachineRules.Light.AMBER);
            }
            case "scout" -> dress(site, tally, x0, z0, "chest", "lantern[hanging=false]", "barrel");
            case "lookout" -> dress(site, tally, x0, z0, "lightning_rod", "bell", "campfire");
            case "clerk" -> dress(site, tally, x0, z0, "bookshelf", "lectern", "barrel");
            case "cartographer" -> dress(site, tally, x0, z0, "bookshelf", "cartography_table", "barrel");
            case "musician" -> dress(site, tally, x0, z0, "note_block", "jukebox", "note_block");
            case "envoy" -> dress(site, tally, x0, z0, "white_banner", "barrel", "light_blue_banner");
            case "curator" -> dress(site, tally, x0, z0, "quartz_pillar", "gold_block", "quartz_pillar");
            case "host" -> dress(site, tally, x0, z0, "target", "redstone_lamp[lit=true]", "target");
            case "mechanic" -> dress(site, tally, x0, z0, "anvil", "iron_block", "blast_furnace[facing=south]");
            default -> GalleryKit.put(site, tally, x0 + 4, 0, z0 + 1, "minecraft:crafting_table");
        }

        ColonistEntity neran = GalleryKit.neran(site, tally, x0 + 4, z0 + 6, trade);
        if (neran != null) {
            // The same two fields Professions.assign sets: where the trade is worked, and which trade.
            neran.setJobStationPos(station);
            neran.setJobId(job);
            neran.setHomePos(station);
        }
        GalleryKit.label(site, tally, x0 + 4, 3.0D, front, lines(
                heading(trade.nameKey()),
                Component.translatable("gallery.nerocolonies.behaviour." + kind)), 1.0F);
    }

    /** Three plain blocks along the back of a stall. */
    private static void dress(Site site, Tally tally, int x0, int z0, String left, String middle, String right) {
        GalleryKit.put(site, tally, x0 + 3, 0, z0 + 1, "minecraft:" + left);
        GalleryKit.put(site, tally, x0 + 4, 0, z0 + 1, "minecraft:" + middle);
        GalleryKit.put(site, tally, x0 + 5, 0, z0 + 1, "minecraft:" + right);
    }

    /** A trunk on a square of soil, so a felled tree can be replanted. */
    private static void trunk(Site site, Tally tally, int dx, int dz) {
        GalleryKit.put(site, tally, dx, -1, dz, "minecraft:dirt");
        for (int dy = 0; dy < 4; dy++) {
            GalleryKit.put(site, tally, dx, dy, dz, "minecraft:oak_log");
        }
    }

    /** A guardian wolf at a quarter health in a one-block pen, for the beastkeeper to tend. */
    private static void woundedWolf(Site site, Tally tally, int dx, int dz) {
        List<BlockPos> ring = new ArrayList<>();
        for (int ox = -1; ox <= 1; ox++) {
            for (int oz = -1; oz <= 1; oz++) {
                if (ox != 0 || oz != 0) {
                    ring.add(new BlockPos(dx + ox, 0, dz + oz));
                }
            }
        }
        GalleryKit.connected(site, tally, ring, "minecraft:oak_fence");
        Wolf wolf = GalleryKit.mob(site, GalleryKit.wolfType(), dx, dz);
        if (wolf != null) {
            wolf.addTag(ColonyDefence.GUARDIAN_TAG + site.colonyId());
            wolf.setTame(true, false); // ownerless and tame, exactly as a kennel's wolves are
            wolf.setHealth(Math.max(1.0F, wolf.getMaxHealth() / 4.0F));
        }
    }

    /** A grown sheep in a one-block pen, for the rancher to shear. */
    private static void woolSheep(Site site, Tally tally, int dx, int dz) {
        List<BlockPos> ring = new ArrayList<>();
        for (int ox = -1; ox <= 1; ox++) {
            for (int oz = -1; oz <= 1; oz++) {
                if (ox != 0 || oz != 0) {
                    ring.add(new BlockPos(dx + ox, 0, dz + oz));
                }
            }
        }
        GalleryKit.connected(site, tally, ring, "minecraft:oak_fence");
        GalleryKit.animal(site, "sheep", dx, dz);
    }

    /**
     * Starts a small blueprint as the sandbox colony's active build and lays its first two fifths,
     * so the builder has a site to stand at and the hauler somewhere to carry to. Nothing ever
     * finishes it: the sandbox colony does not run colony cycles.
     *
     * @return the site's access spot, or null if no blueprint is small enough or one is already begun
     */
    @Nullable
    private static BlockPos buildingSite(Site site, Tally tally, Map<Identifier, Blueprint> blueprints, int dx,
            int dz) {
        MinecraftServer server = site.level().getServer();
        Colony colony = site.colony();
        Blueprint blueprint = smallSite(blueprints);
        ColonyConstruction.Plan plan = ColonyConstruction.get(server).plan(site.colonyId());
        if (colony == null || blueprint == null || plan.active() != null) {
            return null;
        }
        BlockPos origin = site.at(dx, 0, dz);
        List<BlockPos> order = blueprint.buildOrder();
        int laid = order.size() * 2 / 5;
        for (int i = 0; i < laid; i++) {
            BlockPos cell = order.get(i);
            BlockState state = blueprint.stateAt(cell.getX(), cell.getY(), cell.getZ(), Rotation.NONE);
            if (state != null && site.level().setBlock(origin.offset(cell), state, Block.UPDATE_ALL)) {
                tally.blocks++;
            }
        }
        plan.begin(blueprint.id(), null, origin, Rotation.NONE, order.size(), null);
        plan.advanceCursor(laid);
        ColonyConstruction.get(server).touch();
        return Construction.accessSpot(site.level(), colony, origin, blueprint, Rotation.NONE);
    }

    // --- AI course ----------------------------------------------------------------

    private static void doorHouse(Site site, Tally tally) {
        for (int ox = 0; ox < HOUSE; ox++) {
            for (int oz = 0; oz < HOUSE; oz++) {
                boolean wall = ox == 0 || oz == 0 || ox == HOUSE - 1 || oz == HOUSE - 1;
                if (wall) {
                    for (int dy = 0; dy < 3; dy++) {
                        GalleryKit.put(site, tally, HOUSE_X + ox, dy, HOUSE_Z + oz, "minecraft:oak_planks");
                    }
                }
                GalleryKit.put(site, tally, HOUSE_X + ox, 3, HOUSE_Z + oz, "minecraft:oak_planks");
            }
        }
        int mid = HOUSE / 2;
        int doorX = HOUSE_X + mid;
        int doorZ = HOUSE_Z + HOUSE - 1;
        GalleryKit.put(site, tally, doorX, 0, doorZ,
                "minecraft:oak_door[facing=south,half=lower,hinge=left,open=false]");
        GalleryKit.put(site, tally, doorX, 1, doorZ,
                "minecraft:oak_door[facing=south,half=upper,hinge=left,open=false]");
        GalleryKit.put(site, tally, HOUSE_X, 1, HOUSE_Z + mid, "minecraft:glass");
        GalleryKit.put(site, tally, HOUSE_X + HOUSE - 1, 1, HOUSE_Z + mid, "minecraft:glass");
        GalleryKit.put(site, tally, doorX, 1, HOUSE_Z, "minecraft:glass");
        GalleryKit.put(site, tally, HOUSE_X + 1, 0, HOUSE_Z + 1, "minecraft:lantern[hanging=false]");

        int benchZ = doorZ + 5;
        GalleryKit.put(site, tally, doorX, 0, benchZ, "minecraft:crafting_table");
        ColonistEntity neran = GalleryKit.neran(site, tally, doorX, HOUSE_Z + mid, null);
        if (neran != null) {
            neran.setHomePos(site.at(doorX, 0, HOUSE_Z + mid));
            neran.setJobStationPos(site.at(doorX, 0, benchZ));
        }
        GalleryKit.label(site, tally, doorX, 3.4D, doorZ + 1, titled("gallery.nerocolonies.demo.door"), 1.0F);
    }

    private static void maze(Site site, Tally tally) {
        int startX = 0;
        int startZ = 0;
        int benchX = 0;
        int benchZ = 0;
        for (int oz = 0; oz < MAZE.length; oz++) {
            String row = MAZE[oz];
            for (int ox = 0; ox < row.length(); ox++) {
                int dx = MAZE_X + ox;
                int dz = MAZE_Z + oz;
                switch (row.charAt(ox)) {
                    case '#' -> {
                        GalleryKit.put(site, tally, dx, 0, dz, "minecraft:stone_bricks");
                        GalleryKit.put(site, tally, dx, 1, dz, "minecraft:stone_bricks");
                    }
                    case 'G' -> {
                        GalleryKit.put(site, tally, dx, 0, dz, "minecraft:glass");
                        GalleryKit.put(site, tally, dx, 1, dz, "minecraft:glass");
                    }
                    case 'T' -> {
                        GalleryKit.put(site, tally, dx, 0, dz, "minecraft:crafting_table");
                        benchX = dx;
                        benchZ = dz;
                    }
                    case 'S' -> {
                        startX = dx;
                        startZ = dz;
                    }
                    default -> {
                        // open floor
                    }
                }
            }
        }
        ColonistEntity neran = GalleryKit.neran(site, tally, startX, startZ, null);
        if (neran != null) {
            neran.setHomePos(site.at(startX, 0, startZ));
            neran.setJobStationPos(site.at(benchX, 0, benchZ));
        }
        GalleryKit.label(site, tally, MAZE_X + MAZE[0].length() / 2, 3.4D, MAZE_Z - 1,
                titled("gallery.nerocolonies.demo.maze"), 1.0F);
    }

    /**
     * A strip of floor sticking out past the claim's south edge, with a Neran held on it. Released,
     * it walks back inside before doing anything else, then settles at its home just inside the edge.
     */
    private static void claimEdge(Site site, Tally tally, int radius) {
        for (int dx = -STRIP_HALF; dx <= STRIP_HALF; dx++) {
            for (int dz = radius + 1; dz <= radius + STRIP_OUT; dz++) {
                BlockState state = GalleryKit.state("minecraft:stone_bricks");
                if (!state.isAir() && site.level().setBlock(site.at(dx, -1, dz), state, GalleryKit.QUIET)) {
                    tally.blocks++;
                }
            }
        }
        ColonistEntity runner = GalleryKit.neran(site, tally, 0, radius + STRIP_OUT - 3, null);
        if (runner != null) {
            runner.setHomePos(site.at(0, 0, radius - 2));
            hold(runner, GalleryKit.TAG_RUNNER);
        }
        GalleryKit.label(site, tally, 0, 3.4D, radius - 1, titled("gallery.nerocolonies.demo.claim"), 1.0F);
        // A signpost in the court, because the edge is a long walk from it.
        BlockPos centre = site.centre();
        GalleryKit.label(site, tally, -8, 2.6D, 12, lines(
                heading("gallery.nerocolonies.demo.claim"),
                Component.translatable("gallery.nerocolonies.demo.claim.sign",
                        centre.getX(), centre.getZ() + radius)), 1.0F);
    }

    private static void hold(Mob mob, String group) {
        mob.setNoAi(true);
        mob.addTag(GalleryKit.TAG_HELD);
        mob.addTag(group);
    }

    // --- guard demo ---------------------------------------------------------------

    private static void guardDemo(Site site, Tally tally, Map<Identifier, Blueprint> blueprints) {
        // The pen: glass all round and a solid roof, so nothing inside can be reached, or burn.
        for (int ox = 0; ox < PEN; ox++) {
            for (int oz = 0; oz < PEN; oz++) {
                boolean wall = ox == 0 || oz == 0 || ox == PEN - 1 || oz == PEN - 1;
                if (wall) {
                    for (int dy = 0; dy < PEN_HEIGHT; dy++) {
                        GalleryKit.put(site, tally, PEN_X + ox, dy, PEN_Z + oz, "minecraft:glass");
                    }
                }
                GalleryKit.put(site, tally, PEN_X + ox, PEN_HEIGHT, PEN_Z + oz, "minecraft:smooth_stone");
            }
        }
        penned(GalleryKit.mob(site, GalleryKit.zombieType(), PEN_X + 2, PEN_Z + 2));
        penned(GalleryKit.mob(site, GalleryKit.huskType(), PEN_X + 4, PEN_Z + 2));
        penned(GalleryKit.mob(site, GalleryKit.huskType(), PEN_X + 3, PEN_Z + 4));
        GalleryKit.label(site, tally, PEN_X + PEN / 2, 4.6D, PEN_Z - 1, titled("gallery.nerocolonies.demo.pen"), 1.0F);

        Blueprint kennel = smallest(blueprints, ColonyBuildings.ROLE_KENNEL);
        Blueprint guardPost = smallest(blueprints, ColonyBuildings.ROLE_GUARD);
        if (guardPost != null) {
            ColonyGallery.erect(site, tally, guardPost, site.at(guardPostX(kennel), 0, GUARD_POST_Z), Rotation.NONE);
        }
        ProfessionDefinition guard = ColonyDefinitions.professionsForServer(site.level().getServer())
                .get(ColonistEntity.GUARD);
        ColonistEntity neran = GalleryKit.neran(site, tally, GUARD_X, GUARD_Z, guard);
        if (neran != null) {
            BlockPos post = site.at(GUARD_X, 0, GUARD_Z);
            neran.setJobStationPos(post);
            neran.setJobId(guard == null ? null : guard.id());
            neran.setHomePos(post);
        }
        GalleryKit.label(site, tally, GUARD_X, 3.0D, GUARD_Z - 3, titled("gallery.nerocolonies.demo.guard"), 1.0F);

        if (kennel != null) {
            kennelYard(site, tally, kennel);
        }
    }

    private static void penned(@Nullable Mob mob) {
        if (mob != null) {
            hold(mob, GalleryKit.TAG_PEN);
        }
    }

    /** The kennel copy inside a fenced yard, so its wolves are still there when the pen opens. */
    private static void kennelYard(Site site, Tally tally, Blueprint kennel) {
        int east = KENNEL_X + kennel.width() + 1;
        int south = KENNEL_Z + kennel.depth() + 2;
        List<BlockPos> fence = new ArrayList<>();
        for (int dx = YARD_X; dx <= east; dx++) {
            for (int dz = YARD_Z; dz <= south; dz++) {
                boolean ring = dx == YARD_X || dx == east || dz == YARD_Z || dz == south;
                if (ring && !(dx == GATE_X && dz == GATE_Z)) {
                    fence.add(new BlockPos(dx, 0, dz));
                }
            }
        }
        GalleryKit.put(site, tally, GATE_X, 0, GATE_Z, "minecraft:oak_fence_gate[facing=north,open=false]");
        GalleryKit.connected(site, tally, fence, "minecraft:oak_fence");
        ColonyGallery.erect(site, tally, kennel, site.at(KENNEL_X, 0, KENNEL_Z), Rotation.NONE);
        GalleryKit.label(site, tally, GATE_X + 2, 3.0D, GATE_Z - 1, titled("gallery.nerocolonies.demo.kennel"), 1.0F);
    }

    // --- work sites and paths -------------------------------------------------------

    /** The work-site and path exhibits, in one row whose north edge is {@code z0}. */
    private static void works(Site site, Tally tally, int z0) {
        quarryExhibit(site, tally, GalleryWorks.quarryX(), z0);
        fieldExhibit(site, tally, GalleryWorks.fieldX(), z0);
        penExhibit(site, tally, GalleryWorks.penX(), z0);
        pathExhibit(site, tally, GalleryWorks.troddenX(), z0, Blocks.DIRT_PATH.defaultBlockState(),
                "gallery.nerocolonies.demo.path_trodden");
        Block paved = PathWork.pavedBlock(site.level().getServer(), site.colonyId());
        pathExhibit(site, tally, GalleryWorks.pavedX(), z0, paved.defaultBlockState(),
                "gallery.nerocolonies.demo.path_paved");
        litPathExhibit(site, tally, GalleryWorks.litX(), z0);
        repairsExhibit(site, tally, z0);
        designsExhibit(site, tally, GalleryWorks.designZ(z0));
        streetExhibit(site, tally, GalleryWorks.streetX(), GalleryWorks.designZ(z0) + 1);
        mineExhibit(site, tally, GalleryWorks.lastRowZ(z0));
        schoolExhibit(site, tally, GalleryWorks.lastRowZ(z0));
        innExhibit(site, tally, GalleryWorks.lastRowZ(z0));
        wallExhibit(site, tally, GalleryWorks.wallZ(z0));
    }

    /**
     * A street with its kerbs, lamps and a sign, a bridge and a tram line (2.0.0), five cells deep. The tram stands
     * at its stop and a Porter stands by with a handcart; nothing here drives, and the line is no colony's.
     */
    private static void streetExhibit(Site site, Tally tally, int x0, int z0) {
        int bank = x0 + GalleryWorks.STREET_BANK;
        int far = bank + GalleryWorks.STREET_WATER;
        for (int dx = x0; dx < x0 + GalleryWorks.STREET_LENGTH; dx++) {
            boolean water = dx >= bank && dx < far;
            for (int oz = 0; oz < 5; oz++) {
                boolean side = oz == 0 || oz == 4;
                GalleryKit.put(site, tally, dx, -1, z0 + oz,
                        water ? "minecraft:water" : side ? "minecraft:stone_bricks" : "minecraft:cobblestone");
                if (water && !side && oz != 2) {
                    GalleryKit.put(site, tally, dx, 0, z0 + oz, "minecraft:spruce_planks");
                }
            }
            boolean foot = dx == bank - 1 || dx == far;
            if (foot) {
                String stairs = "minecraft:cobblestone_stairs[facing=" + (dx < bank ? "east" : "west") + "]";
                GalleryKit.put(site, tally, dx, 0, z0 + 1, stairs);
                GalleryKit.put(site, tally, dx, 0, z0 + 3, stairs);
            }
            TrackShape shape = !foot ? TrackShape.EAST_WEST : dx < bank ? TrackShape.UP_EAST : TrackShape.UP_WEST;
            GalleryKit.put(site, tally, dx, foot || water ? 0 : -1, z0 + 2, NeroColoniesBlocks.TRAM_TRACK.get()
                    .defaultBlockState().setValue(TramTrackBlock.SHAPE, shape));
        }
        List<BlockPos> rails = new ArrayList<>();
        for (int dx = bank; dx < far; dx++) {
            rails.add(new BlockPos(dx, 1, z0 + 1));
            rails.add(new BlockPos(dx, 1, z0 + 3));
        }
        GalleryKit.connected(site, tally, rails, "minecraft:spruce_fence");
        for (int dx = x0 + 3; dx < bank - 1; dx += StreetRules.LAMP_SPACING) {
            GalleryKit.put(site, tally, dx, 0, z0, "minecraft:cobblestone_wall");
            GalleryKit.put(site, tally, dx, 1, z0, "minecraft:spruce_fence");
            GalleryKit.put(site, tally, dx, 2, z0, "minecraft:lantern");
        }
        int sign = x0 + 5;
        GalleryKit.place(site, tally, sign, 0, z0 + 4, GalleryKit.state("minecraft:spruce_sign[rotation=0]"));
        if (site.level().getBlockEntity(site.at(sign, 0, z0 + 4))
                instanceof net.minecraft.world.level.block.entity.SignBlockEntity board) {
            StreetWork.letter(board, true, Component.translatable("blueprint.nerocolonies.haulers_depot"), "\u2190");
        }
        int stop = x0 + 20;
        GalleryKit.place(site, tally, stop, 0, z0 + 4, NeroColoniesBlocks.TRAM_STOP.get().defaultBlockState()
                .setValue(TramStopBlock.FACING, Direction.NORTH));
        TramEntity tram = TramEntity.create(site.level());
        BlockPos spot = site.at(stop, 0, z0 + 2);
        tram.drive(new TramRules.Place(spot.getX() + 0.5D, spot.getY(), spot.getZ() + 0.5D, -90.0F, 0.0F));
        tram.standStill();
        tram.addTag(GalleryKit.TAG);
        site.level().addFreshEntity(tram);
        ColonistEntity porter = GalleryKit.neran(site, tally, x0 + 10, z0 + 3, ColonyDefinitions.professionsForServer(
                site.level().getServer()).get(Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "porter")));
        if (porter != null) {
            porter.setHandcart(true);
            porter.setNoAi(true);
        }
        GalleryKit.label(site, tally, x0 + 6, 3.4D, z0 + 2, titled("gallery.nerocolonies.demo.street"), 0.8F);
        GalleryKit.label(site, tally, stop, 4.4D, z0 + 2, titled("gallery.nerocolonies.demo.tram"), 0.8F);
        GalleryKit.label(site, tally, bank + 2, 3.8D, z0 + 2, titled("gallery.nerocolonies.demo.bridge"), 0.8F);
    }

    /** The Deep Mine (2.0.0): its headframe with the lift, a supported tunnel and a loaded cart. Nothing is dug. */
    private static void mineExhibit(Site site, Tally tally, int z0) {
        int x = GalleryWorks.mineX();
        int z = z0 + GalleryWorks.DESIGN_SIZE / 2;
        BlockPos floor = site.at(x, -1, z);
        java.util.function.BiConsumer<BlockPos, BlockState> put = (pos, state) -> GalleryKit.put(site, tally,
                x + pos.getX() - floor.getX(), pos.getY() - floor.getY() - 1, z + pos.getZ() - floor.getZ(), state);
        net.minecraft.world.entity.Entity lift = MineExhibit.headframe(site.level(), floor, false, put);
        MineExhibit.tunnel(floor, put);
        net.minecraft.world.entity.Entity cart = MineExhibit.cart(site.level(), floor.east(MineExhibit.TUNNEL - 3));
        for (net.minecraft.world.entity.Entity entity : java.util.List.of(lift, cart)) {
            entity.addTag(GalleryKit.TAG);
            site.level().addFreshEntity(entity);
        }
        GalleryKit.label(site, tally, x, 6.4D, z + MineExhibit.REACH, titled("gallery.nerocolonies.demo.mine"), 0.8F);
        GalleryKit.label(site, tally, x + MineExhibit.TUNNEL - 3, 4.0D, z,
                titled("gallery.nerocolonies.demo.mine_tunnel"), 0.8F);
    }

    /** A lesson (2.0.0): a teacher, two children and a grown-up pupil, standing and sitting still. */
    private static void schoolExhibit(Site site, Tally tally, int z0) {
        int x = GalleryWorks.schoolX();
        SchoolExhibit.Place place = new SchoolExhibit.Place(site.at(x, -1, z0), Direction.NORTH);
        BlockPos middle = site.at(0, 0, 0);
        SchoolExhibit.room(place, (pos, state) -> GalleryKit.put(site, tally, pos.getX() - middle.getX(),
                pos.getY() - middle.getY(), pos.getZ() - middle.getZ(), state));
        ColonistEntity teacher = GalleryKit.neran(site, tally, x + 3, z0 + 2, ColonyDefinitions.professionsForServer(
                site.level().getServer()).get(Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "teacher")));
        if (teacher != null) {
            SchoolExhibit.teach(teacher, place);
        }
        for (int i = 0; i < 3; i++) {
            ColonistEntity pupil = GalleryKit.neran(site, tally, x + 1, z0 + 3, null);
            if (pupil != null) {
                if (i < 2) {
                    pupil.makeChild(site.level().getGameTime());
                }
                SchoolExhibit.seat(pupil, place.seats().get(i));
            }
        }
        GalleryKit.label(site, tally, x + SchoolExhibit.WIDTH / 2, 4.6D, z0 + 1,
                titled("gallery.nerocolonies.demo.school"), 0.8F);
    }

    /** An Inn's hall (2.0.0): an Innkeeper behind the desk and one visitor of each kind, standing still. */
    private static void innExhibit(Site site, Tally tally, int z0) {
        int x = GalleryWorks.innX();
        InnExhibit.Place place = new InnExhibit.Place(site.at(x, -1, z0), Direction.NORTH);
        BlockPos middle = site.at(0, 0, 0);
        InnExhibit.room(place, (pos, state) -> GalleryKit.put(site, tally, pos.getX() - middle.getX(),
                pos.getY() - middle.getY(), pos.getZ() - middle.getZ(), state));
        ColonistEntity innkeeper = GalleryKit.neran(site, tally, x + 3, z0 + 1, ColonyDefinitions.professionsForServer(
                site.level().getServer()).get(Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID,
                        "innkeeper")));
        if (innkeeper != null) {
            InnExhibit.host(innkeeper, place);
        }
        for (net.minecraft.world.entity.Entity guest : InnExhibit.guests(site.level(), place)) {
            guest.addTag(GalleryKit.TAG);
            site.level().addFreshEntity(guest);
        }
        GalleryKit.label(site, tally, x + InnExhibit.WIDTH / 2, 4.6D, z0 + 1,
                titled("gallery.nerocolonies.demo.inn"), 0.8F);
    }

    /** Walls of wood, stone and alloy (2.0.0), each with two towers and a gate, a Guard on watch and an alarm bell. */
    private static void wallExhibit(Site site, Tally tally, int z0) {
        for (WallGrade grade : WallGrade.values()) {
            int x0 = GalleryWorks.wallX(grade.ordinal());
            BlockPos corner = site.at(x0, 0, z0);
            WallExhibit.build(site.level().getServer(), site.colonyId(), corner, grade, grade == WallGrade.ALLOY,
                    (pos, state) -> GalleryKit.put(site, tally, x0 + pos.getX() - corner.getX(),
                            pos.getY() - corner.getY(), z0 + pos.getZ() - corner.getZ(), state));
            GalleryKit.label(site, tally, x0 + WallExhibit.LENGTH / 2, 6.0D, z0 + 1,
                    titled("gallery.nerocolonies.demo.wall_" + grade.id()), 0.8F);
        }
        int x = GalleryWorks.wallX(1) + 5;
        GalleryKit.put(site, tally, x, 0, z0, NeroColoniesBlocks.ALARM_BELL.get().defaultBlockState());
        GalleryKit.label(site, tally, x, 2.4D, z0, titled("gallery.nerocolonies.demo.alarm_bell"), 0.7F);
        BlockPos corner = site.at(GalleryWorks.wallX(1), 0, z0);
        ColonistEntity guard = GalleryKit.neran(site, tally, 0, z0 - 1, ColonyDefinitions.professionsForServer(
                site.level().getServer()).get(Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "guard")));
        if (guard != null) {
            BlockPos post = WallExhibit.tower(corner);
            guard.teleportTo(post.getX() + 0.5D, post.getY(), post.getZ() + 0.5D);
        }
    }

    /** A player's own design (2.0.0): a house as its level I, and the one a colony turns it into. */
    private static void designsExhibit(Site site, Tally tally, int z0) {
        for (int level = 1; level <= 2; level++) {
            int x0 = GalleryWorks.designX(level);
            ExampleHouse.cells(level).forEach((cell, state) -> GalleryKit.put(site, tally, x0 + cell.getX(),
                    cell.getY(), z0 + cell.getZ(), state));
            GalleryKit.label(site, tally, x0 + ExampleHouse.DOOR.getX(), ExampleHouse.HEIGHT + 1.0D,
                    z0 + ExampleHouse.DOOR.getZ(), titled("gallery.nerocolonies.demo.design_" + level), 0.8F);
        }
    }

    /**
     * Repairs (1.0.0): a stone-brick wall as built, and beside it the same wall with cells missing, the
     * damage a colony's survey queues and its Builders and Masons put back from storage. No Neran works it:
     * the gallery's sandbox colony never surveys or repairs.
     */
    private static void repairsExhibit(Site site, Tally tally, int z0) {
        int z = z0 + GalleryWorks.repairZ();
        java.util.Set<Long> missing = new java.util.HashSet<>();
        for (int[] cell : GalleryWorks.damagedCells()) {
            missing.add(((long) cell[0] << 32) | (cell[1] & 0xFFFFFFFFL));
        }
        for (int ox = 0; ox < GalleryWorks.REPAIR_WALL; ox++) {
            for (int dy = 0; dy < GalleryWorks.REPAIR_HEIGHT; dy++) {
                GalleryKit.put(site, tally, GalleryWorks.wholeX() + ox, dy, z, "minecraft:stone_bricks");
                if (!missing.contains(((long) ox << 32) | (dy & 0xFFFFFFFFL))) {
                    GalleryKit.put(site, tally, GalleryWorks.damagedX() + ox, dy, z, "minecraft:stone_bricks");
                }
            }
        }
        int middle = (GalleryWorks.wholeX() + GalleryWorks.damagedX() + GalleryWorks.REPAIR_WALL) / 2;
        GalleryKit.label(site, tally, middle, GalleryWorks.REPAIR_HEIGHT + 1.0D, z,
                titled("gallery.nerocolonies.demo.repairs"), 0.8F);
    }

    /**
     * A trodden path with a Lamplighter's lights on its east side, spaced as {@link PathLights} spaces them:
     * a fence post with a lantern on it, beside the path and never on it.
     */
    private static void litPathExhibit(Site site, Tally tally, int x0, int z0) {
        for (int ox = 0; ox < GalleryWorks.PATH_WIDTH; ox++) {
            for (int oz = 0; oz < GalleryWorks.PATH_LENGTH; oz++) {
                GalleryKit.put(site, tally, x0 + ox, -1, z0 + oz, "minecraft:dirt_path");
            }
        }
        for (int oz : GalleryWorks.lampRows()) {
            GalleryKit.put(site, tally, GalleryWorks.lampX(), 0, z0 + oz, WorkSiteWork.FENCE.toString());
            GalleryKit.put(site, tally, GalleryWorks.lampX(), 1, z0 + oz, "minecraft:lantern[hanging=false]");
        }
        GalleryKit.label(site, tally, x0 + GalleryWorks.PATH_WIDTH / 2, 2.6D, z0 + GalleryWorks.PATH_LENGTH / 2,
                titled("gallery.nerocolonies.demo.path_lit"), 0.8F);
    }

    /**
     * A level-3 quarry: a stone mound standing on the floor (so the ground under the floor is never dug,
     * and {@code gallery clear} takes it all away), its pit dug {@value GalleryWorks#PIT_LAYERS} layers
     * deep with the stair rim a Miner leaves, the fence ring on top with its gap by the stair, and the
     * four corner lights.
     */
    private static void quarryExhibit(Site site, Tally tally, int x0, int z0) {
        String kind = WorkSites.QUARRY;
        int reserve = GalleryWorks.reserve(kind);
        int side = WorkSites.side(kind, WorkSites.MAX_LEVEL);
        int inset = GalleryWorks.inset(kind);
        int top = GalleryWorks.MOUND - 1;
        String[] ores = {"minecraft:coal_ore", "minecraft:iron_ore", "minecraft:copper_ore"};
        for (int ox = 0; ox < reserve; ox++) {
            for (int oz = 0; oz < reserve; oz++) {
                for (int dy = 0; dy <= top; dy++) {
                    boolean ore = (ox * 7 + oz * 3 + dy * 5) % 11 == 0;
                    GalleryKit.put(site, tally, x0 + ox, dy, z0 + oz,
                            ore ? ores[(ox + oz + dy) % ores.length] : "minecraft:stone");
                }
            }
        }
        int ax = x0 + inset;
        int az = z0 + inset;
        for (int dx = 0; dx < side; dx++) {
            for (int dz = 0; dz < side; dz++) {
                int dug = Math.min(GalleryWorks.PIT_LAYERS,
                        WorkGeometry.digDepth(dx, dz, side, WorkSites.QUARRY_DEPTH));
                for (int layer = 0; layer < dug; layer++) {
                    site.level().setBlock(site.at(ax + dx, top - layer, az + dz), Blocks.AIR.defaultBlockState(),
                            GalleryKit.QUIET);
                }
            }
        }
        int[] gap = WorkSites.quarryGate(-ax, -az); // the court's centre stands in for the building
        ring(site, tally, ax, az, side, top + 1, gap, null);
        GalleryKit.label(site, tally, ax + side / 2, top + 4.0D, az + side / 2,
                titled("gallery.nerocolonies.demo.quarry"), 1.0F);
    }

    /** A level-3 field as FieldWork lays it: tilled soil, water in the middle, crops, the ring and lights. */
    private static void fieldExhibit(Site site, Tally tally, int x0, int z0) {
        String kind = WorkSites.FIELD;
        int side = WorkSites.side(kind, WorkSites.MAX_LEVEL);
        int inset = GalleryWorks.inset(kind);
        int ax = x0 + inset;
        int az = z0 + inset;
        int middle = side / 2;
        String[] crops = {"minecraft:wheat[age=7]", "minecraft:carrots[age=7]", "minecraft:potatoes[age=7]",
                "minecraft:beetroots[age=3]", "minecraft:wheat[age=4]"};
        for (int dx = 0; dx < side; dx++) {
            for (int dz = 0; dz < side; dz++) {
                if (dx == middle && dz == middle) {
                    GalleryKit.put(site, tally, ax + dx, -1, az + dz, "minecraft:water");
                    continue;
                }
                GalleryKit.put(site, tally, ax + dx, -1, az + dz, "minecraft:farmland[moisture=7]");
                GalleryKit.put(site, tally, ax + dx, 0, az + dz, crops[(dz / 3) % crops.length]);
            }
        }
        int[] gap = WorkSites.fieldGate(side, -ax, -az);
        ring(site, tally, ax, az, side, 0, gap, null);
        GalleryKit.label(site, tally, ax + middle, 3.4D, az + middle, titled("gallery.nerocolonies.demo.field"), 1.0F);
    }

    /** A level-3 animal pen: the whole ring with its closed gate, the lights, and a few penned animals. */
    private static void penExhibit(Site site, Tally tally, int x0, int z0) {
        String kind = WorkSites.PEN;
        int side = WorkSites.side(kind, WorkSites.MAX_LEVEL);
        int inset = GalleryWorks.inset(kind);
        int ax = x0 + inset;
        int az = z0 + inset;
        for (int dx = 0; dx < side; dx++) {
            for (int dz = 0; dz < side; dz++) {
                pave(site, ax + dx, az + dz, "minecraft:grass_block");
            }
        }
        int[] gate = WorkSites.fieldGate(side, -ax, -az);
        ring(site, tally, ax, az, side, 0, gate, WorkSiteWork.closedGate(Blocks.SPRUCE_FENCE_GATE, side, gate));
        String[] herd = {"cow", "cow", "sheep", "sheep", "pig", "chicken", "chicken"};
        for (int i = 0; i < herd.length; i++) {
            GalleryKit.animal(site, herd[i], ax + 2 + (i * 3) % (side - 4), az + 2 + (i * 2) % (side - 4));
        }
        GalleryKit.label(site, tally, ax + side / 2, 3.4D, az + side / 2,
                titled("gallery.nerocolonies.demo.animal_pen"), 1.0F);
    }

    /** A strip of path in the floor. A paved path keeps the floor's lights, as paving keeps lit cells. */
    private static void pathExhibit(Site site, Tally tally, int x0, int z0, BlockState state, String key) {
        boolean keepLights = !state.is(Blocks.DIRT_PATH);
        for (int ox = 0; ox < GalleryWorks.PATH_WIDTH; ox++) {
            for (int oz = 0; oz < GalleryWorks.PATH_LENGTH; oz++) {
                if (keepLights && ColonyGallery.lit(x0 + ox, z0 + oz)) {
                    continue;
                }
                GalleryKit.put(site, tally, x0 + ox, -1, z0 + oz, state);
            }
        }
        GalleryKit.label(site, tally, x0 + GalleryWorks.PATH_WIDTH / 2, 2.6D, z0 + GalleryWorks.PATH_LENGTH / 2,
                titled(key), 0.8F);
    }

    /**
     * A site's fence ring around an active area at {@code (ax, az)}, posts at height {@code dy}, with its
     * way-in cell {@code way} (relative to the area's corner) left open, or holding {@code gate}; and a
     * lantern on each corner post.
     */
    private static void ring(Site site, Tally tally, int ax, int az, int side, int dy, int[] way,
            @Nullable BlockState gate) {
        List<BlockPos> posts = new ArrayList<>();
        for (int[] cell : WorkSites.ring(side)) {
            if (cell[0] == way[0] && cell[1] == way[1]) {
                if (gate != null) {
                    GalleryKit.put(site, tally, ax + cell[0], dy, az + cell[1], gate);
                }
                continue;
            }
            posts.add(new BlockPos(ax + cell[0], dy, az + cell[1]));
        }
        GalleryKit.connected(site, tally, posts, WorkSiteWork.FENCE.toString());
        for (int[] corner : WorkSites.corners(side)) {
            GalleryKit.put(site, tally, ax + corner[0], dy + 1, az + corner[1], "minecraft:lantern[hanging=false]");
        }
    }
}
