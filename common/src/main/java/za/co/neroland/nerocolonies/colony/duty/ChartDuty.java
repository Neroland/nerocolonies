package za.co.neroland.nerocolonies.colony.duty;

import java.util.List;
import java.util.Optional;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.content.ItemAmount;
import za.co.neroland.nerocolonies.content.ItemTarget;
import za.co.neroland.nerocolonies.entity.ColonistEntity;

/**
 * Charts (since 1.15.0): draws a NeroMaps chart of the colony's own claim, with the beacon marked, from paper in
 * storage. Anybody who may take things out of storage can carry it away. It names no player and no builder.
 */
final class ChartDuty {

    private static final Identifier CHART = Identifier.fromNamespaceAndPath("neromaps", "chart");
    private static final String KEY = "neromaps:chart";
    private static final ItemTarget PAPER = new ItemTarget(
            Optional.of(Identifier.withDefaultNamespace("paper")), Optional.empty(), 4);

    /** How many lie ready at most. */
    private static final int READY = 2;
    private static final int SIDE = 32;

    private ChartDuty() {
    }

    static Duties.Outcome run(ServerLevel level, Colony colony, Duties.Post post, @Nullable ColonistEntity neran) {
        MinecraftServer server = level.getServer();
        ItemStack chart = ForeignData.create(level, CHART, KEY, chart(level, colony)).orElse(ItemStack.EMPTY);
        if (chart.isEmpty()) {
            return Duties.Outcome.not("no_maps_mod");
        }
        ItemTarget same = new ItemTarget(Optional.of(CHART), Optional.empty(), 1);
        if (ColonyStorage.count(server, colony.colonyId(), same) >= READY) {
            return Duties.Outcome.done("charts_ready");
        }
        int paper = ColonyStorage.count(server, colony.colonyId(), PAPER);
        if (paper < PAPER.count()) {
            return Duties.Outcome.lacks("no_paper", PAPER, PAPER.count(), paper);
        }
        int slots = ColonyStorage.usableSlots(level, colony);
        if (!ColonyStorage.fits(server, colony.colonyId(), new ItemAmount(CHART, 1), slots)) {
            return Duties.Outcome.not("no_room");
        }
        if (!ColonyStorage.consume(server, colony.colonyId(), List.of(PAPER))) {
            return Duties.Outcome.not("no_paper");
        }
        ColonyStorage.insertAnywhere(server, colony.colonyId(), chart);
        return Duties.Outcome.done("drawn");
    }

    /** The claim's chunks in the 32 x 32 chunks around the beacon. */
    private static CompoundTag chart(ServerLevel level, Colony colony) {
        int beaconX = colony.beaconPos().getX();
        int beaconZ = colony.beaconPos().getZ();
        int west = (beaconX >> 4) - SIDE / 2;
        int north = (beaconZ >> 4) - SIDE / 2;
        CompoundTag mark = new CompoundTag();
        mark.putInt("x", beaconX);
        mark.putInt("z", beaconZ);
        mark.putString("label_key", "block.nerocolonies.colony_beacon");
        CompoundTag chart = new CompoundTag();
        chart.putString("dim", level.dimension().identifier().toString());
        chart.putInt("ox", west);
        chart.putInt("oz", north);
        chart.putLongArray("cover", cover(beaconX, beaconZ, colony.claimRadius(), west, north));
        chart.put("mark", mark);
        return chart;
    }

    /** One bit for each chunk that the claim touches: {@code dz * 32 + dx}. */
    static long[] cover(int x, int z, int radius, int west, int north) {
        long[] out = new long[SIDE * SIDE / 64];
        for (int dz = 0; dz < SIDE; dz++) {
            for (int dx = 0; dx < SIDE; dx++) {
                int cx = west + dx;
                int cz = north + dz;
                if (cx >= x - radius >> 4 && cx <= x + radius >> 4 && cz >= z - radius >> 4
                        && cz <= z + radius >> 4) {
                    int bit = dz * SIDE + dx;
                    out[bit >>> 6] |= 1L << (bit & 63);
                }
            }
        }
        return out;
    }
}
