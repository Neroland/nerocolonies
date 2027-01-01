package za.co.neroland.nerocolonies.colony.duty;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyProgress;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerolandcore.link.LinkSnapshotProvider;
import za.co.neroland.nerolandcore.link.NeroLinkRegistry;

/**
 * The watch (since 1.15.0): reads the events an event mod announces to everybody, through Neroland Core, and tells
 * the colony's members who are online about each one once. It asks as nobody (an all-zero id), so it can only ever
 * see what is public, and it drops the place the event mod gives. Session memory only.
 */
public final class WatchDuty {

    /** The module that announces events, and its two public sections. */
    private static final String EVENTS = "neroevents";
    private static final List<String> SECTIONS = List.of("upcoming", "active");

    private static final UUID NOBODY = new UUID(0L, 0L);

    /**
     * An event the colony knows of.
     *
     * @param startsAt the wall-clock time it begins, in milliseconds
     */
    public record Warning(String instance, String name, String advice, String severity, long startsAt,
            boolean started) {

        public long minutes(long wallMillis) {
            return Math.max(0L, (this.startsAt - wallMillis + 59_999L) / 60_000L);
        }
    }

    private static final Map<UUID, Set<String>> TOLD = new HashMap<>();
    private static final Map<UUID, List<Warning>> KNOWN = new HashMap<>();

    private WatchDuty() {
    }

    static Duties.Outcome run(ServerLevel level, Colony colony, Duties.Post post, @Nullable ColonistEntity neran) {
        LinkSnapshotProvider events = NeroLinkRegistry.snapshotProvider(EVENTS).orElse(null);
        if (events == null) {
            KNOWN.remove(colony.colonyId());
            return Duties.Outcome.not("no_events_mod");
        }
        List<Warning> seen = new ArrayList<>();
        String here = level.dimension().identifier().toString();
        for (String section : SECTIONS) {
            seen.addAll(read(events.snapshot(NOBODY, section, Map.of()), here, "active".equals(section)));
        }
        KNOWN.put(colony.colonyId(), List.copyOf(seen));
        Set<String> told = TOLD.computeIfAbsent(colony.colonyId(), key -> new HashSet<>());
        told.retainAll(seen.stream().map(Warning::instance).toList());
        long now = System.currentTimeMillis();
        for (Warning warning : seen) {
            if (told.add(warning.instance())) {
                tell(level, colony, post, warning, now);
            }
        }
        return Duties.Outcome.done(seen.isEmpty() ? "quiet" : "warned");
    }

    private static void tell(ServerLevel level, Colony colony, Duties.Post post, Warning warning, long now) {
        ColonyProgress.tellMembers(level.getServer(), colony, warning.started()
                ? Component.translatable("message.nerocolonies.jobs.watch.now", colony.name(), warning.name(),
                        warning.advice())
                : Component.translatable("message.nerocolonies.jobs.watch.soon", colony.name(), warning.name(),
                        warning.minutes(now), warning.advice()));
        if (level.isLoaded(post.placed().centre())) {
            level.playSound(null, post.placed().centre(), SoundEvents.BELL_BLOCK, SoundSource.NEUTRAL, 2.0F, 0.9F);
        }
    }

    /** The events in one section that touch this dimension. Anything unreadable is left out. */
    static List<Warning> read(@Nullable JsonObject section, String dimension, boolean started) {
        List<Warning> out = new ArrayList<>();
        JsonElement events = section == null ? null : section.get("events");
        if (!(events instanceof JsonArray rows)) {
            return out;
        }
        for (JsonElement element : rows) {
            if (!(element instanceof JsonObject row) || out.size() >= 16) {
                continue;
            }
            String where = text(row, "dimension");
            String instance = text(row, "instanceId");
            String name = text(row, "name").isEmpty() ? text(row, "title") : text(row, "name");
            if (instance.isEmpty() || name.isEmpty() || !where.isEmpty() && !where.equals(dimension)) {
                continue;
            }
            JsonElement at = row.get("startsAt");
            long starts = at != null && at.isJsonPrimitive() && at.getAsJsonPrimitive().isNumber() ? at.getAsLong()
                    : 0L;
            out.add(new Warning(instance, name, text(row, "whatToDo"), text(row, "severity"), starts, started));
        }
        return out;
    }

    private static String text(JsonObject row, String key) {
        JsonElement value = row.get(key);
        String text = value != null && value.isJsonPrimitive() ? value.getAsString() : "";
        return text.length() > 200 ? text.substring(0, 200) : text;
    }

    /** What the colony's watch knows of now: what is coming and what is going on. Empty without a watch. */
    public static List<Warning> warnings(UUID colony) {
        return KNOWN.getOrDefault(colony, List.of());
    }

    static void forget(UUID colony) {
        TOLD.remove(colony);
        KNOWN.remove(colony);
    }

    static void clearCaches() {
        TOLD.clear();
        KNOWN.clear();
    }
}
