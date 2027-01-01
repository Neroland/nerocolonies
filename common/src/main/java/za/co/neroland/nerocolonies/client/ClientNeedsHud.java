package za.co.neroland.nerocolonies.client;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import za.co.neroland.nerolandcore.client.notify.NeroNotifications;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.network.ColonySnapshotPayload;
import za.co.neroland.nerocolonies.network.NeedsHudPayload;
import za.co.neroland.nerocolonies.network.NeedsResumePayload;
import za.co.neroland.nerocolonies.network.NeedsWatchPayload;
import za.co.neroland.nerocolonies.platform.Services;

/**
 * The "Show colony needs" overlay: a small panel in the top-left corner listing what one colony is
 * short of, kept up to date by the server while the player plays. Since 1.0.0.
 *
 * <p>The player switches it on or off from the colony beacon's Needs tab ({@link #toggle}). The
 * server answers with a {@link NeedsHudPayload} and keeps sending fresh ones; a payload with
 * {@code present == false} switches the overlay off here too. Since 1.0.3 it comes back after
 * leaving and rejoining: {@link NeedsWatchMemory} keeps the watched colony ids on this computer, and
 * the first payload of a connection (the server sends one as the player joins) prompts the client to
 * offer them once with a {@link NeedsResumePayload}.
 *
 * <p>Each loader registers {@link #render} as a HUD layer and calls {@link #init} once from its client
 * setup, which keeps the panel's place in Neroland Core's shared notification stack (since 1.0.2), so
 * other mods' cards stack below it. Client-only; never loaded on a dedicated server.
 */
public final class ClientNeedsHud {

    private static final int MARGIN = 4;
    private static final int PAD = 4;
    private static final int LINE = 10;
    private static final int COLUMN_GAP = 8;
    private static final int MAX_NAME_WIDTH = 120;
    private static final int MAX_TITLE_WIDTH = 170;

    private static final int FILL = 0xB0101820;
    private static final int EDGE = 0xFF2A3A4D;
    private static final int ACCENT = 0xFF4FB3D9;  // colony cyan, as on the beacon
    private static final int TITLE = 0xFFD6ECFF;
    private static final int SUBTLE = 0xFF8DA0B4;
    private static final int PRIORITY = 0xFFE0B45B;

    private static volatile NeedsHudPayload current = NeedsHudPayload.STOP;

    /** The colony the player asked to watch, or empty; set as soon as they ask, before any answer. */
    private static volatile String watching = "";

    /** The bottom edge of the panel as last drawn, in GUI pixels from the top; 0 while it is not drawn. */
    private static volatile int bottom;

    /** Whether this connection has already offered the remembered colonies. */
    private static volatile boolean resumeOffered;

    /** The remembered colony ids, most recent first; loaded on first use. */
    private static List<String> remembered;

    private ClientNeedsHud() {
    }

    /**
     * Keeps the panel's place in Neroland Core's notification stack, so other mods' cards start below it.
     * Call once from each loader's client setup.
     */
    public static void init() {
        NeroNotifications.reserve(Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "colony_needs"),
                NeroNotifications.Corner.TOP_LEFT, ClientNeedsHud::bottom);
        ClientTour.init();
    }

    /** The bottom edge of the panel as last drawn, in GUI pixels from the top of the screen; 0 while hidden. */
    public static int bottom() {
        return bottom;
    }

    /** Handles {@link NeedsHudPayload}. Called on the client thread. */
    public static void accept(NeedsHudPayload payload) {
        if (!payload.present()) {
            if (!watching.isEmpty()) {
                // The server switched it off (no longer a member, colony gone): forget it here too.
                setRemembered(NeedsWatchMemory.forget(remembered(), watching));
            }
            current = NeedsHudPayload.STOP;
            watching = "";
            bottom = 0;
            offerResume();
            return;
        }
        current = payload;
        watching = payload.colonyId();
        resumeOffered = true;
        List<String> ids = remembered();
        if (ids.isEmpty() || !ids.get(0).equals(payload.colonyId())) {
            setRemembered(NeedsWatchMemory.remember(ids, payload.colonyId()));
        }
    }

    /** Leaving a world or server hides the overlay; it is offered back on the next connection. */
    public static void disconnected() {
        current = NeedsHudPayload.STOP;
        watching = "";
        bottom = 0;
        resumeOffered = false;
    }

    /** Once per connection: asks the server to switch the overlay back on for a remembered colony. */
    private static void offerResume() {
        if (resumeOffered) {
            return;
        }
        resumeOffered = true;
        List<String> ids = remembered();
        if (!ids.isEmpty()) {
            Services.NETWORK.sendToServer(new NeedsResumePayload(ids));
        }
    }

    private static synchronized List<String> remembered() {
        if (remembered == null) {
            remembered = NeedsWatchMemory.load(memoryFile());
        }
        return remembered;
    }

    private static synchronized void setRemembered(List<String> ids) {
        if (ids.equals(remembered)) {
            return;
        }
        remembered = ids;
        NeedsWatchMemory.save(memoryFile(), ids);
    }

    private static java.nio.file.Path memoryFile() {
        try {
            return Services.PLATFORM.getConfigDir().resolve(NeedsWatchMemory.FILE_NAME);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Whether the overlay is on for this colony (or has been asked for). */
    public static boolean isWatching(String colonyId) {
        return !colonyId.isEmpty() && colonyId.equals(watching);
    }

    /** Switches the overlay on for {@code colonyId}, or off if it is already on for it. */
    public static void toggle(String colonyId) {
        if (colonyId.isEmpty()) {
            return;
        }
        boolean on = !isWatching(colonyId);
        watching = on ? colonyId : "";
        if (!on) {
            current = NeedsHudPayload.STOP;
            bottom = 0;
            setRemembered(NeedsWatchMemory.forget(remembered(), colonyId));
        }
        Services.NETWORK.sendToServer(new NeedsWatchPayload(colonyId, on));
    }

    /** The HUD layer: this overlay and, since 2.0.0, the colony tour's panel below it. */
    public static void render(GuiGraphicsExtractor g) {
        renderNeeds(g);
        ClientTour.render(g, bottom, guiHidden(Minecraft.getInstance()));
    }

    /** Draws nothing unless the overlay is on and a list has arrived. */
    private static void renderNeeds(GuiGraphicsExtractor g) {
        NeedsHudPayload payload = current;
        if (!payload.present()) {
            bottom = 0;
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || guiHidden(mc)) {
            bottom = 0;
            return;
        }
        Font font = mc.font;
        List<ColonySnapshotPayload.NeedLine> needs = payload.needs();

        String title = clamp(font, Component.translatable("hud.nerocolonies.needs.title", payload.name())
                .getString(), MAX_TITLE_WIDTH);
        String[] names = new String[needs.size()];
        String[] counts = new String[needs.size()];
        int nameWidth = 0;
        int countWidth = 0;
        for (int i = 0; i < needs.size(); i++) {
            ColonySnapshotPayload.NeedLine line = needs.get(i);
            names[i] = clamp(font, name(line).getString(), MAX_NAME_WIDTH);
            counts[i] = Component.translatable("gui.nerocolonies.needs.count", line.have(), line.needed())
                    .getString();
            nameWidth = Math.max(nameWidth, font.width(names[i]));
            countWidth = Math.max(countWidth, font.width(counts[i]));
        }
        String empty = needs.isEmpty() ? Component.translatable("hud.nerocolonies.needs.none").getString() : "";
        int bodyWidth = needs.isEmpty() ? font.width(empty) : nameWidth + COLUMN_GAP + countWidth;
        int width = Math.max(font.width(title), bodyWidth) + 2 * PAD;
        int rows = Math.max(1, needs.size());
        int height = PAD + LINE + 2 + rows * LINE + PAD - 2;

        int x0 = MARGIN;
        int y0 = MARGIN;
        bottom = y0 + height + 1;  // the edge line's bottom
        g.fill(x0 - 1, y0 - 1, x0 + width + 1, y0 + height + 1, EDGE);
        g.fill(x0, y0, x0 + width, y0 + height, FILL);
        g.fill(x0, y0, x0 + 2, y0 + height, ACCENT);

        int x = x0 + PAD;
        int y = y0 + PAD;
        g.text(font, Component.literal(title), x, y, ACCENT, false);
        y += LINE + 2;
        if (needs.isEmpty()) {
            g.text(font, Component.literal(empty), x, y, SUBTLE, false);
            return;
        }
        int right = x0 + width - PAD;
        for (int i = 0; i < needs.size(); i++) {
            ColonySnapshotPayload.NeedLine line = needs.get(i);
            int colour = line.priority() ? PRIORITY : TITLE;
            g.text(font, Component.literal(names[i]), x, y, colour, false);
            g.text(font, Component.literal(counts[i]), right - font.width(counts[i]), y,
                    line.have() >= line.needed() ? SUBTLE : colour, false);
            y += LINE;
        }
    }

    /**
     * A need's display name. An item always has one. A tag has one only when some mod ships a
     * translation for it, so a tag without one is spelled out from its own id ({@code #c:ingots/iron}
     * reads "Any iron ingots") rather than shown as a raw id. Shared with the beacon's Needs tab.
     */
    public static Component name(ColonySnapshotPayload.NeedLine line) {
        if (Language.getInstance().has(line.nameKey())) {
            return Component.translatable(line.nameKey());
        }
        return tagName(line.label());
    }

    /** The name of a {@code #tag}, spelled out from its own id; anything else comes back as it is. */
    public static Component tagName(String label) {
        if (label.length() > 1 && label.charAt(0) == '#') {
            String path = label.substring(label.indexOf(':') + 1);
            if (path.startsWith("#")) {
                path = path.substring(1);
            }
            String[] parts = path.split("/");
            StringBuilder words = new StringBuilder();
            for (int i = parts.length - 1; i >= 0; i--) {
                if (parts[i].isEmpty()) {
                    continue;
                }
                if (words.length() > 0) {
                    words.append(' ');
                }
                words.append(parts[i].replace('_', ' '));
            }
            if (words.length() > 0) {
                return Component.translatable("gui.nerocolonies.needs.any", words.toString());
            }
        }
        return Component.literal(label);
    }

    /** Whether the player hid the HUD (F1). */
    private static boolean guiHidden(Minecraft mc) {
        //? if >=26.2 {
        return mc.gui.hud.isHidden();
        //?} else {
        /*return mc.options.hideGui;
        *///?}
    }

    private static String clamp(Font font, String text, int maxWidth) {
        if (font.width(text) <= maxWidth) {
            return text;
        }
        String ellipsis = "...";
        int budget = maxWidth - font.width(ellipsis);
        int fits = 0;
        while (fits < text.length() && font.width(text.substring(0, fits + 1)) <= budget) {
            fits++;
        }
        return text.substring(0, fits).trim() + ellipsis;
    }
}
