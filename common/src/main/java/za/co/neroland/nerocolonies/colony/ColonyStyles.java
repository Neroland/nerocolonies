package za.co.neroland.nerocolonies.colony;

import java.util.Map;
import java.util.UUID;

import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.content.Blueprint;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.content.ColonyStyle;

/**
 * Building styles at run time: which style a colony builds in, and what a building looks like in a
 * style.
 *
 * <p>A style only changes a building's layout and materials (see {@link ColonyStyle}). Everything the
 * colony decides about a building — whether it may be built, its roles, its trades, its upgrades — reads
 * the plain blueprint; only the code that places, scans or measures a building's blocks asks for its
 * look through {@link #look}. The style a building was started in travels with it (the active build,
 * then the finished {@code Structure}), so a colony that changes style keeps its standing buildings and
 * the change applies to the next building it starts.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> a style choice belongs to the colony, not to a person. Nothing here
 * records who chose it.
 */
public final class ColonyStyles {

    private ColonyStyles() {
    }

    /**
     * The blueprint {@code blueprintId} as it looks in {@code style}: the style's version when the style
     * is loaded and restyles that building, otherwise the plain blueprint. {@code null} when the
     * blueprint itself is not loaded.
     */
    @Nullable
    public static Blueprint look(MinecraftServer server, @Nullable Identifier blueprintId, @Nullable Identifier style) {
        if (blueprintId == null) {
            return null;
        }
        Blueprint base = ColonyDefinitions.blueprintsForServer(server).get(blueprintId);
        if (base == null) {
            return null;
        }
        return look(ColonyDefinitions.stylesForServer(server), base, style);
    }

    /** {@link #look(MinecraftServer, Identifier, Identifier)} over a given style map. Pure. */
    public static Blueprint look(Map<Identifier, ColonyStyle> styles, Blueprint base, @Nullable Identifier style) {
        if (style == null) {
            return base;
        }
        ColonyStyle found = styles.get(style);
        Blueprint variant = found == null ? null : found.variants().get(base.id());
        return variant == null ? base : variant;
    }

    /** The colony's chosen style, or {@code null} for the standard look (or a style no longer loaded). */
    @Nullable
    public static Identifier styleOf(MinecraftServer server, UUID colonyId) {
        ColonyLife.Life life = ColonyLife.get(server).peek(colonyId);
        Identifier style = life == null ? null : life.style();
        return style != null && ColonyDefinitions.stylesForServer(server).containsKey(style) ? style : null;
    }

    /** What {@link #set} did. */
    public enum Result {
        DONE, ALREADY, NOT_ALLOWED, UNKNOWN_STYLE, NO_COLONY
    }

    /**
     * Sets the style the colony builds new buildings in; {@code null} or {@link ColonyStyle#STANDARD}
     * returns it to the standard look. Owner or Chief ({@link ColonyPermissions.Action#PLAN}).
     */
    public static Result set(MinecraftServer server, Colony colony, ColonyPermissions.Role actor,
            @Nullable Identifier style) {
        if (!ColonyPermissions.allows(actor, ColonyPermissions.Action.PLAN, false)) {
            return Result.NOT_ALLOWED;
        }
        if (ColonyState.get(server).colony(colony.colonyId()) == null) {
            return Result.NO_COLONY;
        }
        Identifier wanted = style == null || ColonyStyle.STANDARD.equals(style) ? null : style;
        if (wanted != null && !ColonyDefinitions.stylesForServer(server).containsKey(wanted)) {
            return Result.UNKNOWN_STYLE;
        }
        ColonyLife store = ColonyLife.get(server);
        ColonyLife.Life life = store.life(colony.colonyId());
        if (java.util.Objects.equals(life.style(), wanted)) {
            return Result.ALREADY;
        }
        life.setStyle(wanted);
        store.touch();
        ColonyBuildings.invalidate(colony.colonyId());
        za.co.neroland.nerocolonies.network.ColonySync.refresh(server, colony.colonyId());
        return Result.DONE;
    }

    /** Lang key for a {@link Result}. */
    public static String messageKey(Result result) {
        return switch (result) {
            case DONE -> "message.nerocolonies.style.set";
            case ALREADY -> "message.nerocolonies.style.already";
            case NOT_ALLOWED -> "message.nerocolonies.role.not_allowed";
            case UNKNOWN_STYLE -> "message.nerocolonies.style.unknown";
            case NO_COLONY -> "message.nerocolonies.style.no_colony";
        };
    }
}
