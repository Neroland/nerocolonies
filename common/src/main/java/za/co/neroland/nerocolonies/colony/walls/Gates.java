package za.co.neroland.nerocolonies.colony.walls;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.block.ColonyGateBlock;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyDefence;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyPermissions;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.colony.streets.Turn;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.OreCartEntity;
import za.co.neroland.nerocolonies.entity.TradeCartEntity;
import za.co.neroland.nerocolonies.entity.TramEntity;
import za.co.neroland.nerocolonies.entity.VisitorEntity;
import za.co.neroland.nerocolonies.entity.ai.DayCycle;
import za.co.neroland.nerocolonies.platform.VersionCompat;

/**
 * What Colony Gates do (since 2.0.0). Gate blocks that touch in one plane move together; the lowest of them watches
 * for all. In a colony a gate stands open by day and shuts at night and during an alarm, and then opens by itself for
 * Nerans, members, guardian animals, trade carts, trams and ore carts. Whoever stands inside the wall is always let
 * out. Anywhere else a gate is opened and shut by hand.
 */
public final class Gates {

    private static final int MOST_BLOCKS = 25;
    private static final int WATCH = 10;
    private static final int FOLLOW = 40;
    private static final int CARTS = 12;
    private static final double MEMBERS = 5.0D;
    private static final double NERANS = 3.5D;
    private static final double OTHERS = 4.0D;
    private static final int REMEMBER = 100;

    /** Whether a place outside a gate was closed in on all sides when it was last looked at. Session only. */
    private static final Map<Long, long[]> SHUT_IN = new HashMap<>();

    private Gates() {
    }

    static void clearCaches() {
        SHUT_IN.clear();
    }

    /** Whether a gate fills this place, open or shut. */
    public static boolean is(BlockState state) {
        return state.getBlock() instanceof ColonyGateBlock;
    }

    /** All blocks of the gate at {@code pos}, the lowest first. */
    private static List<BlockPos> group(ServerLevel level, BlockPos pos, BlockState state) {
        Direction.Axis axis = state.getValue(ColonyGateBlock.FACING).getAxis();
        Direction side = state.getValue(ColonyGateBlock.FACING).getClockWise();
        List<BlockPos> out = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        Deque<BlockPos> open = new ArrayDeque<>();
        open.add(pos.immutable());
        seen.add(pos.immutable());
        while (!open.isEmpty() && out.size() < MOST_BLOCKS) {
            BlockPos at = open.poll();
            out.add(at);
            for (Direction way : new Direction[] {Direction.UP, Direction.DOWN, side, side.getOpposite()}) {
                BlockPos next = at.relative(way);
                if (seen.add(next) && level.isLoaded(next)) {
                    BlockState there = level.getBlockState(next);
                    if (is(there) && there.getValue(ColonyGateBlock.FACING).getAxis() == axis) {
                        open.add(next);
                    }
                }
            }
        }
        out.sort(java.util.Comparator.<BlockPos>comparingInt(BlockPos::getY).thenComparingInt(BlockPos::getX)
                .thenComparingInt(BlockPos::getZ));
        return out;
    }

    /** A gate block was put down. */
    public static void placed(ServerLevel level, BlockPos pos, BlockState state) {
        level.scheduleTick(pos, state.getBlock(), 2);
    }

    /** The scheduled tick of one gate block. */
    public static void tick(ServerLevel level, BlockPos pos, BlockState state) {
        List<BlockPos> group = group(level, pos, state);
        BlockPos first = group.get(0);
        MinecraftServer server = level.getServer();
        Colony colony = ColonyState.get(server).colonyAt(level.dimension(), first);
        if (colony == null || ColonyLife.isSandbox(server, colony.colonyId())) {
            set(level, group, state.getValue(ColonyGateBlock.OPEN)); // puts the grate at the top in order
            return;
        }
        if (!first.equals(pos)) {
            if (level.getBlockState(pos.above()).getBlock() == state.getBlock() == state.getValue(ColonyGateBlock.TOP)) {
                set(level, group, state.getValue(ColonyGateBlock.OPEN));
            }
            level.scheduleTick(pos, state.getBlock(), FOLLOW);
            return;
        }
        level.scheduleTick(pos, state.getBlock(), WATCH);
        boolean open = state.getValue(ColonyGateBlock.OPEN);
        set(level, group, !shut(level, colony, !open) || letsThrough(level, colony, group, state, open));
    }

    /** Whether gates are shut now: at night and while the bell rings. */
    static boolean shut(ServerLevel level, Colony colony, boolean was) {
        return NeroColoniesConfig.WALLS_ENABLED.get() && NeroColoniesConfig.GATES_CLOSE.get()
                && (Alarm.ringing(colony.colonyId()) || DayCycle.isNight(level, was));
    }

    private static boolean letsThrough(ServerLevel level, Colony colony, List<BlockPos> group, BlockState state,
            boolean open) {
        AABB gate = new AABB(group.get(0));
        for (BlockPos pos : group) {
            gate = gate.minmax(new AABB(pos));
        }
        double floor = gate.minY;
        for (Entity entity : level.getEntities((Entity) null, gate.inflate(CARTS, 2.0D, CARTS), Entity::isAlive)) {
            if (entity.isSpectator() || entity.getY() < floor - 1.5D || entity.getY() > floor + 2.5D) {
                continue;
            }
            if (open && entity instanceof LivingEntity && entity.getBoundingBox().intersects(gate)) {
                return true; // never shut on somebody
            }
            double dx = Math.max(0.0D, Math.max(gate.minX - entity.getX(), entity.getX() - gate.maxX));
            double dz = Math.max(0.0D, Math.max(gate.minZ - entity.getZ(), entity.getZ() - gate.maxZ));
            double far = Math.sqrt(dx * dx + dz * dz);
            if (entity instanceof TradeCartEntity || entity instanceof TramEntity || entity instanceof OreCartEntity) {
                return true;
            }
            if (entity instanceof ColonistEntity neran) {
                if (far <= NERANS && !neran.getNavigation().isDone()) {
                    return true;
                }
            } else if (entity instanceof VisitorEntity visitor) {
                if (far <= NERANS && !visitor.getNavigation().isDone()) {
                    return true;
                }
            } else if (entity instanceof ServerPlayer player) {
                if (far <= MEMBERS && lets(level, colony, group, state, player, far)) {
                    return true;
                }
            } else if (far <= NERANS && ColonyDefence.isGuardian(entity)) {
                return true;
            }
        }
        return false;
    }

    private static boolean lets(ServerLevel level, Colony colony, List<BlockPos> group, BlockState state,
            ServerPlayer player, double far) {
        if (ColonyPermissions.effectiveRole(player, colony).member()) {
            return true;
        }
        return far <= OTHERS && (inside(level, colony, group, state, player)
                || shutIn(level, colony, group, player.blockPosition()));
    }

    /** Whether somebody is on the colony's side of the gate. */
    private static boolean inside(ServerLevel level, Colony colony, List<BlockPos> group, BlockState state,
            Entity entity) {
        BlockPos at = group.get(group.size() / 2);
        ColonyWalls.Account account = ColonyWalls.get(level.getServer()).peek(colony.colonyId());
        WallLayout.Gate gate = account == null ? null : account.gateAt(group.get(0).asLong());
        int dx;
        int dz;
        if (gate != null) {
            dx = Turn.dx(gate.inner());
            dz = Turn.dz(gate.inner());
        } else {
            boolean alongX = state.getValue(ColonyGateBlock.FACING).getAxis() == Direction.Axis.Z;
            dx = alongX ? 0 : colony.beaconPos().getX() >= at.getX() ? 1 : -1;
            dz = alongX ? colony.beaconPos().getZ() >= at.getZ() ? 1 : -1 : 0;
        }
        return (entity.getX() - at.getX() - 0.5D) * dx + (entity.getZ() - at.getZ() - 0.5D) * dz > 0.0D;
    }

    /** Whether a place outside the gate has no other way out of the claim. */
    private static boolean shutIn(ServerLevel level, Colony colony, List<BlockPos> group, BlockPos at) {
        long key = group.get(0).asLong();
        long now = level.getGameTime();
        long[] known = SHUT_IN.get(key);
        if (known == null || now < known[0] || now - known[0] > REMEMBER) {
            ColonyWalls.Account account = ColonyWalls.get(level.getServer()).peek(colony.colonyId());
            boolean in = false;
            if (account != null) {
                Set<Long> blocked = new HashSet<>(account.blocked());
                for (BlockPos pos : group) {
                    blocked.add(za.co.neroland.nerocolonies.colony.Paths.pack(pos.getX(), pos.getZ()));
                }
                in = WallRules.shutIn(Walls.claim(colony), blocked, at.getX(), at.getZ());
            }
            known = new long[] {now, in ? 1L : 0L};
            if (SHUT_IN.size() > 256) {
                SHUT_IN.clear();
            }
            SHUT_IN.put(key, known);
        }
        return known[1] == 1L;
    }

    private static void set(ServerLevel level, List<BlockPos> group, boolean open) {
        boolean moved = false;
        for (BlockPos pos : group) {
            BlockState state = level.getBlockState(pos);
            BlockState want = state.setValue(ColonyGateBlock.OPEN, open)
                    .setValue(ColonyGateBlock.TOP, !is(level.getBlockState(pos.above())));
            if (want != state) {
                moved |= state.getValue(ColonyGateBlock.OPEN) != open;
                level.setBlock(pos, want, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
        if (moved) {
            level.playSound(null, group.get(group.size() / 2),
                    open ? SoundEvents.FENCE_GATE_OPEN : SoundEvents.FENCE_GATE_CLOSE, SoundSource.BLOCKS, 1.0F, 0.6F);
        }
    }

    /** Somebody used a gate. */
    public static void used(ServerLevel level, BlockPos pos, BlockState state, ServerPlayer player) {
        List<BlockPos> group = group(level, pos, state);
        boolean open = state.getValue(ColonyGateBlock.OPEN);
        Colony colony = ColonyState.get(level.getServer()).colonyAt(level.dimension(), pos);
        if (colony == null || ColonyLife.isSandbox(level.getServer(), colony.colonyId())) {
            AABB gate = new AABB(group.get(0));
            for (BlockPos block : group) {
                gate = gate.minmax(new AABB(block));
            }
            if (!open || level.getEntitiesOfClass(LivingEntity.class, gate, LivingEntity::isAlive).isEmpty()) {
                set(level, group, !open);
            }
        } else if (open) {
            VersionCompat.overlayMessage(player, Component.translatable("message.nerocolonies.gate.by_itself"));
        } else if (lets(level, colony, group, state, player, 0.0D)) {
            set(level, group, true);
        } else {
            VersionCompat.overlayMessage(player, Component.translatable(Alarm.ringing(colony.colonyId())
                    ? "message.nerocolonies.gate.alarm" : "message.nerocolonies.gate.night"));
        }
        level.scheduleTick(pos, state.getBlock(), WATCH);
    }

    /** Whether the gate at a place stands open, for the checks that watch it. */
    @Nullable
    public static Boolean open(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return is(state) ? state.getValue(ColonyGateBlock.OPEN) : null;
    }
}
