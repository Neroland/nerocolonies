package za.co.neroland.nerocolonies.entity.ai.profession;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.PathWork;
import za.co.neroland.nerocolonies.content.ProfessionDefinition;
import za.co.neroland.nerocolonies.entity.ColonistEntity;

/**
 * The two workshop trades that turn goods in colony storage into other goods, one batch per call, all
 * or nothing ({@link WorkSupport#convert}), choosing the batch by {@link TradeRecipes#pick}: the first
 * batch whose product is under its cap and whose input stays above its reserve.
 *
 * <ul>
 *   <li><b>Miller</b> (at a Mill): wheat into bread, bones into bone meal, sugar cane into sugar
 *       ({@link TradeRecipes#MILLING}), keeping a reserve of each input for the Farmers and Cooks.</li>
 *   <li><b>Mason</b> (at a Mason's Yard): first the colony style's paving block when it can be made from
 *       something the colony gathers ({@link TradeRecipes#pavingBatch}), then cobblestone into stone bricks,
 *       stone into smooth stone and clay balls into bricks ({@link TradeRecipes#MASONRY}). A cobblestone
 *       reserve of {@value TradeRecipes#COBBLESTONE_RESERVE} is always kept for building and paving, and
 *       nothing is made past {@value TradeRecipes#MASON_CAP} of a product.</li>
 * </ul>
 *
 * <p>Each batch counts as productive work. With nothing to make a Mason repairs damaged blocks of the
 * colony's buildings ({@link RepairWork}, since 0.17.0); otherwise the Neran stands at its post and the
 * trade's modest rolled output applies.
 */
final class WorkshopWork {

    private WorkshopWork() {
    }

    /** The Miller. */
    static boolean mill(ServerLevel level, ColonistEntity neran, Colony colony, ProfessionDefinition profession,
            BlockPos anchor) {
        return run(level, neran, colony, profession, anchor, TradeRecipes.MILLING, false);
    }

    /** The Mason. */
    static boolean masonry(ServerLevel level, ColonistEntity neran, Colony colony, ProfessionDefinition profession,
            BlockPos anchor) {
        String paving = BuiltInRegistries.BLOCK.getKey(PathWork.pavedBlock(level.getServer(), colony.colonyId()))
                .getPath();
        TradeRecipes.Batch first = TradeRecipes.pavingBatch(paving);
        List<TradeRecipes.Batch> batches = TradeRecipes.MASONRY;
        if (first != null) {
            batches = new ArrayList<>(TradeRecipes.MASONRY.size() + 1);
            batches.add(first);
            batches.addAll(TradeRecipes.MASONRY);
        }
        return run(level, neran, colony, profession, anchor, batches, true);
    }

    private static boolean run(ServerLevel level, ColonistEntity neran, Colony colony,
            ProfessionDefinition profession, BlockPos anchor, List<TradeRecipes.Batch> batches, boolean repairs) {
        MinecraftServer server = level.getServer();
        TradeRecipes.Batch batch = TradeRecipes.pick(batches, item -> WorkSupport.stored(server, colony, item));
        if (batch == null) {
            if (repairs && RepairWork.work(level, neran, colony)) {
                return true; // nothing to make: the Mason repairs the colony's buildings
            }
            return WorkSupport.atPost(neran, anchor, profession.workRadius());
        }
        if (!WorkSupport.reach(neran, anchor)) {
            return false;
        }
        if (!WorkSupport.convert(level, colony, batch.conversion(), anchor)) {
            return WorkSupport.atPost(neran, anchor, profession.workRadius()); // the product did not fit
        }
        WorkSupport.strike(neran, anchor);
        neran.workMemory().markProductive(level.getGameTime());
        return true;
    }
}
