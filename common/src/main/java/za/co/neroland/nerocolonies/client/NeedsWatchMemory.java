package za.co.neroland.nerocolonies.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

/**
 * Remembers, on this computer only, which colonies the player had the needs overlay switched on for,
 * so it comes back after leaving and rejoining a world or server. Since 1.0.3.
 *
 * <p>The list holds colony ids only (random UUIDs the server gave each colony), most recent first,
 * at most {@value #MAX_ENTRIES}. A colony id is unique across worlds, so one list serves every world
 * and server: on joining, the client offers the whole list and the server picks the first colony
 * the player may still watch. Nothing here names a player, a place or a server.
 *
 * <p>The list operations are pure; {@link #load} and {@link #save} read and write a plain text file,
 * one id per line, and never throw.
 */
public final class NeedsWatchMemory {

    /** The most colony ids remembered. */
    public static final int MAX_ENTRIES = 16;

    /** The file name inside the instance's config directory. */
    public static final String FILE_NAME = "nerocolonies-needs-overlay.txt";

    private NeedsWatchMemory() {
    }

    /** {@code ids} with {@code colonyId} moved (or added) to the front, capped at {@value #MAX_ENTRIES}. */
    public static List<String> remember(List<String> ids, String colonyId) {
        if (!valid(colonyId)) {
            return List.copyOf(ids);
        }
        List<String> out = new ArrayList<>(ids.size() + 1);
        out.add(colonyId);
        for (String id : ids) {
            if (out.size() >= MAX_ENTRIES) {
                break;
            }
            if (!id.equals(colonyId)) {
                out.add(id);
            }
        }
        return List.copyOf(out);
    }

    /** {@code ids} without {@code colonyId}. */
    public static List<String> forget(List<String> ids, String colonyId) {
        List<String> out = new ArrayList<>(ids);
        out.remove(colonyId);
        return List.copyOf(out);
    }

    /** Whether {@code id} looks like a colony id (a UUID). */
    public static boolean valid(@Nullable String id) {
        if (id == null || id.isEmpty() || id.length() > 36) {
            return false;
        }
        try {
            UUID.fromString(id);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** The ids in {@code text}: one per line, invalid lines and duplicates skipped, capped. */
    public static List<String> parse(String text) {
        List<String> out = new ArrayList<>();
        for (String line : text.split("\\R")) {
            String id = line.trim();
            if (valid(id) && !out.contains(id)) {
                out.add(id);
                if (out.size() >= MAX_ENTRIES) {
                    break;
                }
            }
        }
        return List.copyOf(out);
    }

    /** {@code ids} as file text, one per line. */
    public static String format(List<String> ids) {
        StringBuilder text = new StringBuilder();
        for (String id : ids) {
            text.append(id).append('\n');
        }
        return text.toString();
    }

    /** Reads the list from {@code file}; empty if it is missing or unreadable. */
    public static List<String> load(@Nullable Path file) {
        if (file == null || !Files.isRegularFile(file)) {
            return List.of();
        }
        try {
            return parse(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException e) {
            return List.of();
        }
    }

    /** Writes the list to {@code file}, deleting it when the list is empty. Returns whether it worked. */
    public static boolean save(@Nullable Path file, List<String> ids) {
        if (file == null) {
            return false;
        }
        try {
            if (ids.isEmpty()) {
                Files.deleteIfExists(file);
            } else {
                Path parent = file.getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }
                Files.writeString(file, format(ids), StandardCharsets.UTF_8);
            }
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }
}
