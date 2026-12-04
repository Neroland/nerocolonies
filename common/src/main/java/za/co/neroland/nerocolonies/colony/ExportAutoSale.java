package za.co.neroland.nerocolonies.colony;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.content.ExportSaleDefinition;
import za.co.neroland.nerocolonies.content.ExportSaleRules;
import za.co.neroland.nerocolonies.network.ColonySync;

/**
 * <b>Export sales</b>, the world side (since 0.24.0): a colony with a finished selling building (a mod building an
 * export sales file names, such as NeroEconomy's Trading Post) sells its export buffer on its own, every
 * {@code exportAutoSaleIntervalCycles} colony cycles, up to its best selling building's {@code items_per_sale}.
 *
 * <p>The sale is {@link ExportBuffer#sell(MinecraftServer, Colony, int)}, the same sale the beacon's Sell button and
 * the {@code sell} command make: the same prices, the same payee (the colony's owner, never anyone else), the same
 * currency path, request keys, sale tally, record gate and threshold channel. Whatever that sale refuses (no real
 * currency provider, no owner, a refused or rate-limited payout) is refused here too, and the goods stay in the
 * buffer for the next try; nothing is ever voided. Nobody is messaged: the owner may well be offline, and the
 * beacon's export panel shows what is left.
 *
 * <p>Never in the gallery's sandbox colony. The rules are in {@link ExportSaleRules}.
 *
 * <p><b>Memory:</b> the only state is when each colony last sold on its own, in game ticks. It is never saved,
 * holds nothing player-shaped, and is cleared when the colony is forgotten and when the server stops; after a
 * restart a due colony simply sells on its next cycle.
 */
public final class ExportAutoSale {

    private static final Map<UUID, Long> LAST_SALE = new HashMap<>();

    private ExportAutoSale() {
    }

    /** How many export items one automatic sale of this colony may take: 0 when it has no selling building. */
    public static int itemsPerSale(ServerLevel level, Colony colony) {
        if (!ColonyDefinitions.anyExportSales()) {
            return 0;
        }
        List<Integer> finished = new ArrayList<>();
        for (ColonyBuildings.Placed building : ColonyBuildings.placed(level, colony)) {
            ExportSaleDefinition.Post post =
                    ColonyDefinitions.exportSaleFor(building.structure().blueprint()).orElse(null);
            if (post != null) {
                finished.add(post.itemsPerSale());
            }
        }
        return ExportSaleRules.itemsPerSale(finished);
    }

    /** Whether automatic selling is on for this colony: the config allows it and it is no sandbox. */
    public static boolean enabled(MinecraftServer server, Colony colony) {
        return NeroColoniesConfig.EXPORT_AUTO_SALE.get() && !ColonyLife.isSandbox(server, colony.colonyId());
    }

    /** The automatic sale period, in game ticks. */
    public static long periodTicks() {
        return (long) Math.max(1, NeroColoniesConfig.EXPORT_AUTO_SALE_INTERVAL_CYCLES.get())
                * NeroColoniesConfig.colonyTickInterval();
    }

    /** Once a colony cycle: sells part of the export buffer when a sale is due. */
    public static void tick(ServerLevel level, Colony colony) {
        UUID colonyId = colony.colonyId();
        MinecraftServer server = level.getServer();
        if (!enabled(server, colony)) {
            LAST_SALE.remove(colonyId);
            return;
        }
        int items = itemsPerSale(level, colony);
        if (items <= 0) {
            LAST_SALE.remove(colonyId);
            return;
        }
        long now = level.getGameTime();
        Long last = LAST_SALE.get(colonyId);
        if (!ExportSaleRules.due(items, now, last == null ? ExportSaleRules.NEVER : last.longValue(),
                periodTicks())) {
            return;
        }
        // Counted as a try whatever the outcome, so a refused payout waits a whole period before the next one.
        LAST_SALE.put(colonyId, now);
        ExportBuffer.SaleResult result = ExportBuffer.sell(server, colony, items);
        if (result.status() == ExportBuffer.SaleResult.Status.SOLD) {
            ColonySync.refresh(server, colonyId);
        }
    }

    /** Forgets a colony's last sale (the colony was dissolved or forgotten). */
    public static void forget(UUID colonyId) {
        LAST_SALE.remove(colonyId);
    }

    /** Clears every colony's last sale. Called when the server stops. */
    public static void clearCaches() {
        LAST_SALE.clear();
    }
}
