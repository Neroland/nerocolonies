package za.co.neroland.nerocolonies.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

import za.co.neroland.nerocolonies.item.DesignBookItem;
import za.co.neroland.nerocolonies.item.MachineTagItem;

/**
 * A Machine Tag used on a machine tags it, instead of opening the machine's own screen. Since 1.14.0. A Design Book
 * marks any block, also one that would answer itself, like a door. Since 1.16.0.
 */
@Mixin(ServerPlayerGameMode.class)
public abstract class ServerPlayerGameModeMixin {

    @Inject(method = "useItemOn(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/level/Level;"
            + "Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/InteractionHand;"
            + "Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;",
            at = @At("HEAD"), cancellable = true)
    private void nerocolonies$machineTag(ServerPlayer user, Level level, ItemStack stack, InteractionHand hand,
            BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        if (stack.getItem() instanceof MachineTagItem && !user.isSpectator()
                && MachineTagItem.used(user, hit.getBlockPos())) {
            cir.setReturnValue(InteractionResult.SUCCESS);
        } else if (stack.getItem() instanceof DesignBookItem && !user.isSpectator()) {
            DesignBookItem.used(user, hit.getBlockPos());
            cir.setReturnValue(InteractionResult.SUCCESS);
        }
    }
}
