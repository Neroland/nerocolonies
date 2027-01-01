package za.co.neroland.nerocolonies.colony.streets;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
//? if >=26.3 {
import net.minecraft.world.level.block.entity.SignTextSlot;
//?}
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.block.TramStopBlock;
import za.co.neroland.nerocolonies.block.TramTrackBlock;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyConstruction;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.colony.ColonyStyles;
import za.co.neroland.nerocolonies.colony.Construction;
import za.co.neroland.nerocolonies.colony.MakeRoom;
import za.co.neroland.nerocolonies.colony.PathWork;
import za.co.neroland.nerocolonies.colony.WorkSiteWork;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.Blueprint;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.content.ColonyStyle;
import za.co.neroland.nerocolonies.content.ItemTarget;
import za.co.neroland.nerocolonies.registry.NeroColoniesBlocks;

/**
 * Laying the blocks of streets, bridges and tram lines (since 2.0.0). {@link #place} is the one write path, used
 * by the Builders ({@link #layByHand}) and by the colony cycle when no Builder laid one. Every rule is asked again
 * for every block: inside the claim, loaded, off every building's ground, never a protected block, a living tree
 * or a block entity, never into a cell somebody stands in. Materials come out of colony storage as a block is laid;
 * what it replaces goes back into storage.
 */
public final class StreetWork {

    private static final int SCAN = 96;

    /** When a Builder last laid a block for each colony, in game time. Session only. */
    private static final Map<UUID, Long> HAND_LAID = new ConcurrentHashMap<>();

    /** Blocks no Builder could get to, left to the colony cycle. Session only. */
    private static final Map<UUID, Set<Long>> FAR = new ConcurrentHashMap<>();

    private StreetWork() {
    }

    enum Outcome {
        LAID,
        /** Not yet: nothing in store, somebody in the way or the chunk is away. */
        WAIT,
        /** The place no longer passes the rules. */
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

    private static Block blockFor(MinecraftServer server, UUID colony, Piece piece) {
        return switch (piece.part()) {
            case KERB -> styled(server, colony, "stone_bricks");
            case LAMP -> styled(server, colony, "cobblestone_wall");
            case SIGN -> Blocks.SPRUCE_SIGN;
            case STEP -> styled(server, colony, "cobblestone_stairs");
            case DECK -> piece.stone()
                    ? (piece.climbs() ? styled(server, colony, "cobblestone_stairs") : styled(server, colony, "cobblestone"))
                    : (piece.climbs() ? styled(server, colony, "spruce_stairs") : styled(server, colony, "spruce_planks"));
            case RAIL -> WorkSiteWork.fenceBlock(server, colony);
            case PILLAR -> styled(server, colony, "spruce_log");
            case FILL -> styled(server, colony, "cobblestone");
            case TRACK -> NeroColoniesBlocks.TRAM_TRACK.get();
            case STOP -> NeroColoniesBlocks.TRAM_STOP.get();
        };
    }

    private static BlockState stateFor(MinecraftServer server, UUID colony, Piece piece) {
        BlockState state = blockFor(server, colony, piece).defaultBlockState();
        return switch (piece.part()) {
            case STEP, DECK -> piece.climbs() && state.hasProperty(StairBlock.FACING)
                    ? state.setValue(StairBlock.FACING, Direction.from2DDataValue(piece.turn())) : state;
            case SIGN -> state.setValue(StandingSignBlock.ROTATION, (piece.turn() & 3) * 4);
            case TRACK -> state.setValue(TramTrackBlock.SHAPE, TrackShape.byNumber(piece.turn()));
            case STOP -> state.setValue(TramStopBlock.FACING, Direction.from2DDataValue(piece.turn() & 3));
            default -> state;
        };
    }

    private static ItemTarget item(String path, int count) {
        return new ItemTarget(Optional.of(Identifier.withDefaultNamespace(path)), Optional.empty(), count);
    }

    private static ItemTarget tag(String path, int count) {
        return new ItemTarget(Optional.empty(), Optional.of(Identifier.withDefaultNamespace(path)), count);
    }

    /** The ways to pay for a block, the block itself first and its raw materials after it. */
    private static List<List<ItemTarget>> prices(Block block, Piece piece) {
        ItemTarget own = WorkSiteWork.itemFor(block);
        if (piece.part() == StreetPart.LAMP) {
            ItemTarget lantern = item("lantern", 1);
            List<ItemTarget> raw = List.of(item("cobblestone", 1), tag("planks", 1), lantern);
            return own == null ? List.of(raw) : List.of(List.of(own, tag("wooden_fences", 1), lantern), raw,
                    List.of(item("cobblestone", 1), tag("planks", 1), item("iron_ingot", 1), item("torch", 1)));
        }
        List<List<ItemTarget>> raw = switch (piece.part()) {
            case KERB, STEP, FILL -> List.of(List.of(item("cobblestone", 1)));
            case DECK -> List.of(List.of(piece.stone() ? item("cobblestone", 1) : tag("planks", 1)));
            case RAIL, SIGN -> List.of(List.of(tag("planks", 1)));
            case PILLAR -> List.of(List.of(tag("logs", 1)), List.of(tag("planks", 4)));
            case TRACK -> List.of(List.of(item("cobblestone", 1), item("iron_ingot", 1)));
            case STOP -> List.of(List.of(item("iron_ingot", 4), item("lantern", 1), tag("planks", 2)));
            default -> List.of();
        };
        if (own == null) {
            return raw;
        }
        List<List<ItemTarget>> out = new java.util.ArrayList<>();
        out.add(List.of(own));
        out.addAll(raw);
        return out;
    }

    @Nullable
    private static List<ItemTarget> payable(MinecraftServer server, UUID colony, Piece piece) {
        for (List<ItemTarget> price : prices(blockFor(server, colony, piece), piece)) {
            if (ColonyStorage.hasAll(server, colony, price)) {
                return price;
            }
        }
        return null;
    }

    /** What the next waiting block lacks, for the screens: an item that would do, or null when nothing lacks. */
    @Nullable
    static ItemTarget lacking(MinecraftServer server, UUID colony, ColonyStreets.Account account) {
        for (int i = 0; i < Math.min(SCAN, account.queue.size()); i++) {
            Piece piece = account.queue.get(i);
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

    /** Whether the block at a piece's place is that piece, in this or an earlier style of the colony. */
    static boolean matches(BlockState state, Piece piece) {
        return switch (piece.part()) {
            case TRACK -> state.getBlock() instanceof TramTrackBlock
                    && state.getValue(TramTrackBlock.SHAPE) == TrackShape.byNumber(piece.turn());
            case STOP -> state.getBlock() instanceof TramStopBlock;
            case SIGN -> state.getBlock() instanceof net.minecraft.world.level.block.SignBlock;
            case LAMP -> state.getBlock() instanceof net.minecraft.world.level.block.WallBlock;
            case STEP -> state.getBlock() instanceof StairBlock;
            case DECK -> piece.climbs() == (state.getBlock() instanceof StairBlock) && solid(state)
                    && !(state.getBlock() instanceof TramTrackBlock);
            case RAIL -> state.getBlock() instanceof net.minecraft.world.level.block.FenceBlock;
            case KERB, PILLAR, FILL -> solid(state);
        };
    }

    /** Whether a piece stands as it was laid; a lamp post only with its post and its light. */
    static boolean stands(ServerLevel level, Piece piece) {
        BlockPos pos = piece.at();
        return matches(level.getBlockState(pos), piece) && (piece.part() != StreetPart.LAMP
                || !level.getBlockState(pos.above()).isAir() && !level.getBlockState(pos.above(2)).isAir());
    }

    /** Whether what stands over a piece is a lamp post: its own upper part, or the whole post on a kerb. */
    private static boolean postAbove(ServerLevel level, ColonyStreets.Account account, Piece piece, int dy) {
        if (piece.part() != StreetPart.LAMP) {
            Piece on = account.at(piece.at().above().asLong());
            return on != null && on.part() == StreetPart.LAMP;
        }
        BlockState state = level.getBlockState(piece.at().above(dy));
        return dy == 1 ? state.getBlock() instanceof net.minecraft.world.level.block.FenceBlock
                : state.is(Blocks.LANTERN);
    }

    private static boolean solid(BlockState state) {
        return !state.canBeReplaced() && !state.is(PathWork.PATH_GROUND);
    }

    /** Whether the piece takes the place of the ground itself, and does not stand on it. */
    private static boolean inGround(Piece piece) {
        return piece.part() == StreetPart.KERB || piece.part() == StreetPart.TRACK && !piece.climbs();
    }

    static Outcome place(ServerLevel level, Colony colony, ColonyStreets.Account account, Piece piece,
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
        if (stands(level, piece) && (account.built.containsKey(piece.pos()) || piece.part() != StreetPart.DECK)) {
            return Outcome.DONE;
        }
        if (Construction.offLimits(now) || now.hasBlockEntity()) {
            return Outcome.DROP;
        }
        boolean ours = account.built.containsKey(piece.pos());
        boolean free = WorkSiteWork.mayTake(level, pos);
        boolean water = now.getFluidState().is(FluidTags.WATER) && now.canBeReplaced();
        if (inGround(piece)) {
            if (!ours && !now.is(PathWork.PATH_GROUND) && !now.is(PathWork.PATHS) && !free) {
                return Outcome.DROP;
            }
            if (piece.part() == StreetPart.KERB && now.is(PathWork.PATHS)) {
                return Outcome.DROP; // somebody made a path of it since
            }
        } else if (!ours && !free && !water && !(piece.part() == StreetPart.LAMP && matches(now, piece))) {
            return Outcome.DROP;
        }
        int room = switch (piece.part()) {
            case KERB, STEP, DECK, TRACK -> 2;
            case LAMP -> 2;
            default -> 0;
        };
        for (int dy = 1; dy <= room; dy++) {
            BlockPos over = pos.above(dy);
            if (!za.co.neroland.nerocolonies.colony.walls.Walls.free(level, over) && !postAbove(level, account, piece, dy)) {
                Piece there = account.at(over.asLong());
                if (there == null || !there.part().blocks() && !there.climbs()) {
                    return Outcome.DROP;
                }
            }
        }
        if (!inGround(piece) && Construction.occupied(level, pos)) {
            MakeRoom.at(level, pos, null);
            return Outcome.WAIT;
        }
        if (piece.part() == StreetPart.LAMP && (Construction.occupied(level, pos.above())
                || Construction.occupied(level, pos.above(2)))) {
            MakeRoom.at(level, pos.above(), null);
            return Outcome.WAIT;
        }
        if (piece.part() == StreetPart.LAMP || piece.part() == StreetPart.SIGN || piece.part() == StreetPart.STOP) {
            BlockState below = level.getBlockState(pos.below());
            if (below.canBeReplaced() || below.is(PathWork.PATHS)) {
                if (account.at(pos.below().asLong()) != null) {
                    return Outcome.WAIT; // the kerb under it was dug up and comes first
                }
                return Outcome.DROP;
            }
        }
        List<ItemTarget> price = payable(server, id, piece);
        if (price == null || !ColonyStorage.consume(server, id, price)) {
            return Outcome.WAIT;
        }
        for (int dy = room; dy >= 1; dy--) {
            BlockPos over = pos.above(dy);
            if (WorkSiteWork.mayTake(level, over) || piece.part() == StreetPart.LAMP) {
                clear(level, colony, over);
            }
        }
        if (!water) {
            clear(level, colony, pos);
        }
        put(level, stateFor(server, id, piece), pos);
        if (piece.part() == StreetPart.LAMP) {
            put(level, WorkSiteWork.fenceBlock(server, id).defaultBlockState(), pos.above());
            level.setBlock(pos.above(2), Blocks.LANTERN.defaultBlockState(), Block.UPDATE_ALL);
            za.co.neroland.nerocolonies.colony.ColonyPaths paths = za.co.neroland.nerocolonies.colony.ColonyPaths
                    .get(server);
            paths.network(id).addLit(pos.above().asLong()); // the Lamplighter counts it as one of the lights
            paths.touch();
        } else if (piece.part() == StreetPart.SIGN) {
            write(level, colony, piece);
        }
        return Outcome.LAID;
    }

    private static void put(ServerLevel level, BlockState state, BlockPos pos) {
        level.setBlock(pos, Block.updateFromNeighbourShapes(state, level, pos), Block.UPDATE_ALL);
    }

    private static void clear(ServerLevel level, Colony colony, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!state.isAir()) {
            Construction.breakToStorage(level, colony, pos, state);
        }
    }

    /** Takes a street block up into storage; a lamp post whole. Nothing happens when it is not there any more. */
    static void takeUp(ServerLevel level, Colony colony, ColonyStreets.Account account, Piece piece) {
        BlockPos pos = piece.at();
        if (!level.isLoaded(pos) || !colony.contains(pos)) {
            return;
        }
        account.built.remove(piece.pos());
        account.queue.remove(piece);
        account.touch();
        if (piece.part() == StreetPart.LAMP) {
            za.co.neroland.nerocolonies.colony.ColonyPaths.get(level.getServer()).network(colony.colonyId()).lit()
                    .remove(Long.valueOf(pos.above().asLong()));
            if (level.getBlockState(pos.above(2)).is(Blocks.LANTERN)) {
                clear(level, colony, pos.above(2));
            }
            if (level.getBlockState(pos.above()).getBlock() instanceof net.minecraft.world.level.block.FenceBlock) {
                clear(level, colony, pos.above());
            }
        }
        BlockState state = level.getBlockState(pos);
        if (matches(state, piece) && !Construction.offLimits(state)) {
            clear(level, colony, pos);
        }
    }

    /** Writes the building's name on both sides of its sign, with an arrow towards it. */
    private static void write(ServerLevel level, Colony colony, Piece piece) {
        if (!(level.getBlockEntity(piece.at()) instanceof SignBlockEntity sign)) {
            return;
        }
        ColonyConstruction.Plan plan = ColonyConstruction.get(level.getServer()).peek(colony.colonyId());
        String key = null;
        if (plan != null) {
            for (ColonyConstruction.Structure structure : plan.structures()) {
                if (structure.origin().asLong() == piece.about()) {
                    Blueprint look = ColonyStyles.look(level.getServer(), structure.blueprint(), structure.styleOrNull());
                    key = look == null ? null : look.nameKey();
                }
            }
        }
        if (key == null) {
            return;
        }
        // A name too long for a sign has a short one of its own.
        Component name = Component.translatable(Language.getInstance().has(key + ".sign") ? key + ".sign" : key);
        BlockPos to = BlockPos.of(piece.about());
        int dx = to.getX() - piece.at().getX();
        int dz = to.getZ() - piece.at().getZ();
        int towards = Turn.between(0, 0, dx, dz);
        for (boolean front : new boolean[] {true, false}) {
            // Whoever reads a side looks against the way it faces.
            int look = front ? Turn.opposite(piece.turn()) : piece.turn() & 3;
            String arrow = switch ((towards - look) & 3) {
                case 0 -> "\u2191";
                case 1 -> "\u2192";
                case 2 -> "\u2193";
                default -> "\u2190";
            };
            letter(sign, front, name, arrow);
        }
        sign.setWaxed(true);
    }

    /** Writes one side of a street sign: a building's name over an arrow. The gallery letters its sign with it too. */
    public static void letter(SignBlockEntity sign, boolean front, Component name, String arrow) {
        Component point = Component.literal(arrow);
        //? if >=26.3 {
        sign.updateText(text -> text.asMutable().setLine(1, name).setLine(2, point).asImmutable(),
                front ? SignTextSlot.FRONT : SignTextSlot.BACK);
        //?} else {
        /*sign.updateText(text -> text.setMessage(1, name).setMessage(2, point), front);
        *///?}
    }

    // --- Builders -----------------------------------------------------------------------

    /** The next block a Builder can lay now, or null. A cheap look; {@link #layByHand} asks every rule again. */
    @Nullable
    public static BlockPos next(ServerLevel level, Colony colony) {
        MinecraftServer server = level.getServer();
        if (!Streets.mayWork(level, colony)) {
            return null;
        }
        ColonyStreets.Account account = ColonyStreets.get(server).peek(colony.colonyId());
        if (account == null || account.queue.isEmpty()) {
            return null;
        }
        Set<Long> far = FAR.getOrDefault(colony.colonyId(), Set.of());
        Map<StreetPart, Boolean> stocked = new HashMap<>();
        for (int i = 0; i < Math.min(SCAN, account.queue.size()); i++) {
            Piece piece = account.queue.get(i);
            if (far.contains(piece.pos()) || !level.isLoaded(piece.at())) {
                continue;
            }
            if (stocked.computeIfAbsent(piece.part(), part -> payable(server, colony.colonyId(), piece) != null)) {
                return piece.at();
            }
        }
        return null;
    }

    /** A Builder gives up on getting to a block: the colony cycle lays it. */
    public static void leave(Colony colony, BlockPos pos) {
        FAR.computeIfAbsent(colony.colonyId(), id -> ConcurrentHashMap.newKeySet()).add(pos.asLong());
    }

    /** A Builder lays the waiting block at {@code pos}; returns whether a block was changed. */
    public static boolean layByHand(ServerLevel level, Colony colony, BlockPos pos) {
        if (!Streets.mayWork(level, colony)) {
            return false;
        }
        ColonyStreets store = ColonyStreets.get(level.getServer());
        ColonyStreets.Account account = store.peek(colony.colonyId());
        if (account == null) {
            return false;
        }
        for (int i = 0; i < account.queue.size(); i++) {
            Piece piece = account.queue.get(i);
            if (piece.pos() != pos.asLong()) {
                continue;
            }
            Outcome outcome = work(level, colony, account, i,
                    Construction.groundAreas(level.getServer(), colony.colonyId()));
            store.setDirty();
            if (outcome == Outcome.LAID) {
                HAND_LAID.put(colony.colonyId(), level.getGameTime());
                return true;
            }
            return false;
        }
        return false;
    }

    /** Lays the block at one place in the queue and files it. A block that has to wait goes to the back. */
    private static Outcome work(ServerLevel level, Colony colony, ColonyStreets.Account account, int index,
            List<ColonyConstruction.PlotRect> areas) {
        Piece piece = account.queue.get(index);
        Outcome outcome = place(level, colony, account, piece, areas);
        account.queue.remove(index);
        switch (outcome) {
            case LAID, DONE -> account.stands(piece);
            case WAIT -> account.queue.add(piece);
            default -> {
                account.touch();
                if (piece.part() == StreetPart.TRACK) {
                    Trams.broken(colony.colonyId());
                } else if (piece.part() == StreetPart.STOP) {
                    account.stops.remove(Long.valueOf(piece.pos()));
                }
            }
        }
        return outcome;
    }

    /** The colony cycle's share: a few blocks when no Builder laid one since the last cycle. */
    static boolean cycle(ServerLevel level, Colony colony, ColonyStreets.Account account) {
        Set<Long> far = FAR.remove(colony.colonyId());
        long now = level.getGameTime();
        Long last = HAND_LAID.get(colony.colonyId());
        boolean busy = last != null && now >= last && now - last <= Math.max(20, NeroColoniesConfig.colonyTickInterval());
        int budget = NeroColoniesConfig.STREET_BLOCKS_PER_CYCLE.get();
        if (account.queue.isEmpty() || budget <= 0) {
            return false;
        }
        List<ColonyConstruction.PlotRect> areas = Construction.groundAreas(level.getServer(), colony.colonyId());
        Set<Long> seen = new HashSet<>();
        int laid = 0;
        int index = 0;
        for (int n = 0; n < SCAN && laid < budget && index < account.queue.size(); n++) {
            Piece piece = account.queue.get(index);
            if (!seen.add(piece.pos())) {
                break; // once round the queue
            }
            if (busy && (far == null || !far.contains(piece.pos()))) {
                index++; // the Builders are at it: only what they cannot get to
                continue;
            }
            if (work(level, colony, account, index, areas) == Outcome.LAID) {
                laid++;
            }
        }
        return true;
    }

    /** Whether a standing block has gone, and nothing but air, water or plain ground is left in its place. */
    static boolean gone(ServerLevel level, Piece piece) {
        BlockState state = level.getBlockState(piece.at());
        return !stands(level, piece)
                && (piece.part() == StreetPart.LAMP && matches(state, piece)
                        || state.canBeReplaced() || state.is(PathWork.PATH_GROUND) || state.is(PathWork.PATHS)
                        || piece.part() == StreetPart.TRACK);
    }
}
