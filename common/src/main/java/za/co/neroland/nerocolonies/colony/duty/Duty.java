package za.co.neroland.nerocolonies.colony.duty;

import java.util.Locale;
import java.util.function.BooleanSupplier;

import net.minecraft.resources.Identifier;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;

/** The kinds of job a building can give (since 1.15.0). Append only. */
public enum Duty {
    /** Sends parties out to find relics, without a Trade Dock. */
    RELICS("scout", 12, 0, "minecraft:lantern", () -> NeroColoniesConfig.JOB_RELICS.get()),
    /** Warns the colony before an event arrives. */
    WATCH("lookout", 3, 0, "minecraft:spyglass", () -> NeroColoniesConfig.JOB_WATCH.get()),
    /** A few things the Nerans ask for each day, with a reward. */
    NOTICES("clerk", 24, 0, "minecraft:paper", () -> NeroColoniesConfig.JOB_NOTICES.get()),
    /** Crafts what the Pattern Cards in colony storage show. */
    PATTERNS("porter", 12, 0, "minecraft:paper", () -> NeroColoniesConfig.JOB_PATTERNS.get()),
    /** Draws charts of the colony's land. */
    CHARTS("cartographer", 60, 0, "minecraft:feather", () -> NeroColoniesConfig.JOB_CHARTS.get()),
    /** Plays music, from your own disks when there are any. */
    MUSIC("musician", 60, 3, "minecraft:stick", () -> NeroColoniesConfig.JOB_MUSIC.get()),
    /** Delivers goods from colony storage to the faction its owner chose. */
    DELIVERIES("envoy", 60, 0, "minecraft:writable_book", () -> NeroColoniesConfig.JOB_DELIVERIES.get()),
    /** Honours the trophies of the colony's owner. */
    TROPHIES("curator", 60, 3, "minecraft:gold_nugget", () -> NeroColoniesConfig.JOB_TROPHIES.get()),
    /** Tournaments between Nerans. */
    GAMES("host", 120, 3, "minecraft:clock", () -> NeroColoniesConfig.JOB_GAMES.get()),
    /** Repairs companions near the building. */
    ROBOTS("mechanic", 3, 0, "minecraft:iron_ingot", () -> NeroColoniesConfig.JOB_ROBOTS.get());

    private final Identifier trade;
    private final int cycles;
    private final int morale;
    private final String held;
    private final BooleanSupplier allowed;

    Duty(String trade, int cycles, int morale, String held, BooleanSupplier allowed) {
        this.trade = Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, trade);
        this.cycles = cycles;
        this.morale = morale;
        this.held = held;
        this.allowed = allowed;
    }

    /** Lower-case name: data files, commands, link rows and lang keys. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String key() {
        return "job.nerocolonies." + id();
    }

    /** The trade that does it when the file names none. */
    public Identifier trade() {
        return this.trade;
    }

    /** Colony cycles between two times it is done. */
    public int cycles() {
        return this.cycles;
    }

    /** Morale it gives when the file says nothing. */
    public int morale() {
        return this.morale;
    }

    /** What the Neran is seen holding. */
    public String held() {
        return this.held;
    }

    /** Whether the server allows this kind of job. */
    public boolean allowed() {
        return NeroColoniesConfig.NERAN_JOBS.get() && this.allowed.getAsBoolean();
    }

    @Nullable
    public static Duty byId(String id) {
        for (Duty duty : values()) {
            if (duty.id().equals(id)) {
                return duty;
            }
        }
        return null;
    }
}
