package za.co.neroland.nerocolonies.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
//? if >=1.21.9 {
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
//?} else {
/*import za.co.neroland.nerocolonies.client.renderer.compat.BlockEntityRenderState;
import za.co.neroland.nerocolonies.client.renderer.compat.CameraRenderState;
import za.co.neroland.nerocolonies.client.renderer.compat.ItemStackRenderState;
import za.co.neroland.nerocolonies.client.renderer.compat.LegacyBlockEntityRenderer;
import za.co.neroland.nerocolonies.client.renderer.compat.ModelFeatureRenderer;
import za.co.neroland.nerocolonies.client.renderer.compat.SubmitNodeCollector;
*///?}
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import za.co.neroland.nerocolonies.block.PickupCounterBlock;
import za.co.neroland.nerocolonies.block.entity.PickupCounterBlockEntity;

/** The goods that wait on a Pickup Counter, standing on it in two rows. Drawn for cameras within {@link #RANGE}. */
//? if >=1.21.9 {
public class PickupCounterRenderer
        implements BlockEntityRenderer<PickupCounterBlockEntity, PickupCounterRenderer.State> {
//?} else {
/*public class PickupCounterRenderer
        implements LegacyBlockEntityRenderer<PickupCounterBlockEntity, PickupCounterRenderer.State> {
*///?}

    public static final int RANGE = 32;
    /** The height of the counter's top. */
    private static final float TOP = 14.0F / 16.0F;
    private static final float SCALE = 0.72F;

    /** What is drawn in one frame. */
    public static class State extends BlockEntityRenderState {
        final List<ItemStackRenderState> items = new ArrayList<>();
        int shown;
        int turns;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public int getViewDistance() {
        return RANGE;
    }

    /** NeoForge's view test (not called elsewhere, so no {@code @Override}). */
    public AABB getRenderBoundingBox(PickupCounterBlockEntity counter) {
        return new AABB(counter.getBlockPos()).expandTowards(0.0D, 0.5D, 0.0D);
    }

    @Override
    public boolean shouldRender(PickupCounterBlockEntity counter, Vec3 camera) {
        return !counter.shown().isEmpty()
                && Vec3.atCenterOf(counter.getBlockPos()).distanceToSqr(camera) < (double) RANGE * RANGE;
    }

    @Override
    public void extractRenderState(PickupCounterBlockEntity counter, State state, float partialTick, Vec3 camera,
            ModelFeatureRenderer.CrumblingOverlay breaking) {
        //? if >=1.21.9 {
        BlockEntityRenderer.super.extractRenderState(counter, state, partialTick, camera, breaking);
        //?}
        state.turns = switch (counter.getBlockState().getValue(PickupCounterBlock.FACING)) {
            case EAST -> 1;
            case SOUTH -> 2;
            case WEST -> 3;
            default -> 0;
        };
        Level level = counter.getLevel();
        List<ItemStack> goods = counter.shown();
        state.shown = level == null ? 0 : goods.size();
        BlockPos pos = counter.getBlockPos();
        for (int i = 0; i < state.shown; i++) {
            if (state.items.size() <= i) {
                state.items.add(new ItemStackRenderState());
            }
            int seed = (int) pos.asLong() + i;
            //? if >=1.21.9 {
            Minecraft.getInstance().getItemModelResolver().updateForTopItem(state.items.get(i), goods.get(i),
                    ItemDisplayContext.GROUND, level, null, seed);
            //?} else {
            /*state.items.get(i).update(goods.get(i), ItemDisplayContext.GROUND, level, seed);
            *///?}
        }
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.shown == 0) {
            return;
        }
        pose.pushPose();
        // Laid out for a counter that faces north, then turned with the block.
        pose.translate(0.5F, TOP, 0.5F);
        turn(pose, -90.0F * state.turns);
        for (int i = 0; i < state.shown; i++) {
            pose.pushPose();
            // Front row first; a little turn for each, as if somebody had set them down.
            pose.translate((1 - i % 3) * 0.3F, 0.0F, i < 3 ? -0.17F : 0.17F);
            turn(pose, 180.0F + (i * 37 % 5 - 2) * 9.0F);
            pose.scale(SCALE, SCALE, SCALE);
            state.items.get(i).submit(pose, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
            pose.popPose();
        }
        pose.popPose();
    }

    private static void turn(PoseStack pose, float degrees) {
        //? if >=26.3 {
        pose.rotate(Axis.YP.rotationDegrees(degrees));
        //?} else {
        /*pose.mulPose(Axis.YP.rotationDegrees(degrees));
        *///?}
    }
}
