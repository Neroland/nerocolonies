package za.co.neroland.nerocolonies.colony.visitors;

import java.lang.reflect.Field;
import java.util.List;
import java.util.UUID;

import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyConstruction;
import za.co.neroland.nerocolonies.colony.trade.ColonyTrade;

/** DEV ONLY: lets the visitor check hurry a stay along. */
public final class VisitorsAccess {

    private VisitorsAccess() {
    }

    public static int innLevel(ServerLevel level, Colony colony) {
        return Inn.level(level, colony);
    }

    /** Takes the Inn off the list of finished buildings, to put the next level in its place. */
    public static void dropInn(ColonyConstruction.Plan plan) {
        try {
            Field field = ColonyConstruction.Plan.class.getDeclaredField("structures");
            field.setAccessible(true);
            ((List<?>) field.get(plan)).removeIf(one -> ((ColonyConstruction.Structure) one).blueprint().getPath()
                    .startsWith("inn"));
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** Makes the first guest ask to move in. */
    public static UUID ask(MinecraftServer server, UUID colony, Identifier trade) {
        Guest guest = ColonyVisitors.get(server).peek(colony).guests.get(0);
        guest.joy = 92;
        guest.asked = true;
        guest.asks = trade;
        guest.leaves = ColonyTrade.now(server) + VisitorRules.WAITS;
        return guest.id;
    }

    /** Whether the colony could take somebody in now. */
    public static boolean bedFree(ServerLevel level, Colony colony) {
        return VisitorCycle.bedFree(level, colony);
    }

    /** Ends the stay of a guest and lets it enjoy it. */
    public static UUID leave(MinecraftServer server, UUID colony) {
        Guest guest = ColonyVisitors.get(server).peek(colony).guests.get(0);
        guest.asked = true;
        guest.leaves = ColonyTrade.now(server);
        return guest.id;
    }

    public static boolean here(MinecraftServer server, UUID colony, UUID guest) {
        return ColonyVisitors.get(server).peek(colony).guest(guest) != null;
    }

    /** The number the commands know a guest by. */
    public static int row(MinecraftServer server, UUID colony, UUID guest) {
        return ColonyVisitors.get(server).peek(colony).guests.stream().map(Guest::id).toList().indexOf(guest) + 1;
    }

    /** Guests, and the visits they have made. */
    public static int[] visits(MinecraftServer server, UUID colony) {
        List<Guest> guests = ColonyVisitors.get(server).peek(colony).guests;
        return new int[] {guests.size(), guests.stream().mapToInt(Guest::total).sum()};
    }

    /** Everybody feels like going out again at once. */
    public static void hurry(MinecraftServer server, UUID colony) {
        long now = ColonyTrade.now(server);
        ColonyVisitors.get(server).peek(colony).guests.forEach(guest -> {
            guest.next = Math.min(guest.next, now);
            guest.visits = 0;
        });
    }
}
