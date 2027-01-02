package za.co.neroland.nerocolonies.registry;

import java.util.List;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;
//? if >=26.4 {
import net.minecraft.world.level.block.sounds.BlockSoundSets;
//?} else {
/*import net.minecraft.world.level.block.SoundType;
*///?}
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

import za.co.neroland.nerolandcore.registry.RegistrationProvider;
import za.co.neroland.nerolandcore.registry.RegistrationProvider.RegistryEntry;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.block.ColonyBeaconBlock;
import za.co.neroland.nerocolonies.block.ColonyDepotBlock;
import za.co.neroland.nerocolonies.block.GratitudeCacheBlock;
import za.co.neroland.nerocolonies.block.JobStationBlock;
import za.co.neroland.nerocolonies.block.NeedsBoardBlock;
import za.co.neroland.nerocolonies.block.OutpostBeaconBlock;
import za.co.neroland.nerocolonies.block.OxygenGeneratorBlock;
import za.co.neroland.nerocolonies.block.PlanningTableBlock;
import za.co.neroland.nerocolonies.block.ResearchStationBlock;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.block.OrderBoardBlock;
import za.co.neroland.nerocolonies.block.PickupCounterBlock;
import za.co.neroland.nerocolonies.block.TradeDockBlock;

/**
 * Block registrations, through Neroland Core's {@link RegistrationProvider}. On Fabric these apply
 * the moment this class is loaded, which is why {@link #init()} exists and is called from common
 * init; on NeoForge/Forge the entry point attaches the deferred registers to the mod bus.
 *
 * <h2>Housing and job stations are plain blocks</h2>
 *
 * <p>The three habitat blocks carry <b>no block entity</b>. Housing is matched by block id against
 * the datapack {@code HousingTier} definitions during the housing sweep, so a habitat costs nothing
 * at all when nobody is looking at it — and, more usefully, a datapack can declare any block in the
 * game as colony housing without either side needing code.
 *
 * <p>The job stations, by contrast, <b>do</b> carry a block entity: one shared
 * {@code JobStationBlockEntity} type serves all four station blocks, because what a station does
 * comes from the datapack jobs that name its block id rather than from its class. Adding a station
 * block is therefore a registry line and a job JSON, never a new Java type.
 */
public final class NeroColoniesBlocks {

    public static final RegistrationProvider<Block> BLOCKS =
            RegistrationProvider.get(Registries.BLOCK, NeroColoniesCommon.MOD_ID);

    /** The colony command block: founds a colony, holds its upgrade modules, opens its GUI. */
    public static final RegistryEntry<Block> COLONY_BEACON = BLOCKS.register("colony_beacon",
            key -> new ColonyBeaconBlock(BlockBehaviour.Properties.of()
                    .setId(key)
                    .mapColor(MapColor.COLOR_LIGHT_BLUE)
                    .strength(4.0F, 12.0F)
                    .requiresCorrectToolForDrops()
                    .lightLevel(state -> 7 + state.getValue(ColonyBeaconBlock.STAGE))
                    //? if >=26.4 {
                    .sound(BlockSoundSets.METAL)
                    //?} else {
                    /*.sound(SoundType.METAL)
                    *///?}
                    .noOcclusion()));

    /** Turns grid power into breathable gas and feeds the colony's life support. */
    public static final RegistryEntry<Block> OXYGEN_GENERATOR = BLOCKS.register("oxygen_generator",
            key -> new OxygenGeneratorBlock(BlockBehaviour.Properties.of()
                    .setId(key)
                    .mapColor(MapColor.METAL)
                    .strength(3.5F, 6.0F)
                    .requiresCorrectToolForDrops()
                    //? if >=26.4 {
                    .sound(BlockSoundSets.METAL)
                    //?} else {
                    /*.sound(SoundType.METAL)
                    *///?}
                    .noOcclusion()));

    /** A small remote claim tied to a parent colony; its stations feed the parent's storage. */
    public static final RegistryEntry<Block> OUTPOST_BEACON = BLOCKS.register("outpost_beacon",
            key -> new OutpostBeaconBlock(BlockBehaviour.Properties.of()
                    .setId(key)
                    .mapColor(MapColor.COLOR_CYAN)
                    .strength(3.5F, 8.0F)
                    .requiresCorrectToolForDrops()
                    .lightLevel(state -> 5)
                    //? if >=26.4 {
                    .sound(BlockSoundSets.METAL)
                    //?} else {
                    /*.sound(SoundType.METAL)
                    *///?}
                    .noOcclusion()));

    /** A door onto the colony's shared storage — access, not capacity. */
    public static final RegistryEntry<Block> COLONY_DEPOT = BLOCKS.register("colony_depot",
            key -> new ColonyDepotBlock(BlockBehaviour.Properties.of()
                    .setId(key)
                    .mapColor(MapColor.COLOR_BROWN)
                    .strength(3.0F, 6.0F)
                    .requiresCorrectToolForDrops()
                    //? if >=26.4 {
                    .sound(BlockSoundSets.METAL)));
                    //?} else {
                    /*.sound(SoundType.METAL)));
                    *///?}

    /** Where a colony keeps its goods: a depot with more room. Each crate adds storage capacity. */
    public static final RegistryEntry<Block> STORAGE_CRATE = BLOCKS.register("storage_crate",
            key -> new za.co.neroland.nerocolonies.block.StorageCrateBlock(BlockBehaviour.Properties.of()
                    .setId(key)
                    .mapColor(MapColor.COLOR_BROWN)
                    .strength(2.5F, 6.0F)
                    //? if >=26.4 {
                    .sound(BlockSoundSets.WOOD)));
                    //?} else {
                    /*.sound(SoundType.WOOD)));
                    *///?}

    /** Spends colony goods and power to unlock research nodes on the colony record. */
    public static final RegistryEntry<Block> RESEARCH_STATION = BLOCKS.register("research_station",
            key -> new ResearchStationBlock(BlockBehaviour.Properties.of()
                    .setId(key)
                    .mapColor(MapColor.COLOR_MAGENTA)
                    .strength(3.5F, 6.0F)
                    .requiresCorrectToolForDrops()
                    .lightLevel(state -> 4)
                    //? if >=26.4 {
                    .sound(BlockSoundSets.METAL)
                    //?} else {
                    /*.sound(SoundType.METAL)
                    *///?}
                    .noOcclusion()));

    // --- housing ------------------------------------------------------------

    /** Tier 1 housing: cramped, cheap, and the reason morale has a comfort term. */
    public static final RegistryEntry<Block> HABITAT_POD = BLOCKS.register("habitat_pod",
            key -> housing(key, MapColor.COLOR_LIGHT_GRAY, 2.0F));

    /** Tier 2 housing: a proper pressurised module. */
    public static final RegistryEntry<Block> HABITAT_MODULE = BLOCKS.register("habitat_module",
            key -> housing(key, MapColor.COLOR_GRAY, 2.5F));

    /** Tier 3 housing: a residential block, and as comfortable as 0.1.0 gets. */
    public static final RegistryEntry<Block> HABITAT_BLOCK = BLOCKS.register("habitat_block",
            key -> housing(key, MapColor.COLOR_BLUE, 3.0F));

    // --- job stations -------------------------------------------------------

    public static final RegistryEntry<Block> FARM_STATION = BLOCKS.register("farm_station",
            key -> station(key, MapColor.COLOR_GREEN));

    public static final RegistryEntry<Block> HYDROPONICS_STATION =
            BLOCKS.register("hydroponics_station", key -> station(key, MapColor.COLOR_CYAN));

    public static final RegistryEntry<Block> REFINERY_STATION =
            BLOCKS.register("refinery_station", key -> station(key, MapColor.COLOR_ORANGE));

    public static final RegistryEntry<Block> FABRICATOR_STATION =
            BLOCKS.register("fabricator_station", key -> station(key, MapColor.COLOR_PURPLE));

    // --- colony life ----------------------------------------------------------

    /** Lists what the colony is short of and takes contributions straight into colony storage. */
    public static final RegistryEntry<Block> NEEDS_BOARD = BLOCKS.register("needs_board",
            key -> new NeedsBoardBlock(BlockBehaviour.Properties.of()
                    .setId(key)
                    .mapColor(MapColor.WOOD)
                    .strength(2.5F, 6.0F)
                    //? if >=26.4 {
                    .sound(BlockSoundSets.WOOD)));
                    //?} else {
                    /*.sound(SoundType.WOOD)));
                    *///?}

    /** Opens the colony's Gratitude Cache: one shared stock per colony, held on the colony record. */
    public static final RegistryEntry<Block> GRATITUDE_CACHE = BLOCKS.register("gratitude_cache",
            key -> new GratitudeCacheBlock(BlockBehaviour.Properties.of()
                    .setId(key)
                    .mapColor(MapColor.GOLD)
                    .strength(3.0F, 12.0F)
                    .requiresCorrectToolForDrops()
                    //? if >=26.4 {
                    .sound(BlockSoundSets.METAL)));
                    //?} else {
                    /*.sound(SoundType.METAL)));
                    *///?}

    /** Where the owner and Chiefs read what can be planned and what is queued. */
    public static final RegistryEntry<Block> PLANNING_TABLE = BLOCKS.register("planning_table",
            key -> new PlanningTableBlock(BlockBehaviour.Properties.of()
                    .setId(key)
                    .mapColor(MapColor.WOOD)
                    .strength(2.5F, 6.0F)
                    //? if >=26.4 {
                    .sound(BlockSoundSets.WOOD)));
                    //?} else {
                    /*.sound(SoundType.WOOD)));
                    *///?}

    /** Where a colony loads and unloads the goods it sends to another colony. */
    public static final RegistryEntry<Block> TRADE_DOCK = BLOCKS.register("trade_dock",
            key -> new TradeDockBlock(BlockBehaviour.Properties.of()
                    .setId(key)
                    .mapColor(MapColor.METAL)
                    .strength(3.0F, 6.0F)
                    .requiresCorrectToolForDrops()
                    .noOcclusion()
                    //? if >=26.4 {
                    .sound(BlockSoundSets.METAL)));
                    //?} else {
                    /*.sound(SoundType.METAL)));
                    *///?}

    /** Where a player orders what the colony shall make. */
    public static final RegistryEntry<Block> ORDER_BOARD = BLOCKS.register("order_board",
            key -> new OrderBoardBlock(BlockBehaviour.Properties.of()
                    .setId(key)
                    .mapColor(MapColor.WOOD)
                    .strength(2.0F, 3.0F)
                    .noOcclusion()
                    //? if >=26.4 {
                    .sound(BlockSoundSets.WOOD)));
                    //?} else {
                    /*.sound(SoundType.WOOD)));
                    *///?}

    /** Where finished orders wait for a player. */
    public static final RegistryEntry<Block> PICKUP_COUNTER = BLOCKS.register("pickup_counter",
            key -> new PickupCounterBlock(BlockBehaviour.Properties.of()
                    .setId(key)
                    .mapColor(MapColor.WOOD)
                    .strength(2.0F, 3.0F)
                    .noOcclusion()
                    //? if >=26.4 {
                    .sound(BlockSoundSets.WOOD)));
                    //?} else {
                    /*.sound(SoundType.WOOD)));
                    *///?}

    /** Paving with two rails in it, laid by the colony for its tram (since 2.0.0). */
    public static final RegistryEntry<Block> TRAM_TRACK = BLOCKS.register("tram_track",
            key -> new za.co.neroland.nerocolonies.block.TramTrackBlock(BlockBehaviour.Properties.of()
                    .setId(key)
                    .mapColor(MapColor.STONE)
                    .strength(1.5F, 6.0F)
                    //? if >=26.4 {
                    .sound(BlockSoundSets.STONE)));
                    //?} else {
                    /*.sound(SoundType.STONE)));
                    *///?}

    /** Where the tram stops (since 2.0.0). */
    public static final RegistryEntry<Block> TRAM_STOP = BLOCKS.register("tram_stop",
            key -> new za.co.neroland.nerocolonies.block.TramStopBlock(BlockBehaviour.Properties.of()
                    .setId(key)
                    .mapColor(MapColor.METAL)
                    .strength(2.0F, 6.0F)
                    .lightLevel(state -> 12)
                    .noOcclusion()
                    //? if >=26.4 {
                    .sound(BlockSoundSets.METAL)));
                    //?} else {
                    /*.sound(SoundType.METAL)));
                    *///?}

    /** Where the Deep Mine is opened and steered (since 2.0.0). */
    public static final RegistryEntry<Block> MINE_DESK = BLOCKS.register("mine_desk",
            key -> new za.co.neroland.nerocolonies.block.MineDeskBlock(BlockBehaviour.Properties.of()
                    .setId(key)
                    .mapColor(MapColor.WOOD)
                    .strength(2.0F, 3.0F)
                    .noOcclusion()
                    //? if >=26.4 {
                    .sound(BlockSoundSets.WOOD)));
                    //?} else {
                    /*.sound(SoundType.WOOD)));
                    *///?}

    /** The timber, lamps and rails of a Deep Mine (since 2.0.0). */
    public static final RegistryEntry<Block> MINE_SUPPORT = BLOCKS.register("mine_support",
            key -> new za.co.neroland.nerocolonies.block.MineSupportBlock(BlockBehaviour.Properties.of()
                    .setId(key)
                    .mapColor(MapColor.WOOD)
                    .strength(1.5F, 3.0F)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(za.co.neroland.nerocolonies.block.MineSupportBlock.PART)
                            == za.co.neroland.nerocolonies.block.MineSupportBlock.Part.LAMP ? 14 : 0)
                    //? if >=26.4 {
                    .sound(BlockSoundSets.WOOD)));
                    //?} else {
                    /*.sound(SoundType.WOOD)));
                    *///?}

    /** The board of a classroom: who learns what (since 2.0.0). */
    public static final RegistryEntry<Block> SCHOOL_BOARD = BLOCKS.register("school_board",
            key -> new za.co.neroland.nerocolonies.block.SchoolBoardBlock(BlockBehaviour.Properties.of()
                    .setId(key)
                    .mapColor(MapColor.WOOD)
                    .strength(2.0F, 3.0F)
                    .noOcclusion()
                    //? if >=26.4 {
                    .sound(BlockSoundSets.WOOD)));
                    //?} else {
                    /*.sound(SoundType.WOOD)));
                    *///?}

    /** The Reception Desk of an Inn (since 2.0.0). */
    public static final RegistryEntry<Block> RECEPTION_DESK = BLOCKS.register("reception_desk",
            key -> new za.co.neroland.nerocolonies.block.ReceptionDeskBlock(BlockBehaviour.Properties.of()
                    .setId(key)
                    .mapColor(MapColor.WOOD)
                    .strength(2.0F, 3.0F)
                    .noOcclusion()
                    //? if >=26.4 {
                    .sound(BlockSoundSets.WOOD)));
                    //?} else {
                    /*.sound(SoundType.WOOD)));
                    *///?}

    /** A gate in a colony's wall (since 2.0.0). */
    public static final RegistryEntry<Block> COLONY_GATE = BLOCKS.register("colony_gate",
            key -> new za.co.neroland.nerocolonies.block.ColonyGateBlock(BlockBehaviour.Properties.of()
                    .setId(key)
                    .mapColor(MapColor.METAL)
                    .strength(3.0F, 8.0F)
                    .noOcclusion()
                    //? if >=26.4 {
                    .sound(BlockSoundSets.METAL)));
                    //?} else {
                    /*.sound(SoundType.METAL)));
                    *///?}

    /** The bell that calls a colony indoors (since 2.0.0). */
    public static final RegistryEntry<Block> ALARM_BELL = BLOCKS.register("alarm_bell",
            key -> new za.co.neroland.nerocolonies.block.AlarmBellBlock(BlockBehaviour.Properties.of()
                    .setId(key)
                    .mapColor(MapColor.GOLD)
                    .strength(2.0F, 6.0F)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(za.co.neroland.nerocolonies.block.AlarmBellBlock.RINGING)
                            ? 14 : 0)
                    //? if >=26.4 {
                    .sound(BlockSoundSets.METAL)));
                    //?} else {
                    /*.sound(SoundType.METAL)));
                    *///?}

    /** What the best walls are made of (since 2.0.0). */
    public static final RegistryEntry<Block> ALLOY_WALL = BLOCKS.register("alloy_wall",
            key -> new Block(BlockBehaviour.Properties.of()
                    .setId(key)
                    .mapColor(MapColor.METAL)
                    .strength(4.0F, 12.0F)
                    //? if >=26.4 {
                    .sound(BlockSoundSets.METAL)));
                    //?} else {
                    /*.sound(SoundType.METAL)));
                    *///?}

    /** Every block that gets a plain {@code BlockItem} and a creative-tab entry. */
    public static final List<RegistryEntry<? extends Block>> ALL = List.of(
            COLONY_BEACON, OUTPOST_BEACON, OXYGEN_GENERATOR, COLONY_DEPOT, STORAGE_CRATE, RESEARCH_STATION,
            HABITAT_POD, HABITAT_MODULE, HABITAT_BLOCK,
            FARM_STATION, HYDROPONICS_STATION, REFINERY_STATION, FABRICATOR_STATION,
            NEEDS_BOARD, GRATITUDE_CACHE, PLANNING_TABLE, TRADE_DOCK, ORDER_BOARD,
            PICKUP_COUNTER, TRAM_STOP, TRAM_TRACK, MINE_DESK, MINE_SUPPORT, SCHOOL_BOARD, RECEPTION_DESK,
            COLONY_GATE, ALARM_BELL, ALLOY_WALL);

    /** Every housing block, in tier order — the shipped {@code HousingTier} content names these. */
    public static final List<RegistryEntry<? extends Block>> HOUSING =
            List.of(HABITAT_POD, HABITAT_MODULE, HABITAT_BLOCK);

    /** Every job-station block. The shipped job content names these. */
    public static final List<RegistryEntry<? extends Block>> STATIONS =
            List.of(FARM_STATION, HYDROPONICS_STATION, REFINERY_STATION, FABRICATOR_STATION);

    private NeroColoniesBlocks() {
    }

    private static Block housing(net.minecraft.resources.ResourceKey<Block> key, MapColor colour,
            float strength) {
        return new Block(BlockBehaviour.Properties.of()
                .setId(key)
                .mapColor(colour)
                .strength(strength, 6.0F)
                .requiresCorrectToolForDrops()
                //? if >=26.4 {
                .sound(BlockSoundSets.METAL));
                //?} else {
                /*.sound(SoundType.METAL));
                *///?}
    }

    private static Block station(net.minecraft.resources.ResourceKey<Block> key, MapColor colour) {
        return new JobStationBlock(BlockBehaviour.Properties.of()
                .setId(key)
                .mapColor(colour)
                .strength(3.0F, 6.0F)
                .requiresCorrectToolForDrops()
                //? if >=26.4 {
                .sound(BlockSoundSets.METAL)
                //?} else {
                /*.sound(SoundType.METAL)
                *///?}
                .noOcclusion());
    }

    /**
     * Forces class-load (Fabric registers eagerly) and installs the "is the beacon still standing?"
     * tests the colony retention sweep uses, so the colony package never has to import this one.
     */
    public static void init() {
        ColonyState.setBeaconCheck((level, pos) ->
                level.getBlockState(pos).is(COLONY_BEACON.get()));
        ColonyState.setOutpostCheck((level, pos) ->
                level.getBlockState(pos).is(OUTPOST_BEACON.get()));
    }
}
