package za.co.neroland.nerocolonies.colony.mine;

import java.util.List;
import java.util.function.Predicate;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.block.MineSupportBlock;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.colony.Construction;
import za.co.neroland.nerocolonies.colony.WorkNotices;
import za.co.neroland.nerocolonies.colony.mine.MineLayout.Cell;
import za.co.neroland.nerocolonies.colony.mine.MineLayout.Fitting;
import za.co.neroland.nerocolonies.colony.mine.MineLayout.Part;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.content.MineOre;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.registry.NeroColoniesBlocks;
import za.co.neroland.nerocolonies.registry.NeroColoniesItems;

/**
 * The real world under a Deep Mine (since 2.0.0). One is made for each batch of work. It never loads a chunk:
 * a cell in or next to a chunk that is not there is {@link MineWorld.Kind#UNKNOWN}.
 */
final class ServerMineWorld implements MineWorld {

    /** Ground a mine may dig. Any world's own stone belongs in here. */
    static final TagKey<Block> GROUND = tag("mine_ground");
    static final TagKey<Block> ORES = tag("mine_ores");
    /** Things that grow or hang in a cave and give way. */
    static final TagKey<Block> GROWTH = tag("mine_growth");
    static final TagKey<Block> CRYSTALS = tag("crystal_pockets");
    static final TagKey<Item> LIGHTS = TagKey.create(Registries.ITEM, id("mine_lights"));
    static final TagKey<Item> TOOLS = TagKey.create(Registries.ITEM, id("deep_mine_tools"));

    private final ServerLevel level;
    private final MinecraftServer server;
    private final Colony colony;
    private final Mine mine;
    @Nullable
    private final MineOre wanted;
    /** Who must not be dug out or walled in, found once for the batch. */
    private final List<LivingEntity> people;

    ServerMineWorld(ServerLevel level, Colony colony, Mine mine, Cell about) {
        this.level = level;
        this.server = level.getServer();
        this.colony = colony;
        this.mine = mine;
        this.wanted = mine.ore == null ? null : ColonyDefinitions.mineOres().get(mine.ore);
        this.people = level.getEntitiesOfClass(LivingEntity.class, new AABB(mine.pos(about)).inflate(20.0D),
                who -> who.isAlive() && !who.isSpectator()
                        && (who instanceof Player || who instanceof ColonistEntity || who instanceof Animal));
    }

    private static Identifier id(String name) {
        return Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, name);
    }

    private static TagKey<Block> tag(String name) {
        return TagKey.create(Registries.BLOCK, id(name));
    }

    // --- looking ----------------------------------------------------------------

    /** Loaded, together with the chunks its neighbours lie in, so an update never loads one. */
    private static boolean loaded(ServerLevel level, BlockPos pos) {
        for (int dx = -1; dx <= 1; dx += 2) {
            for (int dz = -1; dz <= 1; dz += 2) {
                if (!level.hasChunk((pos.getX() + dx) >> 4, (pos.getZ() + dz) >> 4)) {
                    return false;
                }
            }
        }
        return pos.getY() > level.getMinY() && pos.getY() < level.getMinY() + level.getHeight() - 1;
    }

    /** Whether a mine may dig this block. */
    static boolean diggable(ServerLevel level, BlockPos pos, BlockState state) {
        return (state.is(GROUND) || state.is(ORES)) && !Construction.offLimits(state) && !state.hasBlockEntity()
                && state.getFluidState().isEmpty() && state.getDestroySpeed(level, pos) >= 0.0F;
    }

    @Override
    public Kind kind(Cell cell) {
        BlockPos pos = this.mine.pos(cell);
        if (!loaded(this.level, pos)) {
            return Kind.UNKNOWN;
        }
        BlockState state = this.level.getBlockState(pos);
        if (!state.getFluidState().isEmpty()) {
            return Construction.offLimits(state) || state.hasBlockEntity() ? Kind.FIXED : Kind.FLUID;
        }
        if (state.is(CRYSTALS)) {
            return Kind.CRYSTAL;
        }
        if (state.isAir() || gives(state)) {
            AABB box = new AABB(pos);
            for (LivingEntity who : this.people) {
                if (who.getBoundingBox().intersects(box)) {
                    return Kind.UNKNOWN;
                }
            }
            return Kind.OPEN;
        }
        if (!diggable(this.level, pos, state)) {
            return Kind.FIXED;
        }
        if (this.wanted != null && this.wanted.matches(state)) {
            return Kind.WANTED;
        }
        return state.is(ORES) ? Kind.ORE : state.getBlock() instanceof FallingBlock ? Kind.FALLING : Kind.SOLID;
    }

    /** A plant or the like that gives way. */
    private static boolean gives(BlockState state) {
        return !Construction.offLimits(state) && !state.hasBlockEntity()
                && (state.canBeReplaced() || state.is(GROWTH));
    }

    @Override
    public boolean livedIn(Cell cell) {
        if (!allowed(cell)) {
            return true;
        }
        BlockPos pos = this.mine.pos(cell);
        for (Direction side : Direction.values()) {
            BlockPos next = pos.relative(side);
            BlockState state = this.level.getBlockState(next);
            if (!state.isAir() && state.getFluidState().isEmpty() && !gives(state) && !state.is(CRYSTALS)
                    && !state.is(NeroColoniesBlocks.MINE_SUPPORT.get()) && !state.is(Blocks.BEDROCK)
                    && !diggable(this.level, next, state)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean allowed(Cell cell) {
        BlockPos pos = this.mine.pos(cell);
        return this.level.dimension().equals(this.colony.dimension()) && this.colony.contains(pos.offset(1, 0, 1))
                && this.colony.contains(pos.offset(-1, 0, -1))
                && !Construction.insideStructure(this.server, this.colony.colonyId(), pos, 2);
    }

    // --- storage ----------------------------------------------------------------

    /** A plain full block of the ground, good to close a hole with. */
    private static boolean plain(ItemStack stack) {
        if (!(stack.getItem() instanceof BlockItem item)) {
            return false;
        }
        BlockState state = item.getBlock().defaultBlockState();
        return state.is(GROUND) && !state.is(ORES) && !state.is(Blocks.MAGMA_BLOCK)
                && !(item.getBlock() instanceof FallingBlock) && !state.hasBlockEntity()
                && state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    private static boolean rubble(ItemStack stack) {
        return stack.is(Items.COBBLESTONE) || stack.is(Items.COBBLED_DEEPSLATE);
    }

    private ItemStack take(Predicate<ItemStack> test) {
        return ColonyStorage.take(this.server, this.colony.colonyId(), test, 1);
    }

    @Override
    public int fill(int most) {
        int found = 0;
        for (ItemStack stack : ColonyStorage.stacks(this.server, this.colony.colonyId())) {
            if (plain(stack)) {
                found += stack.getCount();
                if (found >= most) {
                    return most;
                }
            }
        }
        return found;
    }

    // --- working ----------------------------------------------------------------

    @Override
    public void close(Cell cell) {
        BlockPos pos = this.mine.pos(cell);
        clear(pos);
        ItemStack block = take(ServerMineWorld::rubble);
        if (block.isEmpty()) {
            block = take(ServerMineWorld::plain);
        }
        if (block.getItem() instanceof BlockItem item) {
            this.level.setBlock(pos, item.getBlock().defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    /** Takes a plant out of the cell, with what it gives. */
    private void clear(BlockPos pos) {
        BlockState state = this.level.getBlockState(pos);
        if (!state.isAir() && state.getFluidState().isEmpty()) {
            Construction.breakToStorage(this.level, this.colony, pos, state);
        }
    }

    @Override
    public void open(Cell cell) {
        BlockPos pos = this.mine.pos(cell);
        if (cell.y() == 0) {
            BlockState above = this.level.getBlockState(pos.above());
            if (gives(above) || above.getCollisionShape(this.level, pos.above()).isEmpty()) {
                clear(pos.above());
            }
        }
        BlockState state = this.level.getBlockState(pos);
        if (!state.isAir()) {
            Construction.breakToStorage(this.level, this.colony, pos, state);
        }
        if (!this.level.getFluidState(pos).isEmpty()) {
            this.level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL); // ice melts
        }
    }

    @Override
    public Fit fit(Fitting fitting) {
        BlockPos pos = this.mine.pos(fitting.cell());
        if (!loaded(this.level, pos)) {
            return Fit.NO_SUPPORT;
        }
        BlockState there = this.level.getBlockState(pos);
        if (!there.isAir() && !gives(there) && !there.getCollisionShape(this.level, pos).isEmpty()
                || !allowed(fitting.cell()) || there.hasBlockEntity() || there.is(NeroColoniesBlocks.MINE_SUPPORT.get())) {
            return Fit.BUILT; // something stands there already, and it may stay
        }
        boolean lamp = fitting.part() == Part.LAMP;
        if (lamp && !has(ServerMineWorld::light)) {
            return Fit.NO_LIGHT;
        }
        ItemStack timber = take(stack -> stack.is(NeroColoniesItems.MINE_SUPPORT.get()));
        if (timber.isEmpty()) {
            timber = take(stack -> stack.is(ItemTags.PLANKS));
        }
        if (timber.isEmpty()) {
            return Fit.NO_SUPPORT;
        }
        if (lamp && take(stack -> stack.is(LIGHTS)).isEmpty()) {
            take(stack -> stack.is(ItemTags.COALS));
        }
        if (fitting.part() == Part.POST || fitting.part() == Part.HEAD) {
            this.level.getEntitiesOfClass(LivingEntity.class, new AABB(pos),
                    who -> !(who instanceof net.minecraft.world.entity.player.Player) && who.getVehicle() == null)
                    .forEach(who -> MineSites.stepAside(this.mine, who));
        }
        clear(pos);
        this.level.setBlock(pos, state(fitting), Block.UPDATE_ALL);
        return Fit.BUILT;
    }

    static BlockState state(Fitting fitting) {
        return NeroColoniesBlocks.MINE_SUPPORT.get().defaultBlockState()
                .setValue(MineSupportBlock.PART, MineSupportBlock.Part.valueOf(fitting.part().name()))
                .setValue(MineSupportBlock.AXIS, fitting.alongX() ? Direction.Axis.X : Direction.Axis.Z);
    }

    private static boolean light(ItemStack stack) {
        return stack.is(LIGHTS) || stack.is(ItemTags.COALS);
    }

    private boolean has(Predicate<ItemStack> test) {
        return ColonyStorage.stacks(this.server, this.colony.colonyId()).stream().anyMatch(test);
    }

    @Override
    public boolean payTool() {
        return !take(stack -> stack.is(TOOLS)).isEmpty();
    }

    @Override
    public void found(Mine.Found found, Cell cell, int direction) {
        Mine.Find find = MineRules.note(this.mine, found, cell, direction);
        if (find != null) {
            WorkNotices.tellMembers(this.level, this.colony, Component.translatable(
                    "message.nerocolonies.mine.found_" + found.id(), this.colony.name(), find.depth()));
        }
    }
}
