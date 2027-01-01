package za.co.neroland.nerocolonies.colony;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.block.TradeDockBlock;
import za.co.neroland.nerocolonies.block.entity.ColonyBeaconBlockEntity;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.Blueprint;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.content.ProfessionDefinition;
import za.co.neroland.nerocolonies.colony.machines.MachineRules;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.MachineTagEntity;
import za.co.neroland.nerocolonies.entity.TradeCartEntity;
import za.co.neroland.nerocolonies.registry.NeroColoniesBlocks;

/**
 * A small showcase colony at fixed places, for the demo world's exhibit: the gallery's sandbox colony
 * without a player to build it around, without labels, and with a bound beacon so its screen opens.
 *
 * <p>Like the gallery's it is a sandbox: it is owned by {@link Colony#SERVER_OWNER}, never runs a colony
 * cycle and never reaches a link section, event, alert, gate or threshold. It is a colony of its own: the
 * gallery commands neither find it nor clear it. Everything it shows is in the world save.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> the id is made up and fixed, and nothing here reads or stores a player.
 */
public final class GalleryExhibit {

    /** The exhibit colony's fixed, made-up id. */
    private static final UUID ID = UUID.nameUUIDFromBytes(
            (NeroColoniesCommon.MOD_ID + ":demo_exhibit").getBytes(java.nio.charset.StandardCharsets.UTF_8));

    private static final String NAME = "Demo Colony";
    private static final double MORALE = 85.0D;

    /** Rations on the record, in colony cycles of demand. No cycle ever eats them. */
    private static final int RATION_CYCLES = 24;

    private final GalleryKit.Site site;
    private final GalleryKit.Tally tally = new GalleryKit.Tally();
    private int housing;

    private GalleryExhibit(ServerLevel level, BlockPos beacon) {
        this.site = new GalleryKit.Site(level, ID, beacon);
    }

    /** Whether this is the exhibit colony. */
    public static boolean is(@Nullable UUID colonyId) {
        return ID.equals(colonyId);
    }

    /** Records the colony and places its beacon; the claim is a square of {@code radius} around it. */
    public static GalleryExhibit found(ServerLevel level, BlockPos beacon, int radius) {
        MinecraftServer server = level.getServer();
        ColonyDefinitions.refreshIfReloaded(server);
        GalleryExhibit exhibit = new GalleryExhibit(level, beacon);
        Set<String> research = new LinkedHashSet<>();
        for (Identifier node : ColonyDefinitions.researchForServer(server).keySet()) {
            research.add(node.toString());
        }
        ColonyState.get(server).put(Colony.found(ID, NAME, level.dimension(), beacon, radius, Colony.SERVER_OWNER,
                level.getGameTime()).withResearch(research));
        ColonyLife lifeStore = ColonyLife.get(server);
        ColonyLife.Life life = lifeStore.life(ID);
        life.setSandbox(true);
        life.setStage(ColonyStage.METROPOLIS);
        lifeStore.touch();
        GalleryKit.place(exhibit.site, exhibit.tally, 0, 0, 0,
                NeroColoniesBlocks.COLONY_BEACON.get().defaultBlockState());
        return exhibit;
    }

    /** Puts up one of the mod's own buildings and records it as finished. */
    public void building(String path, BlockPos origin, Rotation rotation) {
        Blueprint blueprint = ColonyDefinitions.blueprintsForServer(this.site.level().getServer()).get(id(path));
        if (blueprint == null) {
            return; // a data pack may have taken it out
        }
        ColonyGallery.raise(this.site, this.tally, blueprint, origin, rotation);
        this.housing += blueprint.capacity().housing();
    }

    /** Places a Storage Crate and files it as one of the colony's boxes. */
    public void crate(BlockPos pos) {
        ServerLevel level = this.site.level();
        level.setBlock(pos, NeroColoniesBlocks.STORAGE_CRATE.get().defaultBlockState(), Block.UPDATE_ALL);
        ColonyStorageBlocks.get(level.getServer()).register(ID, level.dimension(), pos, true);
    }

    /** Puts goods in colony storage; crates come first. */
    public void stock(String itemId, int count) {
        ServerLevel level = this.site.level();
        Colony colony = this.site.colony();
        ItemStack stack = GalleryKit.stack(itemId, 1);
        if (colony == null || stack.isEmpty()) {
            return;
        }
        int slots = ColonyStorage.usableSlots(level, colony);
        for (int left = count; left > 0; left -= stack.getMaxStackSize()) {
            ColonyStorage.insert(level.getServer(), ID,
                    stack.copyWithCount(Math.min(left, stack.getMaxStackSize())), slots);
        }
    }

    /** Puts goods in the Gratitude Cache. */
    public void gift(String itemId, int count) {
        ColonyLife lifeStore = ColonyLife.get(this.site.level().getServer());
        ColonyLife.Life life = lifeStore.life(ID);
        SimpleContainer cache = GratitudeCache.container(life);
        cache.addItem(GalleryKit.stack(itemId, count));
        GratitudeCache.writeBack(cache, life);
        lifeStore.touch();
        GratitudeCache.refresh(ID);
    }

    /**
     * Moves a Neran in. {@code name} is a number in the shipped name pool; {@code trade} and {@code station}
     * may be null for one with no trade.
     */
    public @Nullable ColonistEntity neran(int name, @Nullable String trade, BlockPos spot, @Nullable BlockPos station, BlockPos home) {
        ProfessionDefinition profession = trade == null ? null
                : ColonyDefinitions.professionsForServer(this.site.level().getServer()).get(id(trade));
        BlockPos centre = this.site.centre();
        ColonistEntity neran = GalleryKit.neran(this.site, this.tally, spot.getX() - centre.getX(),
                spot.getZ() - centre.getZ(), profession);
        if (neran == null) {
            return null;
        }
        neran.removeTag(GalleryKit.TAG); // the gallery's clear must not take it
        if (NeroColoniesConfig.NERAN_NAMES_ENABLED.get()) {
            neran.setCustomName(Component.translatable("neran.nerocolonies.name." + name));
        }
        neran.setHomePos(home);
        if (profession != null && station != null) {
            neran.setJobStationPos(station);
            neran.setJobId(profession.id());
        }
        return neran;
    }

    /** Fills the Trade Dock at {@code pos} to the top. No trade is behind it: this colony never trades. */
    public void loadDock(BlockPos pos) {
        ServerLevel level = this.site.level();
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof TradeDockBlock) {
            level.setBlock(pos, state.setValue(TradeDockBlock.LOAD, 3), Block.UPDATE_ALL);
        }
    }

    /** Lays finished goods on the Pickup Counter at {@code pos}. No order is behind them: this colony makes nothing. */
    public void fillCounter(BlockPos pos) {
        GalleryKit.fillCounter(this.site.level(), pos);
    }

    /** Stands a caravan ({@code party} false) or an expedition party at {@code spot}, looking along {@code yaw}. */
    public void travellers(BlockPos spot, float yaw, boolean party, int walkers, int load) {
        BlockPos centre = this.site.centre();
        TradeCartEntity travellers = GalleryKit.travellers(this.site, spot.getX() - centre.getX(),
                spot.getZ() - centre.getZ(), yaw, party, walkers, load);
        if (travellers != null) {
            travellers.removeTag(GalleryKit.TAG); // the gallery's clear must not take it
        }
    }

    /** Hangs a machine's tag over the block at {@code pos}. Nobody looks after the block: this is a picture. */
    public void machineTag(BlockPos pos, boolean working) {
        BlockPos centre = this.site.centre();
        MachineTagEntity tag = GalleryKit.machineTag(this.site, pos.getX() - centre.getX(),
                pos.getY() - centre.getY(), pos.getZ() - centre.getZ(),
                working ? MachineRules.Light.GREEN : MachineRules.Light.AMBER);
        if (tag != null) {
            tag.removeTag(GalleryKit.TAG); // the gallery's clear must not take it
        }
    }

    /** Writes the head count and gauges, and turns the beacon on. Call once everything else is in. */
    public void finish() {
        ServerLevel level = this.site.level();
        MinecraftServer server = level.getServer();
        ColonyConstruction.get(server).touch();
        ColonyBuildings.invalidate(ID);
        Colony colony = this.site.colony();
        if (colony == null) {
            return;
        }
        colony = colony.withPopulation(this.tally.nerans).withHousingCapacity(this.housing).withMorale(MORALE);
        ColonyState.get(server).put(colony.withFoodStock(
                (int) Math.min(FoodSupply.MAX_FOOD_STOCK, FoodSupply.demandPerCycle(colony) * RATION_CYCLES)));
        if (level.getBlockEntity(this.site.centre()) instanceof ColonyBeaconBlockEntity beacon) {
            beacon.bind(ID);
            long moved;
            do {
                moved = beacon.getEnergy().insert(ColonyBeaconBlockEntity.MAX_TRANSFER, false);
            } while (moved > 0);
        }
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, path);
    }
}
