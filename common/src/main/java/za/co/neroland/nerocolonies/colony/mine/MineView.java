package za.co.neroland.nerocolonies.colony.mine;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.content.MineOre;

/**
 * A colony's Deep Mine as the Mine Desk's screen, the commands and the app show it (since 2.0.0). Levels and finds
 * are told by their depth under the shaft's top; there is no position and no player in here.
 *
 * @param headLevel  level of the best Mine Head, 0 without one
 * @param open       whether there is a mine at all
 * @param depth      how deep it shall go
 * @param maxDepth   the deepest the Mine Head, the settings and this world allow
 * @param shaftDepth how deep the shaft is now
 * @param ore        the chosen ore, or an empty text for any
 * @param bonus      extra blocks a blow digs because of drills
 * @param cap        blocks the mine digs in one colony cycle at most
 */
public record MineView(String name, boolean manage, boolean enabled, int headLevel, boolean open, int depth,
        int maxDepth, int shaftDepth, boolean digging, MineCycle.Status status, String ore, int bonus, int cap,
        long dug, List<Ore> ores, List<Floor> floors, List<Seen> finds) {

    /** An ore that can be looked for. {@code name} is a language key, or empty for the icon's own name. */
    public record Ore(Identifier id, Identifier icon, String name) {
    }

    /** One level. */
    public record Floor(int depth, int percent, boolean reachable) {
    }

    /** Something the Miners closed off. */
    public record Seen(int id, boolean crystal, int depth, boolean opened) {
    }

    /** Ores, levels and finds that are shown at most. */
    public static final int MAX_ORES = 256;
    public static final int MAX_FLOORS = MineLayout.MAX_LEVELS;
    public static final int MAX_FINDS = MineRules.MAX_FINDS;

    /** The colony's mine as it is now. */
    public static MineView of(ServerLevel level, Colony colony, boolean manage) {
        Mine mine = ColonyMines.get(level.getServer()).peek(colony.colonyId());
        boolean enabled = NeroColoniesConfig.DEEP_MINE.get();
        int head = MineCycle.head(level, colony);
        int cap = NeroColoniesConfig.DEEP_MINE_BLOCKS.get();
        if (mine == null) {
            MineCycle.Status status = !enabled ? MineCycle.Status.OFF
                    : head <= 0 ? MineCycle.Status.NO_HEAD : MineCycle.Status.STOPPED;
            int most = Math.min(MineLayout.maxDepth(Math.max(1, head)), NeroColoniesConfig.DEEP_MINE_MAX_DEPTH.get());
            return new MineView(colony.name(), manage, enabled, head, false, 0, most, 0, false, status, "", 0, cap,
                    0L, allOres(), List.of(), List.of());
        }
        int segments = MineCycle.segments(level, colony);
        List<Floor> floors = new ArrayList<>();
        mine.levels.forEach(floor -> floors.add(new Floor(floor.depth(), floor.percent(segments), floor.reachable())));
        List<Seen> finds = new ArrayList<>();
        mine.finds.forEach(find -> finds.add(new Seen(find.id(), find.found() == Mine.Found.CRYSTAL, find.depth(),
                find.opened())));
        return new MineView(colony.name(), manage, enabled, head, true, mine.depth(),
                MineDesk.maxDepth(level, colony, mine), mine.shaftDepth(), mine.digging(),
                MineCycle.status(level, colony, mine), mine.ore() == null ? "" : mine.ore().toString(),
                MineCycle.bonus(level, colony, mine), cap, mine.dug(), allOres(), List.copyOf(floors),
                List.copyOf(finds));
    }

    /** What the gallery's desk shows: a mine at work, which nobody can change. */
    public static MineView exhibit(String name) {
        return new MineView(name, false, true, 3, true, 48, MineLayout.maxDepth(3), 48, true,
                MineCycle.Status.LEVEL, "nerocolonies:iron", 2, NeroColoniesConfig.DEEP_MINE_BLOCKS.defaultValue(),
                1840L, allOres(), List.of(new Floor(24, 100, true), new Floor(48, 35, true)),
                List.of(new Seen(1, false, 24, true), new Seen(2, true, 48, false)));
    }

    /** Every ore this game has. */
    static List<Ore> allOres() {
        List<Ore> out = new ArrayList<>();
        for (MineOre ore : ColonyDefinitions.mineOres().values()) {
            if (ore.present() && out.size() < MAX_ORES) {
                out.add(new Ore(ore.id(), ore.icon(), ore.name().orElse("")));
            }
        }
        return List.copyOf(out);
    }
}
