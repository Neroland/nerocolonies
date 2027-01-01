package za.co.neroland.nerocolonies.link;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import java.util.Set;

import com.google.gson.JsonObject;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.colony.mine.MineCycle;
import za.co.neroland.nerocolonies.colony.mine.MineView;

/** The {@code mine} section (2.0.0): what it says, and that a level or a find is only ever a depth. */
class ColonyLinkMineTest {

    private static MineView view(boolean open) {
        return new MineView("Home", true, true, 2, open, 48, 96, 24, open, MineCycle.Status.SHAFT, "nerocolonies:iron",
                2, 48, 321L, List.of(), List.of(new MineView.Floor(24, 60, true)),
                List.of(new MineView.Seen(7, true, 24, false)));
    }

    @Test
    @DisplayName("a mine is depths, percents and kinds, never a position")
    void mine() {
        JsonObject row = new JsonObject();
        ColonyLinkMine.fill(row, view(true));
        assertEquals(Set.of("enabled", "mine_head", "open", "status", "max_depth", "digging", "depth", "shaft", "ore",
                "drill_bonus", "blocks_per_cycle", "dug", "levels", "finds"), row.keySet());
        assertEquals("shaft", row.get("status").getAsString());
        assertEquals(Set.of("kind", "depth", "opened"),
                row.getAsJsonArray("finds").get(0).getAsJsonObject().keySet());
        assertEquals(Set.of("depth", "percent"), row.getAsJsonArray("levels").get(0).getAsJsonObject().keySet());
    }

    @Test
    @DisplayName("without a mine there is nothing but what would be possible")
    void none() {
        JsonObject row = new JsonObject();
        ColonyLinkMine.fill(row, view(false));
        assertEquals(Set.of("enabled", "mine_head", "open", "status", "max_depth"), row.keySet());
        assertFalse(row.get("open").getAsBoolean());
    }
}
