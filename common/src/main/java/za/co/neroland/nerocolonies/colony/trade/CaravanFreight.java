package za.co.neroland.nerocolonies.colony.trade;

import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

import za.co.neroland.nerolandcore.freight.FreightHold;
import za.co.neroland.nerolandcore.freight.FreightPlace;
import za.co.neroland.nerolandcore.freight.FreightProvider;
import za.co.neroland.nerolandcore.freight.FreightQuote;
import za.co.neroland.nerolandcore.freight.FreightStatus;
import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;

/**
 * A few Nerans on foot with a cart (since 1.10.0): the carrier every pair of colonies in one world has, so a
 * trade lane never needs another mod. The goods are in {@link ColonyTrade}'s hold, never on the cart anyone
 * sees; bad weather makes the walk longer, and nothing on the road can take them.
 */
public final class CaravanFreight implements FreightProvider {

    public static final Identifier ID = Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "caravan");

    /** Most stacks one cart takes. */
    static final int MAX_STACKS = 8;

    @Override
    public Identifier id() {
        return ID;
    }

    @Override
    public String nameKey() {
        return "freight.nerocolonies.caravan";
    }

    @Override
    public Optional<FreightQuote> quote(MinecraftServer server, FreightPlace from, FreightPlace to) {
        int far = NeroColoniesConfig.CARAVAN_MAX_DISTANCE.get();
        ServerLevel level = server.getLevel(from.dimension());
        if (far <= 0 || level == null || !from.dimension().equals(to.dimension())) {
            return Optional.empty();
        }
        double distance = flat(from.centre(), to.centre());
        if (distance > far) {
            return Optional.empty();
        }
        return Optional.of(new FreightQuote(ID, TradeRules.walkTicks(distance,
                NeroColoniesConfig.CARAVAN_SPEED.get(), level.isRaining(), level.isThundering()), MAX_STACKS));
    }

    @Override
    public OptionalLong accept(MinecraftServer server, FreightPlace from, FreightPlace to, List<ItemStack> goods) {
        Optional<FreightQuote> quote = quote(server, from, to);
        if (quote.isEmpty() || goods.size() > MAX_STACKS) {
            return OptionalLong.empty();
        }
        FreightHold hold = hold(server);
        OptionalLong number = hold.accept(from, to, goods, "");
        if (number.isPresent()) {
            long now = ColonyTrade.now(server);
            hold.depart(number.getAsLong(), now, now + quote.get().ticks(), "");
        }
        return number;
    }

    @Override
    public FreightStatus status(MinecraftServer server, long shipment) {
        return hold(server).status(shipment);
    }

    @Override
    public List<ItemStack> collect(MinecraftServer server, long shipment) {
        return hold(server).collect(shipment);
    }

    @Override
    public boolean recall(MinecraftServer server, long shipment) {
        return hold(server).recall(shipment);
    }

    static FreightHold hold(MinecraftServer server) {
        return ColonyTrade.get(server).caravans();
    }

    static double flat(BlockPos a, BlockPos b) {
        double dx = a.getX() - b.getX();
        double dz = a.getZ() - b.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }
}
