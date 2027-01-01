package za.co.neroland.nerocolonies.colony.walls;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.block.ColonyGateBlock;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyConstruction;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.colony.ColonyStyles;
import za.co.neroland.nerocolonies.colony.Construction;
import za.co.neroland.nerocolonies.colony.MakeRoom;
import za.co.neroland.nerocolonies.colony.PathWork;
import za.co.neroland.nerocolonies.colony.WorkSiteWork;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.content.ColonyStyle;
import za.co.neroland.nerocolonies.content.ItemTarget;
import za.co.neroland.nerocolonies.registry.NeroColoniesBlocks;

/**
 * Laying the blocks of walls and taking them down (since 2.0.0). One block at a time, by a Builder
 * ({@link #layByHand}) or by the colony cycle when no Builder did. Every land rule is asked again for every block.
 * The new block is paid for first; the old one goes back into storage.
 */
public final class WallWork {

    private static final int SCAN = 96;
    private static final int TALLEST_TREE = 24;

    /** When a Builder last changed a block for each colony, in game time. Session only. */
    private static final Map<UUID, Long> HAND_LAID = new ConcurrentHashMap<>();

    /** How often Builders try blocks again that they could not get to, when the cycle lays none (ticks). */
    private static final long FAR_AGAIN = 6000L;

    /** Blocks no Builder could get to, left to the colony cycle. Session only. */
    private static final Map<UUID, Set<Long>> FAR = new ConcurrentHashMap<>();

    private WallWork() {
    }

    enum Outcome {
        LAID,
        /** Not yet: nothing in store, somebody in the way or the chunk is away. */
        WAIT,
        /** The place does not pass the rules. */
        DROP,
        /** It stands there already. */
        DONE
    }

    static void forget(UUID colony) {
        HAND_LAID.remove(colony);
        FAR.remove(colony);
    }

    static void clearCaches() {
        HAND_LAID.clear();
        FAR.clear();
    }

    // --- looks and costs ----------------------------------------------------------

    /** A plain block in the colony's style. */
    private static Block styled(MinecraftServer server, UUID colony, String path) {
        Identifier id = Identifier.withDefaultNamespace(path);
        Identifier style = ColonyStyles.styleOf(server, colony);
        if (style != null) {
            ColonyStyle found = ColonyDefinitions.stylesForServer(server).get(style);
            Identifier swapped = found == null ? null : found.blocks().get(id);
            if (swapped != null && BuiltInRegistries.BLOCK.containsKey(swapped)) {
                id = swapped;
            }
        }
        return BuiltInRegistries.BLOCK.getValue(id);
    }

    /** The plain block a piece is made of before the colony's style changes it, or null when no style does. */
    @Nullable
    private static String plain(WallPiece piece) {
        boolean wood = piece.grade() == WallGrade.WOOD;
        if (piece.grade() == WallGrade.ALLOY) {
            return null;
        }
        return switch (piece.part()) {
            case BODY, MERLON, FILL, LEG -> wood ? "spruce_log" : "stone_bricks";
            case CRENEL -> wood ? "spruce_slab" : "stone_brick_slab";
            case STEP -> wood ? "spruce_stairs" : "stone_brick_stairs";
            case POST -> wood ? "spruce_fence" : "stone_brick_wall";
            case WALK, ROOF -> "spruce_planks";
            default -> null;
        };
    }

    private static Block blockFor(MinecraftServer server, UUID colony, WallPiece piece) {
        String plain = plain(piece);
        if (plain != null) {
            return piece.part() == WallPart.POST && piece.grade() == WallGrade.WOOD
                    ? WorkSiteWork.fenceBlock(server, colony) : styled(server, colony, plain);
        }
        return switch (piece.part()) {
            case BODY, MERLON, FILL, LEG -> NeroColoniesBlocks.ALLOY_WALL.get();
            case CRENEL -> Blocks.DEEPSLATE_TILE_SLAB;
            case STEP -> Blocks.DEEPSLATE_TILE_STAIRS;
            case POST -> Blocks.DEEPSLATE_TILE_WALL;
            case WALK, ROOF -> Blocks.DEEPSLATE_TILES;
            case LADDER -> Blocks.LADDER;
            case LAMP -> Blocks.LANTERN;
            case GATE -> NeroColoniesBlocks.COLONY_GATE.get();
        };
    }

    static BlockState stateFor(MinecraftServer server, UUID colony, WallPiece piece) {
        BlockState state = blockFor(server, colony, piece).defaultBlockState();
        Direction facing = Direction.from2DDataValue(piece.turn());
        return switch (piece.part()) {
            case STEP -> state.hasProperty(StairBlock.FACING) ? state.setValue(StairBlock.FACING, facing) : state;
            case LADDER -> state.setValue(LadderBlock.FACING, facing);
            case LAMP -> state.setValue(LanternBlock.HANGING, true);
            case GATE -> state.setValue(ColonyGateBlock.FACING, facing).setValue(ColonyGateBlock.OPEN, true);
            default -> state;
        };
    }

    private static ItemTarget item(String path, int count) {
        return new ItemTarget(Optional.of(Identifier.withDefaultNamespace(path)), Optional.empty(), count);
    }

    private static ItemTarget tag(String path, int count) {
        return new ItemTarget(Optional.empty(), Optional.of(Identifier.withDefaultNamespace(path)), count);
    }

    private static final ItemTarget STONE = new ItemTarget(Optional.empty(),
            Optional.of(Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "wall_stone")), 1);

    /** The ways to pay for a block, the block itself first and its raw materials after it. */
    private static List<List<ItemTarget>> prices(Block block, WallPiece piece) {
        List<List<ItemTarget>> out = new ArrayList<>();
        ItemTarget own = WorkSiteWork.itemFor(block);
        if (own != null) {
            out.add(List.of(own));
        }
        boolean wood = piece.grade() == WallGrade.WOOD;
        switch (piece.part()) {
            case BODY, MERLON, FILL, LEG -> {
                if (wood) {
                    out.add(List.of(tag("logs", 1)));
                    out.add(List.of(tag("planks", 4)));
                } else if (piece.grade() == WallGrade.STONE) {
                    out.add(List.of(STONE));
                }
            }
            case CRENEL, STEP, POST -> out.add(List.of(wood ? tag("planks", 1) : STONE));
            case WALK, ROOF -> out.add(List.of(piece.grade() == WallGrade.ALLOY ? STONE : tag("planks", 1)));
            case LADDER -> out.add(List.of(tag("planks", 1)));
            case LAMP -> out.add(List.of(item("iron_ingot", 1), item("torch", 1)));
            case GATE -> out.add(List.of(tag("planks", 2), item("iron_ingot", 1)));
            default -> { }
        }
        return out;
    }

    @Nullable
    private static List<ItemTarget> payable(MinecraftServer server, UUID colony, WallPiece piece) {
        for (List<ItemTarget> price : prices(blockFor(server, colony, piece), piece)) {
            if (ColonyStorage.hasAll(server, colony, price)) {
                return price;
            }
        }
        return null;
    }

    /** What the next waiting block lacks, for the screens, or null when nothing lacks. */
    @Nullable
    static ItemTarget lacking(MinecraftServer server, UUID colony, ColonyWalls.Account account) {
        int looked = 0;
        for (WallPiece piece : account.queue.values()) {
            if (++looked > SCAN) {
                break;
            }
            if (payable(server, colony, piece) == null) {
                List<List<ItemTarget>> prices = prices(blockFor(server, colony, piece), piece);
                for (ItemTarget target : prices.get(prices.size() > 1 ? 1 : 0)) {
                    if (ColonyStorage.count(server, colony, target) < target.count()) {
                        return target;
                    }
                }
            }
        }
        return null;
    }

    // --- the one write path ---------------------------------------------------------

    /**
     * Whether a block is the one the colony laid for a piece, in any style: the colony's style may have changed
     * since. Anything else there was put by a player and is left alone.
     */
    static boolean matches(MinecraftServer server, UUID colony, BlockState state, WallPiece piece) {
        if (state.is(blockFor(server, colony, piece))) {
            return true;
        }
        String plain = plain(piece);
        if (plain == null) {
            return false;
        }
        Identifier here = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        Identifier id = Identifier.withDefaultNamespace(plain);
        if (id.equals(here) || piece.part() == WallPart.POST && piece.grade() == WallGrade.WOOD
                && state.getBlock() instanceof FenceBlock) {
            return true;
        }
        for (ColonyStyle style : ColonyDefinitions.stylesForServer(server).values()) {
            if (here.equals(style.blocks().get(id))) {
                return true;
            }
        }
        return false;
    }

    /** Whether a log stands in a tree that grew: leaves that nobody placed hang round the top of its trunk. */
    static boolean grown(ServerLevel level, BlockPos pos) {
        BlockPos.MutableBlockPos top = pos.mutable();
        for (int step = 0; step < TALLEST_TREE && level.getBlockState(top).is(BlockTags.LOGS); step++) {
            top.move(Direction.UP);
        }
        for (BlockPos near : BlockPos.betweenClosed(top.offset(-2, -3, -2), top.offset(2, 1, 2))) {
            BlockState state = level.getBlockState(near);
            if (state.getBlock() instanceof LeavesBlock && !state.getValue(LeavesBlock.PERSISTENT)) {
                return true;
            }
        }
        return false;
    }

    /** Whether a wall may take the place of a block: air, plants and the trunk of an ordinary tree. */
    static boolean mayClear(ServerLevel level, BlockPos pos) {
        if (WorkSiteWork.mayTake(level, pos)) {
            return true;
        }
        BlockState state = level.getBlockState(pos);
        return state.is(BlockTags.LOGS) && !Construction.offLimits(state) && !state.hasBlockEntity()
                && grown(level, pos);
    }

    static Outcome place(ServerLevel level, Colony colony, ColonyWalls.Account account, WallPiece piece,
            List<ColonyConstruction.PlotRect> areas) {
        MinecraftServer server = level.getServer();
        UUID id = colony.colonyId();
        BlockPos pos = piece.at();
        if (!level.isLoaded(pos)) {
            return Outcome.WAIT;
        }
        if (!colony.contains(pos) || PathWork.insideAreas(areas, pos.getX(), pos.getZ())
                || Construction.insideActiveSite(server, id, pos)) {
            return Outcome.DROP;
        }
        BlockState now = level.getBlockState(pos);
        BlockState want = stateFor(server, id, piece);
        if (now.is(want.getBlock()) && (piece.part() != WallPart.STEP || now.getValue(StairBlock.FACING)
                == want.getValue(StairBlock.FACING)) && !(piece.part() == WallPart.BODY && grown(level, pos))) {
            return Outcome.DONE;
        }
        if (Construction.offLimits(now) || now.hasBlockEntity()) {
            return Outcome.DROP;
        }
        WallPiece old = account.built.get(piece.pos());
        boolean ours = old != null && matches(server, id, now, old);
        if (!ours && !mayClear(level, pos)) {
            return Outcome.DROP;
        }
        if (piece.part() != WallPart.LADDER && Construction.occupied(level, pos)) {
            MakeRoom.at(level, pos, null);
            return Outcome.WAIT;
        }
        if (piece.part().hangs() && !want.canSurvive(level, pos)) {
            return Outcome.WAIT;
        }
        List<ItemTarget> price = payable(server, id, piece);
        if (price == null || !ColonyStorage.consume(server, id, price)) {
            return Outcome.WAIT;
        }
        if (!ours && now.is(BlockTags.LOGS)) {
            BlockPos.MutableBlockPos trunk = pos.mutable().move(Direction.UP);
            for (int step = 0; step < TALLEST_TREE && mayClear(level, trunk)
                    && level.getBlockState(trunk).is(BlockTags.LOGS); step++) {
                clear(level, colony, trunk.immutable());
                trunk.move(Direction.UP);
            }
        }
        clear(level, colony, pos);
        level.setBlock(pos, Block.updateFromNeighbourShapes(want, level, pos), Block.UPDATE_ALL);
        if (piece.part() == WallPart.GATE) {
            level.scheduleTick(pos, want.getBlock(), 10);
        }
        return Outcome.LAID;
    }

    private static void clear(ServerLevel level, Colony colony, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!state.isAir()) {
            Construction.breakToStorage(level, colony, pos, state);
        }
    }

    /** Takes a block of a wall down into storage; false when it has to wait. */
    private static boolean takeDown(ServerLevel level, Colony colony, ColonyWalls.Account account, WallPiece piece) {
        BlockPos pos = piece.at();
        if (!level.isLoaded(pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        if (colony.contains(pos) && matches(level.getServer(), colony.colonyId(), state, piece) && !Construction.offLimits(state)
                && !Construction.insideActiveSite(level.getServer(), colony.colonyId(), pos)) {
            clear(level, colony, pos);
        }
        account.built.remove(piece.pos());
        account.down.remove(piece.pos());
        return true;
    }

    // --- Builders -----------------------------------------------------------------------

    /** The next block a Builder can lay or take down now, or null. {@link #layByHand} asks every rule again. */
    @Nullable
    public static BlockPos next(ServerLevel level, Colony colony) {
        MinecraftServer server = level.getServer();
        if (!Walls.mayWork(level, colony) || Alarm.ringing(colony.colonyId())) {
            return null;
        }
        ColonyWalls.Account account = ColonyWalls.get(server).peek(colony.colonyId());
        if (account == null) {
            return null;
        }
        Set<Long> far = FAR.getOrDefault(colony.colonyId(), Set.of());
        for (WallPiece piece : account.down.values()) {
            if (!far.contains(piece.pos()) && level.isLoaded(piece.at())) {
                return piece.at();
            }
        }
        Map<Integer, Boolean> stocked = new HashMap<>();
        int looked = 0;
        for (WallPiece piece : account.queue.values()) {
            if (++looked > SCAN) {
                break;
            }
            if (far.contains(piece.pos()) || !level.isLoaded(piece.at())) {
                continue;
            }
            if (stocked.computeIfAbsent(piece.part().ordinal() * 8 + piece.grade().ordinal(),
                    key -> payable(server, colony.colonyId(), piece) != null)) {
                return piece.at();
            }
        }
        return null;
    }

    /** Where a Builder stands to work on a block: on the ground beside the wall, on the side it is on already. */
    public static BlockPos foot(ServerLevel level, Colony colony, BlockPos pos, BlockPos from) {
        ColonyWalls.Account account = ColonyWalls.get(level.getServer()).peek(colony.colonyId());
        BlockPos best = pos;
        double least = Double.MAX_VALUE;
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                int x = pos.getX() + dx;
                int z = pos.getZ() + dz;
                long column = za.co.neroland.nerocolonies.colony.Paths.pack(x, z);
                if (dx * dx + dz * dz > 10 || dx * dx + dz * dz < 2
                        || account != null && account.blocked().contains(column)) {
                    continue;
                }
                Integer under = account == null ? null : account.under().get(column);
                BlockPos foot = new BlockPos(x, under != null ? under : Construction.groundAt(level, x, z), z);
                double far = foot.distSqr(from);
                if (far < least && level.getBlockState(foot).getCollisionShape(level, foot).isEmpty()
                        && level.getBlockState(foot.above()).getCollisionShape(level, foot.above()).isEmpty()) {
                    least = far;
                    best = foot;
                }
            }
        }
        return best;
    }

    /** A Builder gives up on getting to a block: the colony cycle lays it. */
    public static void leave(Colony colony, BlockPos pos) {
        FAR.computeIfAbsent(colony.colonyId(), id -> ConcurrentHashMap.newKeySet()).add(pos.asLong());
    }

    /** A Builder lays or takes down the block at {@code pos}; returns whether a block was changed. */
    public static boolean layByHand(ServerLevel level, Colony colony, BlockPos pos) {
        if (!Walls.mayWork(level, colony)) {
            return false;
        }
        ColonyWalls store = ColonyWalls.get(level.getServer());
        ColonyWalls.Account account = store.peek(colony.colonyId());
        if (account == null) {
            return false;
        }
        boolean changed;
        WallPiece leaving = account.down.get(pos.asLong());
        if (leaving != null) {
            changed = takeDown(level, colony, account, leaving);
        } else {
            WallPiece piece = account.queue.get(pos.asLong());
            changed = piece != null && work(level, colony, account, piece,
                    Construction.groundAreas(level.getServer(), colony.colonyId())) == Outcome.LAID;
        }
        store.setDirty();
        if (changed) {
            HAND_LAID.put(colony.colonyId(), level.getGameTime());
        }
        return changed;
    }

    /** Lays one block and files it. A block that has to wait goes to the back. */
    private static Outcome work(ServerLevel level, Colony colony, ColonyWalls.Account account, WallPiece piece,
            List<ColonyConstruction.PlotRect> areas) {
        Outcome outcome = place(level, colony, account, piece, areas);
        account.queue.remove(piece.pos());
        switch (outcome) {
            case LAID, DONE -> account.stands(piece);
            case WAIT -> account.queue.put(piece.pos(), piece);
            default -> account.refused.add(piece.pos());
        }
        return outcome;
    }

    /** The colony cycle's share: a few blocks when no Builder laid one since the last cycle. */
    static boolean cycle(ServerLevel level, Colony colony, ColonyWalls.Account account) {
        int budget = NeroColoniesConfig.WALL_BLOCKS_PER_CYCLE.get();
        // With nothing laid by the cycle, Builders keep to what they can reach and try the rest again at times.
        Set<Long> far = budget > 0 || Math.floorMod(level.getGameTime(), FAR_AGAIN) < NeroColoniesConfig.colonyTickInterval()
                ? FAR.remove(colony.colonyId()) : null;
        long now = level.getGameTime();
        Long last = HAND_LAID.get(colony.colonyId());
        boolean busy = last != null && now >= last && now - last <= Math.max(20, NeroColoniesConfig.colonyTickInterval());
        if (budget <= 0 || account.queue.isEmpty() && account.down.isEmpty()) {
            return false;
        }
        boolean changed = false;
        int done = 0;
        for (WallPiece piece : List.copyOf(account.down.values())) {
            if (done >= budget) {
                return changed;
            }
            if (busy && (far == null || !far.contains(piece.pos()))) {
                continue;
            }
            if (takeDown(level, colony, account, piece)) {
                done++;
                changed = true;
            }
        }
        List<ColonyConstruction.PlotRect> areas = Construction.groundAreas(level.getServer(), colony.colonyId());
        List<WallPiece> turn = new ArrayList<>();
        for (WallPiece piece : account.queue.values()) {
            if (turn.size() >= SCAN) {
                break;
            }
            if (!busy || far != null && far.contains(piece.pos())) {
                turn.add(piece);
            }
        }
        for (WallPiece piece : turn) {
            if (done >= budget) {
                break;
            }
            Outcome outcome = work(level, colony, account, piece, areas);
            changed |= outcome != Outcome.WAIT;
            if (outcome == Outcome.LAID) {
                done++;
            }
        }
        return changed;
    }
}
