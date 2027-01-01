package za.co.neroland.nerocolonies.colony.designs;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.plan.Plan;
import za.co.neroland.nerolandcore.plan.PlanCode;
import za.co.neroland.nerolandcore.plan.PlanLimits;
import za.co.neroland.nerolandcore.plan.PlanResult;

/**
 * Designs as files in {@code <world>/nerocolonies/designs} (since 1.16.0), so that a server's owner can hand them
 * out. A file holds one level as Neroland Core packs a plan: {@code name.plan}, and {@code name-2.plan} and
 * {@code name-3.plan} for the levels above it. A name has small letters, digits and underscores only, so it cannot
 * lead out of the folder, and a file is looked at only after its size is.
 */
public final class DesignFiles {

    private static final String ENDING = ".plan";
    private static final int MAX_NAME = 40;

    /** Most files this mod writes into the folder. */
    private static final int MAX_FILES = 256;

    /** Most names a screen shows. */
    public static final int MAX_LISTED = 64;

    private static final int MAX_LOOKED_AT = 2_048;

    private DesignFiles() {
    }

    private static Path folder(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("nerocolonies").resolve("designs");
    }

    /** A design's name as a file name. */
    static String nameOf(String name) {
        StringBuilder out = new StringBuilder();
        for (char letter : name.toLowerCase(Locale.ROOT).toCharArray()) {
            boolean plain = letter >= 'a' && letter <= 'z' || letter >= '0' && letter <= '9';
            if (plain) {
                out.append(letter);
            } else if (!out.isEmpty() && out.charAt(out.length() - 1) != '_') {
                out.append('_');
            }
        }
        while (!out.isEmpty() && out.charAt(out.length() - 1) == '_') {
            out.setLength(out.length() - 1);
        }
        if (out.length() > MAX_NAME - 3) {
            out.setLength(MAX_NAME - 3);
        }
        return out.isEmpty() ? "design" : out.toString();
    }

    /** Whether a name asked for by a player is one this class could have written. */
    static boolean safe(@Nullable String name) {
        if (name == null || name.isEmpty() || name.length() > MAX_NAME) {
            return false;
        }
        for (int i = 0; i < name.length(); i++) {
            char letter = name.charAt(i);
            if (!(letter >= 'a' && letter <= 'z' || letter >= '0' && letter <= '9' || letter == '_')) {
                return false;
            }
        }
        return true;
    }

    private static Path file(Path folder, String name, int level) {
        return folder.resolve(level <= 1 ? name + ENDING : name + "-" + level + ENDING);
    }

    /** The designs in the folder, by name; at most {@link #MAX_LISTED}. */
    public static List<String> list(MinecraftServer server) {
        return list(folder(server));
    }

    static List<String> list(Path folder) {
        List<String> names = new ArrayList<>();
        if (Files.isDirectory(folder)) {
            int looked = 0;
            try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "*" + ENDING)) {
                for (Path file : files) {
                    String name = file.getFileName().toString();
                    name = name.substring(0, name.length() - ENDING.length());
                    if (++looked > MAX_LOOKED_AT) {
                        break;
                    }
                    if (safe(name)) {
                        names.add(name);
                    }
                }
            } catch (IOException | java.nio.file.DirectoryIteratorException e) {
                return List.of();
            }
        }
        names.sort(null);
        return List.copyOf(names.subList(0, Math.min(names.size(), MAX_LISTED)));
    }

    /** Writes the levels of a design. Returns the name they have, or null when that failed. */
    @Nullable
    static String save(Path folder, String name, List<byte[]> levels) {
        try {
            Files.createDirectories(folder);
            String base = nameOf(name);
            String free = null;
            for (int n = 1; n < 100 && free == null; n++) {
                String tried = n == 1 ? base : base + "_" + n;
                if (!Files.exists(file(folder, tried, 1), LinkOption.NOFOLLOW_LINKS) || holds(folder, tried, levels)) {
                    free = tried;
                }
            }
            if (free == null || count(folder) + levels.size() > MAX_FILES) {
                return null;
            }
            for (int level = 1; level <= Design.MAX_LEVELS; level++) {
                Path file = file(folder, free, level);
                if (level > levels.size()) {
                    Files.deleteIfExists(file);
                    continue;
                }
                Path part = folder.resolve(free + ".part");
                Files.write(part, levels.get(level - 1));
                Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
            }
            return free;
        } catch (IOException | SecurityException e) {
            return null;
        }
    }

    @Nullable
    static String save(MinecraftServer server, String name, List<byte[]> levels) {
        return save(folder(server), name, levels);
    }

    private static boolean holds(Path folder, String name, List<byte[]> levels) throws IOException {
        for (int level = 1; level <= levels.size(); level++) {
            byte[] there = bytes(file(folder, name, level));
            if (there == null || !Arrays.equals(there, levels.get(level - 1))) {
                return false;
            }
        }
        return true;
    }

    private static int count(Path folder) throws IOException {
        int count = 0;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder)) {
            for (Path ignored : files) {
                if (++count > MAX_FILES) {
                    break;
                }
            }
        }
        return count;
    }

    /** A plain file's bytes; null when it is missing, not a plain file or too large to be a plan. */
    private static byte @Nullable [] bytes(Path file) throws IOException {
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > PlanCode.LONGEST_FILE) {
            return null;
        }
        try (java.io.InputStream in = Files.newInputStream(file)) {
            byte[] read = in.readNBytes(PlanCode.LONGEST_FILE + 1);
            return read.length > PlanCode.LONGEST_FILE ? null : read;
        }
    }

    /** The levels of a design in the folder; empty when any of its files cannot be read. */
    static List<Plan> load(Path folder, @Nullable String name, PlanLimits limits) {
        if (!safe(name)) {
            return List.of();
        }
        List<Plan> levels = new ArrayList<>();
        try {
            for (int level = 1; level <= Design.MAX_LEVELS; level++) {
                Path file = file(folder, name, level);
                if (!Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
                    break;
                }
                byte[] packed = bytes(file);
                PlanResult result = packed == null ? null : PlanCode.unpack(packed, limits);
                if (result == null || result.plan() == null) {
                    return List.of();
                }
                levels.add(result.plan());
            }
        } catch (IOException | SecurityException e) {
            return List.of();
        }
        return levels;
    }

    static List<Plan> load(MinecraftServer server, @Nullable String name, PlanLimits limits) {
        // A player may type the name of the design instead of the name of its file.
        return load(folder(server), name == null || safe(name) ? name : nameOf(name), limits);
    }
}
