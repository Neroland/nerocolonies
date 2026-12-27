package za.co.neroland.nerocolonies.menu;

import java.util.List;
import java.util.UUID;

import net.minecraft.resources.Identifier;

import za.co.neroland.nerocolonies.colony.trade.ExpeditionKind;
import za.co.neroland.nerocolonies.colony.trade.TradeLane;
import za.co.neroland.nerocolonies.colony.trade.TradeRules;
import za.co.neroland.nerocolonies.colony.trade.TradeView;

/**
 * What the Trade Dock of a gallery or demo colony shows. Since 1.10.0. Such a colony never trades and
 * stores nothing, so its dock shows a made-up example instead of an empty screen. Nothing in it can be
 * changed.
 */
public final class TradeShowcase {

    private static final String CARAVAN = "freight.nerocolonies.caravan";

    private TradeShowcase() {
    }

    public static TradeView view(UUID colony, String name) {
        UUID reef = new UUID(0L, 1L);
        UUID ridge = new UUID(0L, 2L);
        UUID hollow = new UUID(0L, 3L);
        TradeView.Lane out = new TradeView.Lane(1L, reef, "Coral Reach", TradeLane.Status.UNDER_WAY, false,
                TradeLane.DEFAULT_RESERVE, 0L, 0L, CARAVAN, List.of(order("iron_ingot", 256, 192, 0),
                        order("bread", 128, 128, 0), order("oak_log", 512, 160, 64)));
        TradeView.Lane low = new TradeView.Lane(2L, ridge, "High Ridge", TradeLane.Status.NO_SURPLUS, false,
                TradeLane.DEFAULT_RESERVE, 0L, 0L, CARAVAN, List.of(order("glass", 128, 32, 0)));
        TradeView.Lane in = new TradeView.Lane(3L, ridge, "High Ridge", TradeLane.Status.LOADING, false,
                TradeLane.DEFAULT_RESERVE, 0L, 0L, CARAVAN, List.of(order("cobblestone", 512, 384, 128)));
        return new TradeView(colony, name, false, 3, TradeRules.lanes(3, 4), TradeRules.stacks(3), false, 32, 0L,
                2_304L, 1_472L,
                List.of(new TradeView.Sister(reef, "Coral Reach", TradeView.Tie.LINKED, true),
                        new TradeView.Sister(ridge, "High Ridge", TradeView.Tie.LINKED, true),
                        new TradeView.Sister(hollow, "Quiet Hollow", TradeView.Tie.ASKS, false)),
                List.of(out, low), List.of(in),
                List.of(new TradeView.Moving(false, "Coral Reach", CARAVAN, 128, 900L, 2_400L),
                        new TradeView.Moving(true, "High Ridge", CARAVAN, 256, 1_700L, 2_000L)),
                new TradeView.Away(true, ExpeditionKind.PROSPECT, 3, 7_200L, ExpeditionKind.PROSPECT.ticks(), 0, 64,
                        List.of(true, true, false), 5L));
    }

    private static TradeView.Order order(String item, int keep, int there, int loaded) {
        return new TradeView.Order(Identifier.withDefaultNamespace(item), keep, there, loaded);
    }
}
