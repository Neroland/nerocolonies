package za.co.neroland.nerocolonies.colony.trade;

import java.util.List;
import java.util.Locale;

import org.jetbrains.annotations.Nullable;

/** The kinds of expedition a Trade Dock or a hall can send out (since 1.10.0). Append only: the ordinal goes over the wire. */
public enum ExpeditionKind {
    /** Food, wood and saplings. The short one. */
    FORAGE(12_000L, 2, "minecraft:axes", true),
    /** Ore and stone. */
    PROSPECT(18_000L, 3, "minecraft:pickaxes", true),
    /** The long one: things worth keeping. */
    SURVEY(24_000L, 4, "minecraft:compass", false),
    /** Relics from old places (since 1.15.0). Sent by a building with that job, not by the dock. */
    RELICS(24_000L, 4, "minecraft:lantern", false);

    private final long ticks;
    private final int foodPerNeran;
    private final String tool;
    private final boolean tag;

    ExpeditionKind(long ticks, int foodPerNeran, String tool, boolean tag) {
        this.ticks = ticks;
        this.foodPerNeran = foodPerNeran;
        this.tool = tool;
        this.tag = tag;
    }

    /** The kinds a Trade Dock sends. {@link #RELICS} leaves from a building of its own. */
    public static List<ExpeditionKind> dockKinds() {
        return List.of(FORAGE, PROSPECT, SURVEY);
    }

    /** How long it takes at the default setting, in ticks. */
    public long ticks() {
        return this.ticks;
    }

    /** Food items each member packs. */
    public int foodPerNeran() {
        return this.foodPerNeran;
    }

    /** The item or item tag of the one tool the party takes. */
    public String tool() {
        return this.tool;
    }

    public boolean toolIsTag() {
        return this.tag;
    }

    /** Lower-case name: command argument, loot table and lang key. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String key() {
        return "gui.nerocolonies.expedition." + id();
    }

    @Nullable
    public static ExpeditionKind byId(String id) {
        for (ExpeditionKind kind : values()) {
            if (kind.id().equals(id)) {
                return kind;
            }
        }
        return null;
    }
}
