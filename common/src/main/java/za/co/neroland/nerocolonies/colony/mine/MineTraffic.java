package za.co.neroland.nerocolonies.colony.mine;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.entity.MineLiftEntity;
import za.co.neroland.nerocolonies.entity.OreCartEntity;

/** Keeps one lift in every Deep Mine whose shaft is loaded, and sends the ore carts (since 2.0.0). */
public final class MineTraffic {

    private static final int INTERVAL = 20;
    private static final double SIGHT = 40.0D;

    private static final Map<UUID, MineLiftEntity> LIFTS = new ConcurrentHashMap<>();
    private static final Map<UUID, OreCartEntity> CARTS = new ConcurrentHashMap<>();

    private MineTraffic() {
    }

    /** Called when the server stops. */
    public static void clear() {
        LIFTS.clear();
        CARTS.clear();
    }

    public static void tick(MinecraftServer server) {
        if (server.getTickCount() % INTERVAL != 0) {
            return;
        }
        List<Mine> mines = ColonyMines.get(server).all();
        if (mines.isEmpty()) {
            return;
        }
        for (Mine mine : mines) {
            Colony colony = ColonyState.get(server).colony(mine.colony());
            ServerLevel level = colony == null ? null : server.getLevel(colony.dimension());
            if (level != null && mine.surface >= MineLayout.surface().size()) {
                keep(level, mine);
            }
        }
    }

    private static void keep(ServerLevel level, Mine mine) {
        if (!level.isLoaded(mine.shaft()) || !level.areEntitiesLoaded(
                
                //? if >=26.1 {
                ChunkPos.pack(mine.shaft().getX() >> 4, mine.shaft().getZ() >> 4)
                //?} else {
                /*ChunkPos.asLong(mine.shaft().getX() >> 4, mine.shaft().getZ() >> 4)
                *///?}
        )) {
            return;
        }
        MineLiftEntity known = lift(level, mine);
        AABB shaft = new AABB(mine.shaft()).inflate(1.0D, 4.0D, 1.0D)
                .expandTowards(0.0D, -MineLayout.maxDepth(3) - 8.0D, 0.0D);
        for (MineLiftEntity lift : level.getEntitiesOfClass(MineLiftEntity.class, shaft,
                lift -> lift.belongsTo(mine.colony()))) {
            if (known == null) {
                known = lift;
            } else if (lift != known) {
                lift.ejectPassengers();
                lift.discard();
            }
        }
        if (known == null) {
            known = MineLiftEntity.create(level, mine);
            level.addFreshEntity(known);
        }
        LIFTS.put(mine.colony(), known);
    }

    /** The lift of a mine, or null while there is none. */
    @Nullable
    public static MineLiftEntity lift(ServerLevel level, Mine mine) {
        MineLiftEntity lift = LIFTS.get(mine.colony());
        return lift == null || lift.isRemoved() || lift.level() != level ? null : lift;
    }

    /** A cart with what was just dug rolls to the lift, when somebody is there to see it and the track is laid. */
    public static void cart(ServerLevel level, Mine mine, int depth, int direction) {
        OreCartEntity known = CARTS.get(mine.colony());
        if (known != null && !known.isRemoved()) {
            return;
        }
        Mine.Level there = mine.level(depth);
        if (there == null || direction < 0 || direction >= MineLayout.DIRECTIONS) {
            return;
        }
        int laid = there.laid(direction);
        if (laid <= 0) {
            return;
        }
        Vec3 far = floor(mine, MineLayout.track(depth, direction, MineLayout.reach(laid - 1)));
        Vec3 near = floor(mine, MineLayout.track(depth, direction, MineLayout.STATION + 1));
        if (level.players().stream().noneMatch(player -> player.distanceToSqr(far) < SIGHT * SIGHT)) {
            return;
        }
        OreCartEntity cart = OreCartEntity.create(level, far, near);
        level.addFreshEntity(cart);
        CARTS.put(mine.colony(), cart);
    }

    private static Vec3 floor(Mine mine, MineLayout.Cell cell) {
        return Vec3.atBottomCenterOf(mine.pos(cell));
    }
}
