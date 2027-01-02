package za.co.neroland.nerocolonies.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;

import za.co.neroland.nerolandcore.registry.RegistrationProvider;
import za.co.neroland.nerolandcore.registry.RegistrationProvider.RegistryEntry;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.menu.ColonyBeaconMenu;
import za.co.neroland.nerocolonies.menu.ColonyStorageMenu;
import za.co.neroland.nerocolonies.menu.JobStationMenu;
import za.co.neroland.nerocolonies.menu.OutpostMenu;
import za.co.neroland.nerocolonies.menu.OxygenGeneratorMenu;
import za.co.neroland.nerocolonies.menu.ResearchMenu;
import za.co.neroland.nerocolonies.menu.OrderBoardMenu;
import za.co.neroland.nerocolonies.menu.TradeDockMenu;

/** Menu types, through Neroland Core's {@link RegistrationProvider} over the vanilla MENU registry. */
public final class NeroColoniesMenus {

    public static final RegistrationProvider<MenuType<?>> MENUS =
            RegistrationProvider.get(Registries.MENU, NeroColoniesCommon.MOD_ID);

    public static final RegistryEntry<MenuType<ColonyBeaconMenu>> COLONY_BEACON =
            MENUS.register("colony_beacon",
                    key -> new MenuType<>(ColonyBeaconMenu::new, FeatureFlags.VANILLA_SET));

    public static final RegistryEntry<MenuType<OxygenGeneratorMenu>> OXYGEN_GENERATOR =
            MENUS.register("oxygen_generator",
                    key -> new MenuType<>(OxygenGeneratorMenu::new, FeatureFlags.VANILLA_SET));

    public static final RegistryEntry<MenuType<JobStationMenu>> JOB_STATION =
            MENUS.register("job_station",
                    key -> new MenuType<>(JobStationMenu::new, FeatureFlags.VANILLA_SET));

    public static final RegistryEntry<MenuType<ColonyStorageMenu>> COLONY_STORAGE =
            MENUS.register("colony_storage",
                    key -> new MenuType<>(ColonyStorageMenu::new, FeatureFlags.VANILLA_SET));

    public static final RegistryEntry<MenuType<ResearchMenu>> RESEARCH_STATION =
            MENUS.register("research_station",
                    key -> new MenuType<>(ResearchMenu::new, FeatureFlags.VANILLA_SET));

    public static final RegistryEntry<MenuType<OutpostMenu>> OUTPOST_BEACON =
            MENUS.register("outpost_beacon",
                    key -> new MenuType<>(OutpostMenu::new, FeatureFlags.VANILLA_SET));

    /** Since 1.10.0. */
    public static final RegistryEntry<MenuType<TradeDockMenu>> TRADE_DOCK =
            MENUS.register("trade_dock",
                    key -> new MenuType<>(TradeDockMenu::new, FeatureFlags.VANILLA_SET));

    /** Since 1.13.0. */
    public static final RegistryEntry<MenuType<OrderBoardMenu>> ORDER_BOARD =
            MENUS.register("order_board",
                    key -> new MenuType<>(OrderBoardMenu::new, FeatureFlags.VANILLA_SET));

    /** Since 2.0.0. */
    public static final RegistryEntry<MenuType<za.co.neroland.nerocolonies.menu.MineDeskMenu>> MINE_DESK =
            MENUS.register("mine_desk",
                    key -> new MenuType<>(za.co.neroland.nerocolonies.menu.MineDeskMenu::new,
                            FeatureFlags.VANILLA_SET));

    /** Since 2.0.0. */
    public static final RegistryEntry<MenuType<za.co.neroland.nerocolonies.menu.SchoolBoardMenu>> SCHOOL_BOARD =
            MENUS.register("school_board",
                    key -> new MenuType<>(za.co.neroland.nerocolonies.menu.SchoolBoardMenu::new,
                            FeatureFlags.VANILLA_SET));

    /** The Reception Desk (since 2.0.0). */
    public static final RegistryEntry<MenuType<za.co.neroland.nerocolonies.menu.ReceptionDeskMenu>> RECEPTION_DESK =
            MENUS.register("reception_desk",
                    key -> new MenuType<>(za.co.neroland.nerocolonies.menu.ReceptionDeskMenu::new,
                            FeatureFlags.VANILLA_SET));

    /** Asking for a tour at the beacon (since 2.0.0). */
    public static final RegistryEntry<MenuType<za.co.neroland.nerocolonies.menu.TourMenu>> TOUR =
            MENUS.register("tour",
                    key -> new MenuType<>(za.co.neroland.nerocolonies.menu.TourMenu::new,
                            FeatureFlags.VANILLA_SET));

    /** Since 1.14.0. */
    public static final RegistryEntry<MenuType<za.co.neroland.nerocolonies.menu.MachineTagMenu>> MACHINE_TAG =
            MENUS.register("machine_tag",
                    key -> new MenuType<>(za.co.neroland.nerocolonies.menu.MachineTagMenu::new,
                            FeatureFlags.VANILLA_SET));

    /** Since 1.16.0. */
    public static final RegistryEntry<MenuType<za.co.neroland.nerocolonies.menu.DesignBookMenu>> DESIGN_BOOK =
            MENUS.register("design_book",
                    key -> new MenuType<>(za.co.neroland.nerocolonies.menu.DesignBookMenu::new,
                            FeatureFlags.VANILLA_SET));

    private NeroColoniesMenus() {
    }

    /** Empty by design — exists so Fabric class-loads this holder from common init. */
    public static void init() {
    }
}
