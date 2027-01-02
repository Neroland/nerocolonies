package za.co.neroland.nerocolonies.command;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;

import org.jetbrains.annotations.Nullable;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyPermissions;
import za.co.neroland.nerocolonies.colony.mine.MineDesk;
import za.co.neroland.nerocolonies.colony.mine.MineView;
import za.co.neroland.nerolandcore.command.CommandArguments;

/**
 * {@code /nerocolonies mine …} (since 2.0.0): everything the Mine Desk's screen does, for the colony the player
 * stands in. {@link MineDesk} decides who may do what, exactly as it does for the screen.
 */
final class MineCommands {

    private static final String KEY = "command.nerocolonies.mine.";

    /** What one subcommand does for a player in a colony: the language key of what happened. */
    @FunctionalInterface
    private interface Act {
        String run(ServerPlayer player, Colony colony);
    }

    private MineCommands() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("mine")
                .then(Commands.literal("info").executes(ctx -> NeroColoniesCommands.runSafely(ctx.getSource(),
                        "mine info", () -> info(ctx.getSource()))))
                .then(run(Commands.literal("open"), "open", ctx -> MineDesk::open))
                .then(run(Commands.literal("start"), "start", ctx -> (player, colony) ->
                        MineDesk.dig(player, colony, true)))
                .then(run(Commands.literal("stop"), "stop", ctx -> (player, colony) ->
                        MineDesk.dig(player, colony, false)))
                .then(Commands.literal("depth").then(run(Commands.argument("blocks",
                        CommandArguments.integer(1, 320)), "depth", ctx -> (player, colony) ->
                        MineDesk.depth(player, colony, IntegerArgumentType.getInteger(ctx, "blocks")))))
                .then(Commands.literal("ore")
                        .then(run(Commands.literal("any"), "ore", ctx -> (player, colony) ->
                                MineDesk.ore(player, colony, null)))
                        .then(run(ore(), "ore", ctx -> (player, colony) ->
                                MineDesk.ore(player, colony, IdentifierArgument.getId(ctx, "ore")))))
                .then(Commands.literal("explore").then(run(find(), "explore", ctx -> (player, colony) ->
                        MineDesk.find(player, colony, IntegerArgumentType.getInteger(ctx, "find")))))
                .then(Commands.literal("close").then(run(Commands.literal("confirm"), "close",
                        ctx -> MineDesk::close)));
    }

    // --- arguments ----------------------------------------------------------

    private static RequiredArgumentBuilder<CommandSourceStack, Identifier> ore() {
        return Commands.argument("ore", IdentifierArgument.id())
                .suggests(CommandArguments.suggest((ctx, builder) -> {
                    MineView view = look(ctx.getSource());
                    if (view != null) {
                        String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
                        for (MineView.Ore ore : view.ores()) {
                            if (ore.id().toString().startsWith(typed) || ore.id().getPath().startsWith(typed)) {
                                builder.suggest(ore.id().toString(), name(ore));
                            }
                        }
                    }
                    return builder.buildFuture();
                }));
    }

    /** The number of something the Miners closed off, as {@code info} lists them. */
    private static RequiredArgumentBuilder<CommandSourceStack, Integer> find() {
        return Commands.argument("find", CommandArguments.integer(0, Integer.MAX_VALUE))
                .suggests(CommandArguments.suggest((ctx, builder) -> {
                    MineView view = look(ctx.getSource());
                    if (view != null) {
                        for (MineView.Seen find : view.finds()) {
                            if (!find.opened()) {
                                builder.suggest(Integer.toString(find.id()), seen(find));
                            }
                        }
                    }
                    return builder.buildFuture();
                }));
    }

    // --- running ------------------------------------------------------------

    private static <T extends ArgumentBuilder<CommandSourceStack, T>> T run(T node, String label,
            Function<CommandContext<CommandSourceStack>, Act> act) {
        return node.executes(ctx -> NeroColoniesCommands.runSafely(ctx.getSource(), "mine " + label,
                () -> act(ctx.getSource(), act.apply(ctx))));
    }

    private static int act(CommandSourceStack source, Act act) {
        ServerPlayer player = source.getPlayer();
        Colony colony = TradeCommands.usable(source, player);
        if (player == null || colony == null) {
            return 0;
        }
        String key = act.run(player, colony);
        if (MineDesk.good(key)) {
            source.sendSuccess(() -> Component.translatable(key), false);
            return 1;
        }
        source.sendFailure(Component.translatable(key));
        return 0;
    }

    /** The mine of the colony the player stands in, for suggestions, or null. */
    @Nullable
    private static MineView look(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        Colony colony = player == null ? null : TradeCommands.here(source);
        return colony == null || !TradeCommands.mayLook(player, colony) ? null : view(source, player, colony);
    }

    @Nullable
    private static MineView view(CommandSourceStack source, ServerPlayer player, Colony colony) {
        if (ColonyLife.isSandbox(source.getServer(), colony.colonyId())) {
            return MineView.exhibit(colony.name());
        }
        ServerLevel level = source.getServer().getLevel(colony.dimension());
        return level == null ? null
                : MineView.of(level, colony, ColonyPermissions.can(player, colony, ColonyPermissions.Action.PLAN));
    }

    // --- info ---------------------------------------------------------------

    private static int info(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        Colony colony = TradeCommands.usable(source, player);
        MineView view = player == null || colony == null ? null : view(source, player, colony);
        if (view == null) {
            return 0;
        }
        List<Component> lines = new ArrayList<>();
        if (!view.open()) {
            lines.add(Component.translatable(view.enabled() && view.headLevel() > 0 ? "gui.nerocolonies.mine.none"
                    : view.status().key()));
        } else {
            lines.add(Component.translatable(KEY + "header", view.name(), view.depth(), view.shaftDepth(),
                    view.dug()));
            lines.add(Component.translatable(KEY + "state", Component.translatable(view.status().key())));
            lines.add(Component.translatable(KEY + "ore", view.ores().stream()
                    .filter(ore -> ore.id().toString().equals(view.ore())).findFirst().map(MineCommands::name)
                    .orElse(Component.translatable("gui.nerocolonies.mine.any"))));
            for (MineView.Floor floor : view.floors()) {
                lines.add(Component.translatable(KEY + "level", floor.depth(), floor.percent()));
            }
            for (MineView.Seen find : view.finds()) {
                lines.add(Component.translatable(KEY + (find.opened() ? "find_open" : "find"), find.id(),
                        seen(find)));
            }
        }
        lines.forEach(line -> source.sendSuccess(() -> line, false));
        return 1;
    }

    private static Component seen(MineView.Seen find) {
        return Component.translatable(find.crystal() ? "gui.nerocolonies.mine.find.crystal"
                : "gui.nerocolonies.mine.find.cave", find.depth());
    }

    private static Component name(MineView.Ore ore) {
        if (!ore.name().isEmpty()) {
            return Component.translatable(ore.name());
        }
        return BuiltInRegistries.ITEM.containsKey(ore.icon())
                ? new ItemStack(BuiltInRegistries.ITEM.getValue(ore.icon())).getHoverName()
                : Component.literal(ore.id().toString());
    }
}
