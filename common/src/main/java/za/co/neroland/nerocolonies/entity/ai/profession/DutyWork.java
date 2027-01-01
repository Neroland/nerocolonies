package za.co.neroland.nerocolonies.entity.ai.profession;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.duty.Duties;
import za.co.neroland.nerocolonies.colony.duty.Duty;
import za.co.neroland.nerocolonies.content.ProfessionDefinition;
import za.co.neroland.nerocolonies.entity.ColonistEntity;

/**
 * The trades whose work is a building's job (since 1.15.0): Scout, Lookout, Clerk, Cartographer, Musician, Envoy,
 * Curator, Host and Mechanic. The Neran walks from place to place in its building and works there; when the job is
 * due it does it ({@link Duties#perform}). In between it keeps busy, so the building always looks used.
 */
final class DutyWork {

    /** Strokes at one place before it moves on or does the job. */
    private static final int STROKES = 4;
    private static final int STALL = 15;

    private DutyWork() {
    }

    static boolean work(ServerLevel level, ColonistEntity neran, Colony colony, ProfessionDefinition profession,
            BlockPos anchor) {
        List<Duty> jobs = Duties.of(level, colony, neran.professionId());
        if (jobs.isEmpty()) {
            boolean there = WorkSupport.atPost(neran, anchor, profession.workRadius());
            if (there && ColonyLife.isSandbox(level.getServer(), colony.colonyId())) {
                for (Duty duty : Duty.values()) {
                    if (duty.trade().equals(neran.professionId())) { // the gallery: only the looks of it
                        show(neran, duty);
                        stroke(level, neran, duty);
                    }
                }
            }
            return there;
        }
        WorkMemory memory = neran.workMemory();
        Duty job = jobs.stream().filter(duty -> Duties.due(level, colony, duty)).findFirst()
                .orElse(jobs.get((int) Math.floorMod(level.getGameTime() / 1_200L, (long) jobs.size())));
        Duties.Post post = Duties.post(level, colony, job);
        if (post == null) {
            return WorkSupport.atPost(neran, anchor, profession.workRadius());
        }
        show(neran, job);
        if (memory.dutySpot == null || !WorkSupport.standable(level, memory.dutySpot)) {
            memory.dutySpot = spot(level, neran, post.placed().centre());
            memory.dutyStrokes = 0;
            memory.dutyStall = 0;
        }
        if (memory.dutySpot == null) {
            return WorkSupport.atPost(neran, anchor, profession.workRadius());
        }
        if (!WorkSupport.reach(neran, memory.dutySpot)) {
            if (++memory.dutyStall > STALL) {
                memory.dutySpot = null; // cannot get there: try another place
            }
            return false;
        }
        memory.dutyStall = 0;
        stroke(level, neran, job);
        if (++memory.dutyStrokes < STROKES) {
            return true;
        }
        memory.dutySpot = null;
        Duties.perform(level, colony, job, neran);
        return true;
    }

    /** A place to stand in the building, another one each time. */
    @Nullable
    private static BlockPos spot(ServerLevel level, ColonistEntity neran, BlockPos centre) {
        for (int i = 0; i < 24; i++) {
            BlockPos near = centre.offset(neran.getRandom().nextInt(7) - 3, 0, neran.getRandom().nextInt(7) - 3);
            for (int dy = 1; dy >= -2; dy--) {
                BlockPos pos = near.above(dy);
                if (level.isLoaded(pos) && WorkSupport.standable(level, pos)
                        && pos.distSqr(neran.blockPosition()) > 1.0D) {
                    return pos;
                }
            }
        }
        return null;
    }

    private static void show(ColonistEntity neran, Duty job) {
        WorkLedger.note(neran, WorkLedger.Task.valueOf(job.name()), WorkLedger.Result.NONE, false);
        Identifier id = Identifier.parse(job.held());
        if (BuiltInRegistries.ITEM.containsKey(id)
                && !neran.getMainHandItem().is(BuiltInRegistries.ITEM.getValue(id))
                && !WorkSupport.isOwnTool(neran, neran.getMainHandItem())) {
            neran.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(BuiltInRegistries.ITEM.getValue(id)));
        }
    }

    private static void stroke(ServerLevel level, ColonistEntity neran, Duty job) {
        //? if >=26.3 {
        neran.swing(net.minecraft.world.InteractionHand.MAIN_HAND,
                net.minecraft.world.item.component.SwingAnimation.DEFAULT);
        //?} else {
        /*neran.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        *///?}
        ParticleOptions sign = switch (job) {
            case MUSIC -> ParticleTypes.NOTE;
            case RELICS, TROPHIES -> ParticleTypes.WAX_ON;
            case ROBOTS -> ParticleTypes.ELECTRIC_SPARK;
            case GAMES -> ParticleTypes.HAPPY_VILLAGER;
            case WATCH -> ParticleTypes.END_ROD;
            default -> ParticleTypes.ENCHANT;
        };
        level.sendParticles(sign, neran.getX(), neran.getY() + 1.9D, neran.getZ(), 3, 0.25D, 0.15D, 0.25D, 0.02D);
        SoundEvent sound = switch (job) {
            case CHARTS, NOTICES, DELIVERIES, PATTERNS -> SoundEvents.VILLAGER_WORK_CARTOGRAPHER;
            case ROBOTS -> SoundEvents.VILLAGER_WORK_TOOLSMITH;
            case WATCH -> SoundEvents.SPYGLASS_USE;
            default -> null;
        };
        if (sound != null && neran.getRandom().nextInt(3) == 0) {
            level.playSound(null, neran.blockPosition(), sound, SoundSource.NEUTRAL,
                    job == Duty.ROBOTS ? 0.15F : 0.5F, 1.2F);
        }
    }
}
