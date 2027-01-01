package za.co.neroland.nerocolonies.colony.duty;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.server.level.ServerLevel;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.content.DutyDefinition;
import za.co.neroland.nerocolonies.entity.ColonistEntity;

/**
 * The day's notices (since 1.15.0): a few things the Nerans ask for, drawn from the building's list by the day
 * number, each to be done once a day by any member. What was done today is a count of the colony's, never whose.
 */
public final class NoticeDuty {

    /**
     * One notice.
     *
     * @param line its place in the building's list, which also names it
     */
    public record Notice(int line, DutyDefinition.Job job, boolean done) {
    }

    private NoticeDuty() {
    }

    static Duties.Outcome run(ServerLevel level, Colony colony, Duties.Post post, @Nullable ColonistEntity neran) {
        List<Notice> notices = notices(level, colony);
        return notices.isEmpty() ? Duties.Outcome.not("nothing_to_ask")
                : Duties.Outcome.done(notices.stream().allMatch(Notice::done) ? "all_done" : "up");
    }

    /** Today's notices, or none without a hall. */
    public static List<Notice> notices(ServerLevel level, Colony colony) {
        Duties.Post post = Duties.active(level, colony, Duty.NOTICES);
        if (post == null) {
            return List.of();
        }
        ColonyJobs.Account account = ColonyJobs.get(level.getServer()).today(level.getServer(), colony.colonyId());
        List<DutyDefinition.Job> jobs = post.duty().jobs();
        List<Integer> real = new ArrayList<>();
        for (int i = 0; i < jobs.size(); i++) {
            DutyDefinition.Job job = jobs.get(i);
            if (job.goods().present() && job.reward().stream().allMatch(reward -> reward.present())) {
                real.add(i);
            }
        }
        long seed = account.day * 31L + colony.colonyId().getLeastSignificantBits();
        List<Notice> out = new ArrayList<>();
        for (int place : JobRules.pick(real.stream().map(i -> jobs.get(i).weight()).toList(),
                JobRules.notices(post.level()), seed)) {
            int line = real.get(place);
            out.add(new Notice(line, jobs.get(line), account.done.contains(line)));
        }
        return out;
    }
}
