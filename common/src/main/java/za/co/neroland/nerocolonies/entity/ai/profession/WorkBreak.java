package za.co.neroland.nerocolonies.entity.ai.profession;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;

import za.co.neroland.nerocolonies.entity.ColonistEntity;

/**
 * A visible break: several swings on the same block, with cracks, hit sounds and block particles,
 * and only then does the block come out. One swing and a silent delete read as nothing happening.
 */
public final class WorkBreak {

    /** Swings before a block actually breaks. Cracks run from empty to nearly broken. */
    static final int STROKES = 5;

    private WorkBreak() {
    }

    /**
     * One stroke on {@code pos}. Returns true when this stroke is the one that breaks it. The caller
     * removes the block. A different block starts the cracks over.
     */
    static boolean finished(ServerLevel level, ColonistEntity neran, BlockPos pos, BlockState state) {
        WorkMemory memory = neran.workMemory();
        if (memory.breakPos == null || !memory.breakPos.equals(pos)) {
            clear(level, neran);
            memory.breakPos = pos.immutable();
            memory.breakStage = 0;
        }
        // A block takes longer than a work target lasts. Without this, a Neran far from its workplace
        // was called back before the block broke.
        memory.setTarget(pos, level.getGameTime());
        WorkSupport.strike(neran, pos);
        int cracks = Math.min(9, memory.breakStage * 2);
        level.destroyBlockProgress(neran.getId(), pos, cracks);
        hit(level, pos, state);
        memory.breakStage++;
        if (memory.breakStage < STROKES) {
            return false;
        }
        clear(level, neran);
        return true;
    }

    /** Drops the crack overlay. Called when the block breaks and when work stops. */
    public static void clear(ServerLevel level, ColonistEntity neran) {
        WorkMemory memory = neran.workMemory();
        if (memory.breakPos != null && level != null) {
            level.destroyBlockProgress(neran.getId(), memory.breakPos, -1);
        }
        memory.breakPos = null;
        memory.breakStage = 0;
    }

    private static void hit(ServerLevel level, BlockPos pos, BlockState state) {
        //? if >=26.4 {
        state.getSounds(level).hitSound().ifPresent(sound ->
                level.playSound(null, pos, sound.value(), SoundSource.BLOCKS, 0.7F, 0.9F));
        //?} else {
        /*SoundEvent sound = state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES)
                ? SoundEvents.WOOD_HIT : SoundEvents.STONE_HIT;
        level.playSound(null, pos, sound, SoundSource.BLOCKS, 0.7F, 0.9F);
        *///?}
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state),
                pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
                8, 0.25D, 0.25D, 0.25D, 0.05D);
    }
}
