package za.co.neroland.nerocolonies.entity.ai.profession;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.visitors.Inn;
import za.co.neroland.nerocolonies.content.ProfessionDefinition;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.NeranStatus;
import za.co.neroland.nerocolonies.entity.VisitorEntity;

/**
 * The Innkeeper (since 2.0.0): stands behind the Reception Desk, writes the guests into the book and looks up when
 * one comes near. What a host does for the visitors' joy counts in the colony cycle, at the desk or not.
 */
final class InnWork {

    private static final double GREETS = 6.0D;

    private InnWork() {
    }

    static boolean work(ServerLevel level, ColonistEntity neran, Colony colony, ProfessionDefinition profession,
            BlockPos anchor) {
        if (!neran.getMainHandItem().is(Items.WRITABLE_BOOK)) {
            neran.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.WRITABLE_BOOK));
        }
        BlockPos behind = Inn.behindDesk(level, colony);
        BlockPos desk = Inn.desk(level, colony);
        if (behind == null || desk == null) {
            return WorkSupport.atPost(neran, anchor, profession.workRadius());
        }
        if (!neran.blockPosition().equals(behind)) {
            neran.getNavigation().moveTo(behind.getX() + 0.5D, behind.getY(), behind.getZ() + 0.5D, 0.9D);
            if (!WorkSupport.atPost(neran, behind, 1)) {
                return false; // two cells off is still the guests' side of the desk
            }
        }
        neran.setStatus(NeranStatus.WORKING);
        VisitorEntity guest = level.getNearestEntity(VisitorEntity.class,
                net.minecraft.world.entity.ai.targeting.TargetingConditions.forNonCombat().range(GREETS), neran,
                neran.getX(), neran.getY(), neran.getZ(), neran.getBoundingBox().inflate(GREETS, 2.0D, GREETS));
        if (guest != null) {
            neran.getLookControl().setLookAt(guest, 30.0F, 30.0F);
        } else {
            neran.getLookControl().setLookAt(desk.getX() + 0.5D, desk.getY() + 0.9D, desk.getZ() + 0.5D);
        }
        if (neran.getRandom().nextInt(guest == null ? 6 : 3) == 0) {
            //? if >=26.3 {
            neran.swing(net.minecraft.world.InteractionHand.MAIN_HAND,
                    net.minecraft.world.item.component.SwingAnimation.DEFAULT);
            //?} else {
            /*neran.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            *///?}
            if (guest != null) {
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER, desk.getX() + 0.5D, desk.getY() + 1.2D,
                        desk.getZ() + 0.5D, 3, 0.3D, 0.1D, 0.3D, 0.0D);
            }
            level.playSound(null, desk, SoundEvents.BOOK_PAGE_TURN, SoundSource.NEUTRAL, 0.5F, 1.0F);
        }
        return true;
    }
}
