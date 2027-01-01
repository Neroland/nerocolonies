package za.co.neroland.nerocolonies.command;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import org.jetbrains.annotations.Nullable;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyPermissions;
import za.co.neroland.nerocolonies.colony.visitors.InnDesk;
import za.co.neroland.nerocolonies.colony.visitors.InnPolicy;
import za.co.neroland.nerocolonies.colony.visitors.InnView;
import za.co.neroland.nerolandcore.command.CommandArguments;

/**
 * {@code /nerocolonies inn …} (since 2.0.0): everything the Reception Desk's screen does, for the colony the player
 * stands in. {@link InnDesk} decides who may do what, exactly as it does for the screen.
 */
final class InnCommands {

    private static final String KEY = "command.nerocolonies.inn.";
    private static final String GUI = "gui.nerocolonies.inn.";

    private InnCommands() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> node() {
        LiteralArgumentBuilder<CommandSourceStack> policy = Commands.literal("policy");
        for (InnPolicy one : InnPolicy.values()) {
            policy.then(Commands.literal(one.id()).executes(ctx -> NeroColoniesCommands.runSafely(ctx.getSource(),
                    "inn policy", () -> change(ctx.getSource(), (player, colony) -> InnDesk.policy(player, colony,
                            one)))));
        }
        return Commands.literal("inn")
                .then(Commands.literal("info").executes(ctx -> NeroColoniesCommands.runSafely(ctx.getSource(),
                        "inn info", () -> info(ctx.getSource()))))
                .then(policy)
                .then(answer("welcome", true))
                .then(answer("decline", false));
    }

    /** The answer to a guest who asks to move in, by its number in {@code info}. */
    private static LiteralArgumentBuilder<CommandSourceStack> answer(String word, boolean yes) {
        return Commands.literal(word).then(Commands.argument("guest", CommandArguments.integer(1, InnView.MAX_GUESTS))
                .suggests(CommandArguments.suggest((ctx, builder) -> {
                    InnView view = look(ctx.getSource());
                    for (int i = 0; view != null && i < view.guests().size(); i++) {
                        InnView.Row one = view.guests().get(i);
                        if (!one.asks().isEmpty()) {
                            builder.suggest(Integer.toString(i + 1), Component.translatable(one.name()));
                        }
                    }
                    return builder.buildFuture();
                }))
                .executes(ctx -> NeroColoniesCommands.runSafely(ctx.getSource(), "inn " + word,
                        () -> change(ctx.getSource(), (player, colony) -> {
                            InnView view = view(ctx.getSource(), player, colony);
                            int number = IntegerArgumentType.getInteger(ctx, "guest");
                            if (view == null || number > view.guests().size()) {
                                return InnDesk.NO_GUEST;
                            }
                            int guest = view.guests().get(number - 1).guest();
                            return yes ? InnDesk.welcome(player, colony, guest)
                                    : InnDesk.decline(player, colony, guest);
                        }))));
    }

    private static int change(CommandSourceStack source, BiFunction<ServerPlayer, Colony, String> what) {
        ServerPlayer player = source.getPlayer();
        Colony colony = TradeCommands.usable(source, player);
        if (player == null || colony == null) {
            return 0;
        }
        String key = what.apply(player, colony);
        if (InnDesk.good(key)) {
            source.sendSuccess(() -> Component.translatable(key), false);
            return 1;
        }
        source.sendFailure(Component.translatable(key));
        return 0;
    }

    /** The Inn of the colony the player stands in, for suggestions, or null. */
    @Nullable
    private static InnView look(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        Colony colony = player == null ? null : TradeCommands.here(source);
        return colony == null || !TradeCommands.mayLook(player, colony) ? null : view(source, player, colony);
    }

    @Nullable
    private static InnView view(CommandSourceStack source, ServerPlayer player, Colony colony) {
        if (ColonyLife.isSandbox(source.getServer(), colony.colonyId())) {
            return InnView.exhibit(colony.name());
        }
        ServerLevel level = source.getServer().getLevel(colony.dimension());
        return level == null ? null
                : InnView.of(level, colony, ColonyPermissions.can(player, colony, ColonyPermissions.Action.PLAN));
    }

    private static int info(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        Colony colony = TradeCommands.usable(source, player);
        InnView view = player == null || colony == null ? null : view(source, player, colony);
        if (view == null) {
            return 0;
        }
        List<Component> lines = new ArrayList<>();
        lines.add(!view.enabled() ? Component.translatable(GUI + "off")
                : view.level() == 0 ? Component.translatable(GUI + "none")
                : Component.translatable(KEY + "header", view.name(), view.level(), view.guests().size(), view.room(),
                        view.fame()));
        if (view.enabled() && view.level() > 0) {
            lines.add(Component.translatable(KEY + "sums", view.came(), view.stayed(),
                    Component.translatable(view.policy().key())));
            lines.add(view.money() ? Component.translatable(GUI + "coins", view.coins(), view.till())
                    : Component.translatable(GUI + "goods", view.parcels()));
        }
        for (int i = 0; i < view.guests().size(); i++) {
            InnView.Row one = view.guests().get(i);
            Component line = Component.translatable(KEY + "guest", i + 1, Component.translatable(one.name()),
                    Component.translatable(one.kind().key()), one.joy(), one.hours());
            lines.add(one.asks().isEmpty() ? line : line.copy().append(" ").append(Component.translatable(GUI + "asks",
                    Component.translatable(one.asks()), one.skill())));
        }
        for (Component line : lines) {
            source.sendSuccess(() -> line, false);
        }
        return 1;
    }
}
