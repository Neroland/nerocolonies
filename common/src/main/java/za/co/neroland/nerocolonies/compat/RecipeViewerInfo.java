package za.co.neroland.nerocolonies.compat;

import java.util.List;
import java.util.function.Supplier;

import net.minecraft.world.item.Item;

import za.co.neroland.nerocolonies.registry.NeroColoniesItems;

/**
 * The information pages NeroColonies gives a recipe viewer (JEI or EMI): one short explanation per
 * colony block, because a colony beacon's recipe tells a player how to make it and nothing about
 * what it does once placed. Shared by both viewer plugins so the two can never drift apart.
 */
public final class RecipeViewerInfo {

    /** One page: the item it is shown on and the translation key of its text. */
    public record Page(Supplier<? extends Item> item, String key) {
    }

    private RecipeViewerInfo() {
    }

    /** Every page, in the order a player meets the blocks. */
    public static List<Page> pages() {
        return List.of(
                new Page(NeroColoniesItems.COLONY_BEACON::get, "info.nerocolonies.colony_beacon"),
                new Page(NeroColoniesItems.COLONY_DEPOT::get, "info.nerocolonies.colony_depot"),
                new Page(NeroColoniesItems.STORAGE_CRATE::get, "info.nerocolonies.storage_crate"),
                new Page(NeroColoniesItems.HABITAT_POD::get, "info.nerocolonies.housing"),
                new Page(NeroColoniesItems.HABITAT_MODULE::get, "info.nerocolonies.housing"),
                new Page(NeroColoniesItems.HABITAT_BLOCK::get, "info.nerocolonies.housing"),
                new Page(NeroColoniesItems.FARM_STATION::get, "info.nerocolonies.job_station"),
                new Page(NeroColoniesItems.HYDROPONICS_STATION::get, "info.nerocolonies.job_station"),
                new Page(NeroColoniesItems.REFINERY_STATION::get, "info.nerocolonies.job_station"),
                new Page(NeroColoniesItems.FABRICATOR_STATION::get, "info.nerocolonies.job_station"),
                new Page(NeroColoniesItems.RESEARCH_STATION::get, "info.nerocolonies.research_station"),
                new Page(NeroColoniesItems.OXYGEN_GENERATOR::get, "info.nerocolonies.oxygen_generator"),
                new Page(NeroColoniesItems.OUTPOST_BEACON::get, "info.nerocolonies.outpost_beacon"),
                new Page(NeroColoniesItems.NEEDS_BOARD::get, "info.nerocolonies.needs_board"),
                new Page(NeroColoniesItems.GRATITUDE_CACHE::get, "info.nerocolonies.gratitude_cache"),
                new Page(NeroColoniesItems.PLANNING_TABLE::get, "info.nerocolonies.planning_table"),
                new Page(NeroColoniesItems.TRADE_DOCK::get, "info.nerocolonies.trade_dock"),
                new Page(NeroColoniesItems.ORDER_BOARD::get, "info.nerocolonies.order_board"),
                new Page(NeroColoniesItems.PICKUP_COUNTER::get, "info.nerocolonies.pickup_counter"),
                new Page(NeroColoniesItems.MINE_DESK::get, "info.nerocolonies.mine_desk"),
                new Page(NeroColoniesItems.MINE_SUPPORT::get, "info.nerocolonies.mine_support"),
                new Page(NeroColoniesItems.SCHOOL_BOARD::get, "info.nerocolonies.school_board"),
                new Page(NeroColoniesItems.RECEPTION_DESK::get, "info.nerocolonies.reception_desk"),
                new Page(NeroColoniesItems.COLONY_PLANNER::get, "info.nerocolonies.colony_planner"),
                new Page(NeroColoniesItems.MACHINE_TAG::get, "info.nerocolonies.machine_tag"),
                new Page(NeroColoniesItems.DESIGN_BOOK::get, "info.nerocolonies.design_book"),
                new Page(NeroColoniesItems.TRAM_STOP::get, "info.nerocolonies.tram_stop"),
                new Page(NeroColoniesItems.TRAM_TRACK::get, "info.nerocolonies.tram_track"),
                new Page(NeroColoniesItems.COLONY_GATE::get, "info.nerocolonies.colony_gate"),
                new Page(NeroColoniesItems.ALARM_BELL::get, "info.nerocolonies.alarm_bell"),
                new Page(NeroColoniesItems.ALLOY_WALL::get, "info.nerocolonies.alloy_wall"));
    }
}
