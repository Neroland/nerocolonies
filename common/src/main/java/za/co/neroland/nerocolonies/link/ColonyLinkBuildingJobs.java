package za.co.neroland.nerocolonies.link;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.duty.Duties;
import za.co.neroland.nerocolonies.colony.duty.Duty;
import za.co.neroland.nerocolonies.colony.duty.NoticeDuty;
import za.co.neroland.nerocolonies.colony.duty.WatchDuty;
import za.co.neroland.nerocolonies.content.ItemAmount;
import za.co.neroland.nerocolonies.content.ItemTarget;

/**
 * The {@code building_jobs} section (schema 7, 1.15.0): the jobs each colony's buildings give, how they go, the
 * day's notices and the events the watch knows of. It never says which faction the owner chose, whose trophies or
 * companions a job looks at, who handed something in, or where anything is.
 */
final class ColonyLinkBuildingJobs {

    private ColonyLinkBuildingJobs() {
    }

    /** One row per colony. */
    static JsonObject jobs(MinecraftServer server, UUID playerId, List<Colony> colonies) {
        JsonArray rows = new JsonArray();
        for (Colony colony : colonies) {
            JsonObject row = ColonyLinkSections.row(server, colony, playerId);
            JsonArray jobs = new JsonArray();
            JsonArray notices = new JsonArray();
            ServerLevel level = server.getLevel(colony.dimension());
            if (level != null) {
                for (Map.Entry<Duty, Duties.Post> entry : Duties.posts(level, colony).entrySet()) {
                    Duty duty = entry.getKey();
                    Duties.Outcome last = Duties.last(colony.colonyId(), duty);
                    jobs.add(job(duty, entry.getValue().placed().structure().blueprint().toString(),
                            Duties.on(server, colony, duty), Duties.state(level, colony, duty),
                            last == null ? List.of() : last.lacks()));
                }
                int number = 0;
                for (NoticeDuty.Notice notice : NoticeDuty.notices(level, colony)) {
                    notices.add(notice(++number, notice));
                }
            }
            row.add("jobs", jobs);
            row.add("notices", notices);
            JsonArray events = new JsonArray();
            WatchDuty.warnings(colony.colonyId()).forEach(warning -> events.add(event(warning)));
            row.add("events", events);
            row.addProperty("morale", Duties.morale(colony.colonyId()));
            rows.add(row);
        }
        return ColonyLinkSections.wrap(server, playerId, rows);
    }

    static JsonObject job(Duty duty, String building, boolean on, String state, List<Duties.Shortfall> lacks) {
        JsonObject out = new JsonObject();
        out.addProperty("job", duty.id());
        out.addProperty("building", building);
        out.addProperty("on", on);
        out.addProperty("state", state);
        JsonArray missing = new JsonArray();
        for (Duties.Shortfall lack : lacks) {
            JsonObject part = goods(lack.target());
            part.addProperty("needed", lack.needed());
            part.addProperty("have", lack.have());
            missing.add(part);
        }
        out.add("missing", missing);
        return out;
    }

    static JsonObject notice(int number, NoticeDuty.Notice notice) {
        JsonObject out = goods(notice.job().goods());
        out.addProperty("notice", number);
        out.addProperty("count", notice.job().goods().count());
        out.addProperty("done", notice.done());
        JsonArray reward = new JsonArray();
        for (ItemAmount part : notice.job().reward()) {
            JsonObject entry = new JsonObject();
            entry.addProperty("item", part.item().toString());
            entry.addProperty("count", part.count());
            reward.add(entry);
        }
        out.add("reward", reward);
        return out;
    }

    static JsonObject event(WatchDuty.Warning warning) {
        JsonObject out = new JsonObject();
        out.addProperty("name", warning.name());
        out.addProperty("advice", warning.advice());
        out.addProperty("severity", warning.severity());
        out.addProperty("starts_at", warning.startsAt());
        out.addProperty("started", warning.started());
        return out;
    }

    private static JsonObject goods(ItemTarget target) {
        JsonObject out = new JsonObject();
        target.item().ifPresent(id -> out.addProperty("item", id.toString()));
        target.tag().ifPresent(id -> out.addProperty("tag", id.toString()));
        return out;
    }
}
