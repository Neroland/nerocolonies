package za.co.neroland.nerocolonies.link;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.google.gson.JsonObject;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.colony.duty.Duties;
import za.co.neroland.nerocolonies.colony.duty.Duty;
import za.co.neroland.nerocolonies.colony.duty.NoticeDuty;
import za.co.neroland.nerocolonies.colony.duty.WatchDuty;
import za.co.neroland.nerocolonies.content.DutyDefinition;
import za.co.neroland.nerocolonies.content.ItemAmount;
import za.co.neroland.nerocolonies.content.ItemTarget;

/** The {@code building_jobs} section: its documented fields and nothing else. */
class ColonyLinkBuildingJobsTest {

    private static final ItemTarget PAPER = new ItemTarget(Optional.of(Identifier.parse("minecraft:paper")),
            Optional.empty(), 4);

    @Test
    void everyPartHasItsDocumentedFields() {
        JsonObject job = ColonyLinkBuildingJobs.job(Duty.CHARTS, "neromaps:survey_office_1", true, "no_paper",
                List.of(new Duties.Shortfall(PAPER, 4, 1)));
        assertEquals(Set.of("job", "building", "on", "state", "missing"), job.keySet());
        assertEquals("charts", job.get("job").getAsString());
        assertEquals(Set.of("item", "needed", "have"),
                job.getAsJsonArray("missing").get(0).getAsJsonObject().keySet());
        JsonObject notice = ColonyLinkBuildingJobs.notice(1, new NoticeDuty.Notice(7, new DutyDefinition.Job(PAPER,
                List.of(new ItemAmount(Identifier.parse("minecraft:emerald"), 2)), 1), false));
        assertEquals(Set.of("item", "notice", "count", "done", "reward"), notice.keySet());
        JsonObject event = ColonyLinkBuildingJobs.event(new WatchDuty.Warning("id", "Meteor shower", "Stay inside.",
                "high", 5L, false));
        assertEquals(Set.of("name", "advice", "severity", "starts_at", "started"), event.keySet());
    }
}
