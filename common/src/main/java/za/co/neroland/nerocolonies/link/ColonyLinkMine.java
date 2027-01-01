package za.co.neroland.nerocolonies.link;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import org.jetbrains.annotations.Nullable;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.mine.MineDesk;
import za.co.neroland.nerocolonies.colony.mine.MineView;
import za.co.neroland.nerocolonies.network.ColonySync;
import za.co.neroland.nerolandcore.link.LinkActionResult;

/**
 * The Deep Mine for the companion app (schema 5, since 2.0.0): the {@code mine} section and the two actions
 * {@code mine_dig} and {@code mine_depth}, which go through {@link MineDesk} like the screen and the commands. A level
 * and a find are told by their depth below the ground only: never a position, and never who decided something.
 */
final class ColonyLinkMine {

    private ColonyLinkMine() {
    }

    /** One row per colony. */
    static JsonObject mine(MinecraftServer server, UUID playerId, List<Colony> colonies) {
        JsonArray rows = new JsonArray();
        for (Colony colony : colonies) {
            JsonObject row = ColonyLinkSections.row(server, colony, playerId);
            ServerLevel level = server.getLevel(colony.dimension());
            if (level != null) {
                fill(row, MineView.of(level, colony, false));
            }
            rows.add(row);
        }
        return ColonyLinkSections.wrap(server, playerId, rows);
    }

    /** What one mine says. */
    static void fill(JsonObject row, MineView view) {
        row.addProperty("enabled", view.enabled());
        row.addProperty("mine_head", view.headLevel());
        row.addProperty("open", view.open());
        row.addProperty("status", view.status().name().toLowerCase(Locale.ROOT));
        row.addProperty("max_depth", view.maxDepth());
        if (!view.open()) {
            return;
        }
        row.addProperty("digging", view.digging());
        row.addProperty("depth", view.depth());
        row.addProperty("shaft", view.shaftDepth());
        if (!view.ore().isEmpty()) {
            row.addProperty("ore", view.ore());
        }
        row.addProperty("drill_bonus", view.bonus());
        row.addProperty("blocks_per_cycle", view.cap());
        row.addProperty("dug", view.dug());
        JsonArray levels = new JsonArray();
        for (MineView.Floor floor : view.floors()) {
            JsonObject entry = new JsonObject();
            entry.addProperty("depth", floor.depth());
            entry.addProperty("percent", floor.percent());
            levels.add(entry);
        }
        row.add("levels", levels);
        JsonArray finds = new JsonArray();
        for (MineView.Seen find : view.finds()) {
            JsonObject entry = new JsonObject();
            entry.addProperty("kind", find.crystal() ? "crystal" : "cave");
            entry.addProperty("depth", find.depth());
            entry.addProperty("opened", find.opened());
            finds.add(entry);
        }
        row.add("finds", finds);
    }

    /** {@code mine_dig}: {@code colony}, {@code dig}. */
    static LinkActionResult dig(MinecraftServer server, UUID playerId, @Nullable JsonObject params) {
        ColonyLinkTrade.Request request = ColonyLinkTrade.Request.of(server, playerId, params, "change the mine");
        if (request.refusal() != null) {
            return request.refusal();
        }
        Boolean dig = ColonyLinkAccess.bool(params, "dig");
        if (dig == null) {
            return ColonyLinkTrade.invalid("The 'dig' parameter must be true or false.");
        }
        return answer(server, request.colony(), MineDesk.dig(request.player(), request.colony(), dig));
    }

    /** {@code mine_depth}: {@code colony}, {@code depth}. */
    static LinkActionResult depth(MinecraftServer server, UUID playerId, @Nullable JsonObject params) {
        ColonyLinkTrade.Request request = ColonyLinkTrade.Request.of(server, playerId, params, "change the mine");
        if (request.refusal() != null) {
            return request.refusal();
        }
        Long depth = ColonyLinkAccess.whole(params, "depth");
        if (depth == null || depth < 1L || depth > 1024L) {
            return ColonyLinkTrade.invalid("The 'depth' parameter must be a number of blocks below the ground.");
        }
        return answer(server, request.colony(),
                MineDesk.depth(request.player(), request.colony(), depth.intValue()));
    }

    /** The answer carries the settings as they are now: a depth is rounded to what the mine can do. */
    private static LinkActionResult answer(MinecraftServer server, Colony colony, String outcome) {
        if (!MineDesk.good(outcome)) {
            return LinkActionResult.error(MineDesk.NOT_ALLOWED.equals(outcome) ? LinkActionResult.Error.NOT_OWNER
                    : MineDesk.OFF.equals(outcome) ? LinkActionResult.Error.ACTION_DISABLED
                            : LinkActionResult.Error.VALIDATION, sentence(outcome));
        }
        ColonySync.refresh(server, colony.colonyId());
        JsonObject result = new JsonObject();
        result.addProperty("schema_version", ColonyLinkModule.SCHEMA_VERSION);
        result.addProperty("colony", colony.colonyId().toString());
        ServerLevel level = server.getLevel(colony.dimension());
        if (level != null) {
            MineView view = MineView.of(level, colony, false);
            result.addProperty("digging", view.digging());
            result.addProperty("depth", view.depth());
        }
        return LinkActionResult.ok(result);
    }

    /** {@link MineDesk}'s refusals in words: a dedicated server has no language file to look them up in. */
    static String sentence(String outcome) {
        return switch (outcome) {
            case MineDesk.NOT_ALLOWED -> "Only the colony's owner or a Chief can do that.";
            case MineDesk.OFF -> "Deep Mines are switched off on this server.";
            case MineDesk.NO_MINE -> "That colony has no Deep Mine.";
            default -> "That is not possible right now.";
        };
    }
}
