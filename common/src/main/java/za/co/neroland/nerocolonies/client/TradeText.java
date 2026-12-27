package za.co.neroland.nerocolonies.client;

import net.minecraft.network.chat.Component;

/** How long something takes, in words, for the Trade Dock's screen and commands. Since 1.10.0. */
public final class TradeText {

    private TradeText() {
    }

    /** Whole seconds of real time for a number of ticks, rounded up so it never reads 0 too early. */
    public static long seconds(long ticks) {
        return Math.max(0L, (ticks + 19L) / 20L);
    }

    public static Component time(long ticks) {
        long seconds = seconds(ticks);
        if (seconds < 60L) {
            return Component.translatable("gui.nerocolonies.trade.time.seconds", seconds);
        }
        return seconds % 60L == 0L
                ? Component.translatable("gui.nerocolonies.trade.time.minutes", seconds / 60L)
                : Component.translatable("gui.nerocolonies.trade.time.both", seconds / 60L, seconds % 60L);
    }
}
