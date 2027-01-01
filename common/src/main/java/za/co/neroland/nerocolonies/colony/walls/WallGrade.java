package za.co.neroland.nerocolonies.colony.walls;

import java.util.Locale;

import org.jetbrains.annotations.Nullable;

/** What a wall is made of (since 2.0.0), from weakest to strongest. Saved by number: append only. */
public enum WallGrade {
    WOOD,
    STONE,
    ALLOY;

    private static final WallGrade[] ALL = values();

    static WallGrade byNumber(int number) {
        return ALL[Math.max(0, Math.min(ALL.length - 1, number))];
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    @Nullable
    public static WallGrade byId(String id) {
        for (WallGrade grade : ALL) {
            if (grade.id().equals(id)) {
                return grade;
            }
        }
        return null;
    }
}
