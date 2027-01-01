package za.co.neroland.nerocolonies.block.entity;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import za.co.neroland.nerocolonies.colony.orders.OrderCycle;
import za.co.neroland.nerocolonies.registry.NeroColoniesBlockEntities;

/**
 * What a Pickup Counter shows: up to {@link #SHOWN} kinds of goods that wait for a player. Only a picture, kept as
 * item ids. The goods themselves are in the colony's order store, so nothing here can be taken out or lost.
 */
public class PickupCounterBlockEntity extends BlockEntity {

    /** Kinds of goods that fit on the counter. */
    public static final int SHOWN = 6;
    private static final String SHOWN_KEY = "Shown";

    private List<ItemStack> shown = List.of();

    public PickupCounterBlockEntity(BlockPos pos, BlockState state) {
        super(NeroColoniesBlockEntities.PICKUP_COUNTER.get(), pos, state);
    }

    /** One item of each kind on the counter, for drawing. Never hand these out. */
    public List<ItemStack> shown() {
        return this.shown;
    }

    /** Shows what waits. Tells the clients only when the picture changes. */
    public void show(List<ItemStack> goods) {
        Set<Item> kinds = new LinkedHashSet<>();
        for (ItemStack stack : goods) {
            if (!stack.isEmpty() && kinds.size() < SHOWN) {
                kinds.add(stack.getItem());
            }
        }
        if (kinds.equals(this.kinds()) || this.level == null) {
            return;
        }
        this.shown = kinds.stream().map(ItemStack::new).toList();
        this.setChanged();
        this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(),
                Block.UPDATE_CLIENTS);
    }

    private Set<Item> kinds() {
        Set<Item> kinds = new LinkedHashSet<>();
        this.shown.forEach(stack -> kinds.add(stack.getItem()));
        return kinds;
    }

    private String write() {
        List<String> ids = new ArrayList<>();
        this.kinds().forEach(item -> ids.add(BuiltInRegistries.ITEM.getKey(item).toString()));
        return String.join(" ", ids);
    }

    private static List<ItemStack> read(String ids) {
        List<ItemStack> shown = new ArrayList<>();
        for (String text : ids.split(" ")) {
            Identifier id = text.isEmpty() ? null : Identifier.tryParse(text);
            Item item = id == null ? Items.AIR : BuiltInRegistries.ITEM.getValue(id);
            if (item != Items.AIR && shown.size() < SHOWN) {
                shown.add(new ItemStack(item));
            }
        }
        return List.copyOf(shown);
    }

    //? if >=1.21.5 {
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (this.level instanceof ServerLevel serverLevel) {
            OrderCycle.counterGone(serverLevel, pos);
        }
    }
    //?}

    //? if >=1.21.6 {
    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
    //?} else if >=1.20.5 {
    /*@Override
    protected void saveAdditional(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ValueOutput output = ValueOutput.of(tag, registries);
    *///?} else {
    /*@Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        ValueOutput output = ValueOutput.of(tag, this.level == null ? net.minecraft.core.RegistryAccess.EMPTY
                : this.level.registryAccess());
    *///?}
        output.putString(SHOWN_KEY, this.write());
    }

    //? if >=1.21.6 {
    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
    //?} else if >=1.20.5 {
    /*@Override
    protected void loadAdditional(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ValueInput input = ValueInput.of(tag, registries);
    *///?} else {
    /*@Override
    public void load(CompoundTag tag) {
        super.load(tag);
        ValueInput input = ValueInput.of(tag, this.level == null ? net.minecraft.core.RegistryAccess.EMPTY
                : this.level.registryAccess());
    *///?}
        this.shown = read(input.getStringOr(SHOWN_KEY, ""));
    }

    @Override
    //? if >=26.4 {
    public CompoundTag getUpdateTag(net.minecraft.core.HolderGetter.Provider registries) {
    //?} else if >=1.20.5 {
    /*public CompoundTag getUpdateTag(net.minecraft.core.HolderLookup.Provider registries) {
    *///?} else {
    /*public CompoundTag getUpdateTag() {
    *///?}
        CompoundTag tag = new CompoundTag();
        tag.putString(SHOWN_KEY, this.write());
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
