package za.co.neroland.nerocolonies.colony.duty;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.Population;
import za.co.neroland.nerocolonies.entity.ColonistEntity;

/**
 * Tournaments between Nerans (since 1.15.0): up to eight grown-ups play a knockout. Practice in a trade helps,
 * luck decides, the winner learns something for it and the whole colony is happier. No player takes part.
 */
final class GameDuty {

    private static final int MOST_PLAYERS = 8;
    private static final int WINNER_XP = 5;

    private GameDuty() {
    }

    static Duties.Outcome run(ServerLevel level, Colony colony, Duties.Post post, @Nullable ColonistEntity neran) {
        List<ColonistEntity> players = new ArrayList<>(Population.colonistsOf(level, colony));
        players.removeIf(player -> player.isChildNeran() || player.isGuard());
        if (players.size() < 2) {
            return Duties.Outcome.not("too_few_players");
        }
        Collections.shuffle(players, new java.util.Random(level.getRandom().nextLong()));
        players = players.subList(0, Math.min(MOST_PLAYERS, players.size()));
        ColonistEntity winner = players.get(JobRules.champion(
                players.stream().map(ColonistEntity::professionXp).toList(), () -> level.getRandom().nextDouble()));
        if (winner.professionId() != null) {
            winner.addProfessionXp(WINNER_XP);
        }
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, winner.getX(), winner.getY() + 1.6D, winner.getZ(), 16,
                0.5D, 0.5D, 0.5D, 0.0D);
        level.sendParticles(ParticleTypes.FIREWORK, winner.getX(), winner.getY() + 2.2D, winner.getZ(), 24,
                0.3D, 0.3D, 0.3D, 0.1D);
        level.playSound(null, winner.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.NEUTRAL, 0.7F, 1.2F);
        Duties.cheer(level, colony, Duty.GAMES, post.duty().moralePoints());
        return Duties.Outcome.done("played");
    }
}
