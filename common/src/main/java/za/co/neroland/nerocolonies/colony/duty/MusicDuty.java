package za.co.neroland.nerocolonies.colony.duty;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.platform.VersionCompat;

/**
 * Concerts (since 1.15.0): plays a NeroNotes disk from colony storage at the bandstand, or a short song of the
 * band's own when there is none, and lifts morale. The disk stays in storage and is never changed. Concerts at
 * night count, but nobody has to hear them.
 */
final class MusicDuty {

    private static final Identifier DISK = Identifier.fromNamespaceAndPath("neronotes", "custom_disk");
    private static final String CONTENTS = "neronotes:disk_contents";
    private static final String MOD = "neronotes";

    private static final class Playing {
        private final Tune tune;
        private final BlockPos at;
        private final long from;
        private int next;

        private Playing(Tune tune, BlockPos at, long from) {
            this.tune = tune;
            this.at = at;
            this.from = from;
        }
    }

    private static final Map<UUID, Playing> PLAYING = new HashMap<>();
    private static final Map<UUID, Integer> TURN = new HashMap<>();

    private MusicDuty() {
    }

    static Duties.Outcome run(ServerLevel level, Colony colony, Duties.Post post, @Nullable ColonistEntity neran) {
        List<ItemStack> disks = new ArrayList<>();
        for (ItemStack stack : ColonyStorage.stacks(level.getServer(), colony.colonyId())) {
            if (ForeignData.is(stack, DISK)) {
                disks.add(stack);
            }
        }
        Tune tune = null;
        if (!disks.isEmpty()) {
            int turn = TURN.merge(colony.colonyId(), 1, Integer::sum);
            tune = ForeignData.read(disks.get(Math.floorMod(turn, disks.size())), CONTENTS)
                    .flatMap(contents -> contents.get("score").result()).map(Tune::read).orElse(null);
        }
        boolean own = tune == null;
        BlockPos at = post.placed().centre();
        long clock = VersionCompat.clockTime(level) % 24_000L;
        if (clock < 13_000L && level.isLoaded(at)) {
            PLAYING.put(colony.colonyId(), new Playing(own ? Tune.OWN : tune, at, level.getGameTime()));
        }
        int points = post.duty().moralePoints();
        // The band's own little song is nice; your music is better.
        Duties.cheer(level, colony, Duty.MUSIC, own ? Math.min(1, points) : points);
        return Duties.Outcome.done(own ? "own_song" : "disk");
    }

    /** Plays the notes of this tick. */
    static void play(ServerLevel level, Colony colony) {
        Playing now = PLAYING.isEmpty() ? null : PLAYING.get(colony.colonyId());
        if (now == null || !level.dimension().equals(colony.dimension())) {
            return;
        }
        long beat = level.getGameTime() - now.from;
        if (beat < 0 || beat > now.tune.length() || !level.isLoaded(now.at)) {
            PLAYING.remove(colony.colonyId());
            return;
        }
        List<Tune.Note> notes = now.tune.notes();
        int chord = 0;
        while (now.next < notes.size() && notes.get(now.next).at() <= beat) {
            Tune.Note note = notes.get(now.next++);
            if (chord++ < 8) {
                sound(level, now.at, note);
            }
        }
        if (chord > 0) {
            level.sendParticles(ParticleTypes.NOTE, now.at.getX() + 0.5D, now.at.getY() + 2.6D,
                    now.at.getZ() + 0.5D, 1, 1.5D, 0.4D, 1.5D, 1.0D);
        }
    }

    private static void sound(ServerLevel level, BlockPos at, Tune.Note note) {
        Identifier id = Identifier.tryParse(MOD + ":voice." + note.voice());
        SoundEvent voice = id == null ? null : BuiltInRegistries.SOUND_EVENT.getOptional(id).orElse(null);
        if (voice != null) {
            level.playSound(null, at, voice, SoundSource.RECORDS, 1.5F * note.volume(),
                    Tune.pitch(note.voice(), note.key()));
            return;
        }
        SoundEvent block = (note.voice().contains("bass") || note.voice().contains("drone")
                ? SoundEvents.NOTE_BLOCK_BASS : note.voice().contains("kick") ? SoundEvents.NOTE_BLOCK_BASEDRUM
                        : note.voice().contains("pluck") ? SoundEvents.NOTE_BLOCK_CHIME
                                : SoundEvents.NOTE_BLOCK_PLING).value();
        level.playSound(null, at, block, SoundSource.RECORDS, 1.5F * note.volume(), Tune.blockPitch(note.key()));
    }

    static boolean playing(UUID colony) {
        return PLAYING.containsKey(colony);
    }

    static void forget(UUID colony) {
        PLAYING.remove(colony);
        TURN.remove(colony);
    }

    static void clearCaches() {
        PLAYING.clear();
        TURN.clear();
    }
}
