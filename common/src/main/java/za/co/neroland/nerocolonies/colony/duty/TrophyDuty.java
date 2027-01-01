package za.co.neroland.nerocolonies.colony.duty;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerolandcore.trophy.TrophyApi;

/**
 * The Hall of Fame (since 1.15.0): the more trophies the colony's owner has earned, the more it lifts morale. The
 * number is read through Neroland Core when it is needed and not kept; which trophies they are is told to the
 * owner alone.
 */
public final class TrophyDuty {

    private static final int MOST_LINES = 20;

    private TrophyDuty() {
    }

    static Duties.Outcome run(ServerLevel level, Colony colony, Duties.Post post, @Nullable ColonistEntity neran) {
        if (!TrophyApi.hasRealProvider()) {
            return Duties.Outcome.not("no_trophies_mod");
        }
        if (!colony.hasOwner()) {
            return Duties.Outcome.not("no_owner");
        }
        int points = JobRules.trophyMorale(TrophyApi.earned(level.getServer(), colony.ownerId()).size(),
                post.duty().moralePoints());
        Duties.cheer(level, colony, Duty.TROPHIES, points);
        return points == 0 ? Duties.Outcome.not("no_trophies") : Duties.Outcome.done("honoured");
    }

    /** The owner's trophies for the owner's own eyes, or nothing for anybody else. */
    public static List<Component> shown(ServerPlayer viewer, ServerLevel level, Colony colony) {
        if (!colony.isOwner(viewer.getUUID()) || !TrophyApi.hasRealProvider()
                || Duties.active(level, colony, Duty.TROPHIES) == null) {
            return List.of();
        }
        List<Identifier> ids = new ArrayList<>(TrophyApi.earned(level.getServer(), viewer.getUUID()));
        ids.sort(java.util.Comparator.comparing(Identifier::toString));
        List<Component> out = new ArrayList<>();
        out.add(Component.translatable("message.nerocolonies.jobs.trophies", ids.size()));
        for (Identifier id : ids.subList(0, Math.min(MOST_LINES, ids.size()))) {
            out.add(Component.literal("  ").append(TrophyApi.definition(level.getServer(), id)
                    .<Component>map(trophy -> Component.translatable(trophy.title()))
                    .orElseGet(() -> Component.literal(id.toString()))));
        }
        if (ids.size() > MOST_LINES) {
            out.add(Component.translatable("message.nerocolonies.jobs.trophies.more", ids.size() - MOST_LINES));
        }
        return out;
    }
}
