package za.co.neroland.nerocolonies.colony.visitors;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyBuildings;
import za.co.neroland.nerocolonies.colony.trade.ColonyTrade;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.AttractionDefinition;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.content.ProfessionDefinition;
import za.co.neroland.nerocolonies.entity.VisitorEntity;

/**
 * What the Reception Desk shows (since 2.0.0), for its screen, the commands and the companion app. Text is language
 * keys. There is no player in it.
 *
 * @param manage  whether the viewer may decide who moves in
 * @param enabled whether visitors are switched on on this server
 * @param level   the level of the Inn, 0 without one
 * @param room    how many guests it has room for
 * @param host    whether the colony has an Innkeeper
 * @param money   whether visitors pay in coins here
 * @param till    coins still to be paid out, or to become goods
 * @param bed     whether there is a bed for a new Neran
 */
public record InnView(String name, boolean manage, boolean enabled, int level, int room, boolean host, int fame,
        InnPolicy policy, boolean money, int till, long coins, long parcels, int came, int stayed, boolean bed,
        List<Row> guests, List<Sight> sights) {

    public static final int MAX_GUESTS = 16;
    public static final int MAX_SIGHTS = 64;

    /**
     * One guest.
     *
     * @param guest a number for this guest, to answer with
     * @param doing the end of a {@code visitor.nerocolonies.does} key, or empty
     * @param hours hours of game time until it goes home
     * @param asks  the trade it would bring, or empty while it does not ask to move in
     * @param skill the level it has in that trade
     */
    public record Row(int guest, String name, VisitorKind kind, VisitorWay way, String doing, int joy, int hours,
            String asks, Identifier icon, int skill) {
    }

    /** One kind of building visitors like, at its best level. */
    public record Sight(String name, AttractionDefinition.Does does, int joy, int coins) {
    }

    private static final Identifier NOTHING = Identifier.withDefaultNamespace("writable_book");

    public InnView {
        guests = List.copyOf(guests);
        sights = List.copyOf(sights);
    }

    public static InnView of(ServerLevel level, Colony colony, boolean manage) {
        int inn = Inn.level(level, colony);
        ColonyVisitors.Account account = ColonyVisitors.get(level.getServer()).peek(colony.colonyId());
        if (account == null) {
            account = new ColonyVisitors.Account(colony.colonyId());
        }
        long now = ColonyTrade.now(level.getServer());
        Map<Identifier, ProfessionDefinition> trades = ColonyDefinitions.professionsForServer(level.getServer());
        List<Row> guests = new ArrayList<>();
        for (Guest guest : account.guests) {
            VisitorEntity body = VisitorCycle.body(level, guest.id);
            ProfessionDefinition trade = guest.asks == null ? null : trades.get(guest.asks);
            guests.add(new Row(guest.number(), guest.name, guest.kind, guest.way, body == null ? "" : body.doing(),
                    guest.joy, (int) Math.clamp((guest.leaves - now + 999L) / 1_000L, 0L, 999L),
                    trade == null ? "" : trade.nameKey(), icon(trade),
                    trade == null ? 0 : VisitorRules.skill(guest.kind, trade.maxLevel())));
        }
        return new InnView(colony.name(), manage, NeroColoniesConfig.VISITORS.get(), inn, VisitorRules.room(inn),
                VisitorCycle.host(level, colony), account.fame, account.policy, VisitorTakings.money(colony),
                account.till, account.coins, account.parcels, account.came, account.stayed,
                VisitorCycle.bedFree(level, colony), guests, sights(level, colony));
    }

    private static List<Sight> sights(ServerLevel level, Colony colony) {
        Map<String, Sight> best = new LinkedHashMap<>();
        for (ColonyBuildings.Placed placed : ColonyBuildings.placed(level, colony)) {
            AttractionDefinition attraction = ColonyDefinitions.attraction(placed.blueprint().id());
            if (attraction != null) {
                int rank = Math.max(1, placed.blueprint().level());
                best.merge(placed.blueprint().nameKey(), new Sight(placed.blueprint().nameKey(), attraction.does(),
                        VisitorRules.joy(attraction.joy(), rank, false, false, false),
                        VisitorRules.coins(attraction.coins(), rank, 100, Integer.MAX_VALUE)),
                        (one, two) -> one.joy >= two.joy ? one : two);
            }
        }
        return best.values().stream().sorted(Comparator.comparingInt(Sight::joy).reversed()).limit(MAX_SIGHTS)
                .toList();
    }

    private static Identifier icon(@Nullable ProfessionDefinition trade) {
        Item tool = trade == null ? null : trade.toolItem();
        if (tool != null && tool != Items.AIR) {
            return BuiltInRegistries.ITEM.getKey(tool);
        }
        return trade == null || trade.stations().isEmpty() ? NOTHING : trade.stations().get(0);
    }

    /** What the desk of a gallery colony shows: nobody in particular. */
    public static InnView exhibit(String name) {
        String smith = "profession.nerocolonies.toolsmith";
        String who = Guest.NAME_KEYS;
        String building = "blueprint.nerocolonies.";
        return new InnView(name, false, true, 3, 8, true, 46, InnPolicy.ASK, true, 12, 1_240L, 0L, 31, 4, true,
                List.of(new Row(1, who + 5, VisitorKind.ARTISAN, VisitorWay.TRAM, "rest", 88, 40, smith,
                                Identifier.withDefaultNamespace("iron_pickaxe"), 4),
                        new Row(2, who + 11, VisitorKind.MERCHANT, VisitorWay.CART, "shop", 64, 30, "", NOTHING, 0),
                        new Row(3, who + 17, VisitorKind.SCHOLAR, VisitorWay.FOOT, "see", 57, 52, "", NOTHING, 0),
                        new Row(4, who + 23, VisitorKind.TRAVELLER, VisitorWay.CARRIER, "eat", 41, 20, "", NOTHING,
                                0)),
                List.of(new Sight(building + "canteen", AttractionDefinition.Does.EAT, 9, 6),
                        new Sight(building + "market_square", AttractionDefinition.Does.SHOP, 8, 10)));
    }
}
