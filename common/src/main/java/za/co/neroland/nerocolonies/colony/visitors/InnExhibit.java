package za.co.neroland.nerocolonies.colony.visitors;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;

import za.co.neroland.nerocolonies.block.ReceptionDeskBlock;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.NeranStatus;
import za.co.neroland.nerocolonies.entity.VisitorEntity;
import za.co.neroland.nerocolonies.registry.NeroColoniesBlocks;
import za.co.neroland.nerocolonies.registry.NeroColoniesEntityTypes;

/**
 * An Inn's hall on show in a gallery or the demo world (since 2.0.0): the desk with an Innkeeper behind it and one
 * visitor of each kind before it, all standing still. They are nobody's guests, and nothing is stored or paid.
 */
public final class InnExhibit {

    /** Blocks along the back wall. */
    public static final int WIDTH = 10;
    /** Blocks from that wall to where the guests stand. */
    public static final int DEPTH = 4;

    /** Where the desk is along the wall. */
    private static final int DESK = 3;
    /** Where each kind of visitor stands along the wall, in the order of {@link VisitorKind}. */
    private static final int[] GUESTS = {5, DESK, 1, 7};

    /**
     * One hall.
     *
     * @param corner the floor block at the west end of the back wall
     * @param looks  the way the guests look, north or south
     */
    public record Place(BlockPos corner, Direction looks) {

        /** The block {@code x} east of the corner, {@code up} over the floor and {@code back} from the wall. */
        public BlockPos at(int x, int up, int back) {
            return this.corner.offset(x, up, back * -this.looks.getStepZ());
        }

        /** Where the Innkeeper stands. */
        public BlockPos innkeeper() {
            return at(DESK, 1, 1);
        }

        /** Where a visitor stands. */
        public BlockPos guest(VisitorKind kind) {
            return at(GUESTS[kind.ordinal()], 1, 3);
        }
    }

    private InnExhibit() {
    }

    /** Lays the floor, the wall, the shelves, the desk and a made bed. */
    public static void room(Place place, BiConsumer<BlockPos, BlockState> put) {
        Direction back = place.looks().getOpposite();
        for (int x = 0; x < WIDTH; x++) {
            for (int depth = 0; depth < DEPTH; depth++) {
                put.accept(place.at(x, 0, depth), Blocks.SPRUCE_PLANKS.defaultBlockState());
            }
            boolean post = x == 0 || x == 6 || x == WIDTH - 1;
            boolean shelf = x >= DESK - 1 && x <= DESK + 1;
            for (int up = 1; up <= 3; up++) {
                Block wall = post ? Blocks.SPRUCE_LOG : shelf && up < 3 ? Blocks.BOOKSHELF
                        : up == 1 ? Blocks.STONE_BRICKS : Blocks.OAK_PLANKS;
                put.accept(place.at(x, up, 0), wall.defaultBlockState());
            }
        }
        for (int x = DESK - 1; x <= DESK + 1; x++) {
            put.accept(place.at(x, 1, 2), x == DESK ? NeroColoniesBlocks.RECEPTION_DESK.get().defaultBlockState()
                    .setValue(ReceptionDeskBlock.FACING, back) : Blocks.SPRUCE_PLANKS.defaultBlockState());
        }
        put.accept(place.at(DESK + 1, 2, 2), Blocks.LANTERN.defaultBlockState());
        put.accept(place.at(DESK - 1, 2, 2), Blocks.POTTED_POPPY.defaultBlockState());
        BlockState bed = redBed().defaultBlockState().setValue(BedBlock.FACING, place.looks());
        put.accept(place.at(8, 1, 2), bed.setValue(BedBlock.PART, BedPart.FOOT));
        put.accept(place.at(8, 1, 1), bed.setValue(BedBlock.PART, BedPart.HEAD));
        put.accept(place.at(7, 1, 1), Blocks.SPRUCE_PLANKS.defaultBlockState());
        put.accept(place.at(7, 2, 1), Blocks.LANTERN.defaultBlockState());
    }

    private static Block redBed() {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK
                //? if >=1.21.3 {
                .getValue(net.minecraft.resources.Identifier.withDefaultNamespace("red_bed"));
                //?} else {
                /*.get(net.minecraft.resources.Identifier.withDefaultNamespace("red_bed"));
                *///?}
    }

    /** Stands {@code neran} behind the desk for good. */
    public static void host(ColonistEntity neran, Place place) {
        neran.setNoAi(true);
        neran.setStatus(NeranStatus.WORKING);
        face(neran, place.looks().getOpposite());
    }

    /** One visitor of each kind, standing still and not yet in the world. */
    public static List<Entity> guests(ServerLevel level, Place place) {
        List<Entity> guests = new ArrayList<>();
        String[] doing = {"arriving", "shop", "see", "eat"};
        for (VisitorKind kind : VisitorKind.values()) {
            VisitorEntity visitor = new VisitorEntity(NeroColoniesEntityTypes.VISITOR.get(), level);
            BlockPos at = place.guest(kind);
            visitor.setPos(at.getX() + 0.5D, at.getY(), at.getZ() + 0.5D);
            visitor.pose(kind, Guest.NAME_KEYS + (5 + 6 * kind.ordinal()), doing[kind.ordinal()], false);
            face(visitor, kind == VisitorKind.MERCHANT ? place.looks() : place.looks().getOpposite());
            guests.add(visitor);
        }
        return guests;
    }

    private static void face(net.minecraft.world.entity.Mob who, Direction way) {
        who.setYRot(way.toYRot());
        who.setYBodyRot(way.toYRot());
        who.setYHeadRot(way.toYRot());
    }
}
