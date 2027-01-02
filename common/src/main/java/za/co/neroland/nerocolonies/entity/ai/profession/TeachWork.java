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
import za.co.neroland.nerocolonies.colony.school.SchoolCycle;
import za.co.neroland.nerocolonies.colony.school.SchoolSites;
import za.co.neroland.nerocolonies.content.ProfessionDefinition;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.NeranStatus;

/**
 * The Teacher (since 2.0.0): stands at the board and teaches while somebody is called to class, and gets the
 * classroom ready between lessons.
 */
final class TeachWork {

    private TeachWork() {
    }

    static boolean work(ServerLevel level, ColonistEntity neran, Colony colony, ProfessionDefinition profession,
            BlockPos anchor) {
        if (!neran.getMainHandItem().is(Items.BOOK)) {
            neran.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOOK));
        }
        SchoolSites.Room room = SchoolCycle.lessonRoom(colony);
        if (room == null) {
            if (neran.status() == NeranStatus.TEACHING) {
                neran.setStatus(NeranStatus.WORKING);
            }
            room = SchoolCycle.room(colony);
            return room == null ? WorkSupport.atPost(neran, anchor, profession.workRadius())
                    : WorkSupport.atPost(neran, room.way(neran.blockPosition(), room.teacher()), 4);
        }
        if (neran.blockPosition().distManhattan(room.teacher()) > 0) {
            BlockPos to = room.way(neran.blockPosition(), room.teacher());
            neran.getNavigation().moveTo(to.getX() + 0.5D, to.getY(), to.getZ() + 0.5D, 0.9D);
            if (neran.blockPosition().distManhattan(room.teacher()) > 1) {
                return false;
            }
        }
        BlockPos at = room.middle();
        neran.getLookControl().setLookAt(at.getX() + 0.5D, at.getY() + 1.0D, at.getZ() + 0.5D);
        neran.setYBodyRot(room.front().toYRot());
        neran.setStatus(NeranStatus.TEACHING);
        SchoolCycle.taught(level, colony);
        if (neran.getRandom().nextInt(3) == 0) {
            //? if >=26.3 {
            neran.swing(net.minecraft.world.InteractionHand.MAIN_HAND,
                    net.minecraft.world.item.component.SwingAnimation.DEFAULT);
            //?} else {
            /*neran.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            *///?}
            BlockPos board = room.board();
            level.sendParticles(ParticleTypes.ENCHANT, board.getX() + 0.5D + room.front().getStepX() * 0.6D,
                    board.getY() + 0.9D, board.getZ() + 0.5D + room.front().getStepZ() * 0.6D, 5, 0.3D, 0.2D, 0.3D,
                    0.05D);
            level.playSound(null, neran.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.NEUTRAL, 0.5F, 1.0F);
        }
        return true;
    }
}
