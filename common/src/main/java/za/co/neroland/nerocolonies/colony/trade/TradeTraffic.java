package za.co.neroland.nerocolonies.colony.trade;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.freight.FreightHold;
import za.co.neroland.nerolandcore.freight.FreightPlace;
import za.co.neroland.nerolandcore.freight.FreightState;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.colony.walls.Walls;
import za.co.neroland.nerocolonies.entity.TradeCartEntity;

/**
 * Shows caravans and expeditions on the road (since 1.10.0). A cart is only a picture: its place follows from
 * the clock, it exists only in loaded chunks with a player near, it is never saved, and nothing depends on it.
 */
public final class TradeTraffic {

    /** How near a player has to be for a cart to be shown. */
    private static final double SIGHT = 96.0D;

    /** How far carts drive straight out of a dock before they turn. */
    private static final int LANE = 12;

    /** How long a party is seen leaving, and coming home. */
    private static final long PARTY_TICKS = 300L;

    private static final double PARTY_PACE = 0.2D;

    /** The widest step aside round something in the way, in blocks. */
    private static final int ASIDE = 6;

    private static final class Cart {
        private TradeCartEntity entity;
        private double aside;
        private double y;
        private long seen;

        Cart(TradeCartEntity entity) {
            this.entity = entity;
        }
    }

    /** Carts on show: caravans by their number, parties by the negative of theirs. Session memory. */
    private static final Map<Long, Cart> CARTS = new HashMap<>();

    private TradeTraffic() {
    }

    /** Called at the end of every server tick. */
    public static void tick(@Nullable MinecraftServer server) {
        if (server == null) {
            return;
        }
        ColonyTrade store = ColonyTrade.get(server);
        long now = ColonyTrade.now(server);
        FreightHold hold = store.caravans();
        if (!hold.isEmpty()) {
            if (now % 20L == 0L) {
                hold.tick(now);
            }
            for (FreightHold.Shipment caravan : hold.shipments()) {
                if (caravan.state() == FreightState.MOVING) {
                    caravan(server, store, caravan, now);
                }
            }
        }
        for (ColonyTrade.Account account : store.accounts()) {
            for (Expedition trip : account.expeditions) {
                party(server, account, trip, now);
            }
        }
        CARTS.values().removeIf(cart -> now - cart.seen > 40L || cart.entity.isRemoved());
    }

    private static void caravan(MinecraftServer server, ColonyTrade store, FreightHold.Shipment caravan, long now) {
        ServerLevel level = server.getLevel(caravan.from().dimension());
        if (level == null || level.players().isEmpty()) {
            return;
        }
        Vec3[] road = road(server, end(server, store, caravan.from()), end(server, store, caravan.to()));
        double span = Math.max(1.0D, caravan.arrives() - caravan.departed());
        double part = clamp((now - caravan.departed()) / span, 0.0D, 1.0D);
        int load = TradeRules.pile(caravan.goods().size(), CaravanFreight.MAX_STACKS);
        show(level, caravan.number(), road, part * length(road), false, 2, load, now);
    }

    private static void party(MinecraftServer server, ColonyTrade.Account account, Expedition trip, long now) {
        ColonyTrade.Dock dock = account.dock;
        long out = now - trip.departed();
        long left = trip.returns() - now;
        if (dock == null || left <= 0L || (out > PARTY_TICKS && left > PARTY_TICKS)) {
            return;
        }
        ServerLevel level = server.getLevel(dock.dimension());
        if (level == null || level.players().isEmpty()) {
            return;
        }
        Vec3 start = Vec3.atBottomCenterOf(dock.pos().relative(dock.facing(), 3));
        Vec3 gate = Vec3.atBottomCenterOf(dock.pos().relative(dock.facing(), LANE));
        double angle = Math.toRadians(dock.facing().toYRot() + (trip.id() * 47L) % 90L - 45.0D);
        Vec3 far = gate.add(-Math.sin(angle) * 80.0D, 0.0D, Math.cos(angle) * 80.0D);
        boolean leaving = out <= PARTY_TICKS;
        Colony home = ColonyState.get(server).colonyAt(dock.dimension(), dock.pos());
        List<Vec3> way = new ArrayList<>(List.of(start, gate));
        if (home != null) {
            way = through(server, home, start, gate, far);
        }
        way.add(far);
        if (!leaving) {
            Collections.reverse(way);
        }
        Vec3[] road = way.toArray(Vec3[]::new);
        double along = leaving ? out * PARTY_PACE : length(road) - left * PARTY_PACE;
        show(level, -trip.id(), road, along, true, trip.party().size(), leaving ? 1 : 3, now);
    }

    /** The way from a dock to the edge of its colony, as far as the last point. */
    private record End(Vec3 dock, Vec3 gate, @Nullable Colony colony) {
    }

    /** From a dock over the end of its lane towards a far place, through the gates of the colony's walls. */
    private static List<Vec3> through(MinecraftServer server, Colony colony, Vec3 dock, Vec3 lane, Vec3 far) {
        List<Vec3> out = new ArrayList<>();
        out.add(dock);
        List<Vec3> first = Walls.via(server, colony, dock, lane);
        out.addAll(first);
        if (first.isEmpty()) {
            out.add(lane); // a wall between the dock and the end of its lane: on from the gate instead
        }
        out.addAll(Walls.via(server, colony, out.get(out.size() - 1), far));
        return out;
    }

    private static End end(MinecraftServer server, ColonyTrade store, FreightPlace place) {
        Colony colony = ColonyState.get(server).colonyAt(place.dimension(), place.centre());
        ColonyTrade.Account account = colony == null ? null : store.peek(colony.colonyId());
        ColonyTrade.Dock dock = account == null ? null : account.dock;
        if (dock == null) {
            Vec3 middle = Vec3.atBottomCenterOf(place.centre().relative(Direction.SOUTH, 3));
            return new End(middle, middle, colony);
        }
        return new End(Vec3.atBottomCenterOf(dock.pos().relative(dock.facing(), 3)),
                Vec3.atBottomCenterOf(dock.pos().relative(dock.facing(), LANE)), colony);
    }

    private static Vec3[] road(MinecraftServer server, End from, End to) {
        List<Vec3> out = way(server, from, to.gate());
        List<Vec3> back = way(server, to, out.get(out.size() - 1));
        Collections.reverse(back);
        out.addAll(back);
        return out.toArray(Vec3[]::new);
    }

    private static List<Vec3> way(MinecraftServer server, End end, Vec3 far) {
        return end.colony() == null ? new ArrayList<>(List.of(end.dock(), end.gate()))
                : through(server, end.colony(), end.dock(), end.gate(), far);
    }

    private static double length(Vec3[] road) {
        double sum = 0.0D;
        for (int i = 1; i < road.length; i++) {
            sum += flat(road[i - 1], road[i]);
        }
        return sum;
    }

    private static double flat(Vec3 a, Vec3 b) {
        double dx = a.x - b.x;
        double dz = a.z - b.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    private static void show(ServerLevel level, long key, Vec3[] road, double along, boolean party, int walkers,
            int load, long now) {
        // Where on the road.
        double left = along;
        Vec3 a = road[0];
        Vec3 b = road[1];
        for (int i = 1; i < road.length; i++) {
            a = road[i - 1];
            b = road[i];
            double leg = flat(a, b);
            if (left <= leg || i == road.length - 1) {
                break;
            }
            left -= leg;
        }
        double leg = Math.max(0.001D, flat(a, b));
        double part = clamp(left / leg, 0.0D, 1.0D);
        double x = Mth.lerp(part, a.x, b.x);
        double z = Mth.lerp(part, a.z, b.z);
        BlockPos at = BlockPos.containing(x, a.y, z);
        if (!level.isLoaded(at) || !seen(level, x, z)) {
            return;
        }
        double dx = (b.x - a.x) / leg;
        double dz = (b.z - a.z) / leg;
        Cart cart = CARTS.get(key);
        boolean fresh = cart == null || cart.entity.isRemoved() || cart.entity.level() != level;
        double near = fresh ? Double.NaN : cart.y;
        double endY = part < 0.5D ? a.y : b.y;
        double fromEnd = Math.min(left, leg - left);
        double wanted = Double.isNaN(near) ? (fromEnd < 16.0D ? endY : surface(level, x, z)) : near;
        // Round whatever stands in the way: the nearest line beside the road that stays level.
        double aside = 0.0D;
        double y = Double.NaN;
        for (int step = 0; step <= ASIDE * 2 && Double.isNaN(y); step++) {
            double offset = (step + 1) / 2 * (step % 2 == 0 ? 1.0D : -1.0D);
            double ground = ground(level, x - dz * offset, z + dx * offset, wanted);
            if (!Double.isNaN(ground)) {
                y = ground;
                aside = offset;
            }
        }
        if (Double.isNaN(y)) {
            y = surface(level, x, z);
        }
        if (fresh) {
            TradeCartEntity entity = TradeCartEntity.create(level, party, walkers, load);
            if (entity == null) {
                return;
            }
            cart = new Cart(entity);
            cart.aside = aside;
            cart.y = y;
        }
        cart.aside += clamp(aside - cart.aside, -0.12D, 0.12D);
        cart.y += clamp(y - cart.y, -0.25D, 0.25D);
        cart.seen = now;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        cart.entity.moveAlong(new Vec3(x - dz * cart.aside, cart.y, z + dx * cart.aside), yaw);
        if (fresh) {
            level.addFreshEntity(cart.entity);
            CARTS.put(key, cart);
        } else {
            cart.entity.setLoad(load);
        }
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static boolean seen(ServerLevel level, double x, double z) {
        for (ServerPlayer player : level.players()) {
            double dx = player.getX() - x;
            double dz = player.getZ() - z;
            if (dx * dx + dz * dz < SIGHT * SIGHT) {
                return true;
            }
        }
        return false;
    }

    /** The floor at most one and a half blocks above or four below {@code near} with room to walk, or NaN. */
    private static double ground(ServerLevel level, double x, double z, double near) {
        BlockPos top = BlockPos.containing(x, near + 1.5D, z);
        if (!level.isLoaded(top)) {
            return Double.NaN;
        }
        for (int down = 0; down <= 5; down++) {
            BlockPos pos = top.below(down);
            BlockState floor = level.getBlockState(pos.below());
            boolean water = !floor.getFluidState().isEmpty();
            double height = water ? 1.0D : floor.getCollisionShape(level, pos.below()).isEmpty() ? 0.0D
                    : floor.getCollisionShape(level, pos.below()).max(Direction.Axis.Y);
            if (height > 0.0D && height <= 1.0D && open(level, pos) && open(level, pos.above())) {
                return pos.getY() - 1.0D + height;
            }
        }
        return Double.NaN;
    }

    private static boolean open(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty();
    }

    private static double surface(ServerLevel level, double x, double z) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z));
    }

    /** Clears session memory. Called when the server stops. */
    public static void clearCaches() {
        CARTS.clear();
    }
}
