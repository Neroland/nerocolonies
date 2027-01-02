package za.co.neroland.nerocolonies.command;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;

import org.jetbrains.annotations.Nullable;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyPermissions;
import za.co.neroland.nerocolonies.colony.school.SchoolDesk;
import za.co.neroland.nerocolonies.colony.school.SchoolView;
import za.co.neroland.nerolandcore.command.CommandArguments;

/**
 * {@code /nerocolonies school …} (since 2.0.0): everything the School Board's screen does, for the colony the player
 * stands in. {@link SchoolDesk} decides who may do what, exactly as it does for the screen.
 */
final class SchoolCommands {

    private static final String KEY = "command.nerocolonies.school.";

    private SchoolCommands() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("school")
                .then(Commands.literal("info").executes(ctx -> NeroColoniesCommands.runSafely(ctx.getSource(),
                        "school info", () -> info(ctx.getSource()))))
                .then(Commands.literal("learn").then(neran()
                        .then(Commands.literal("none").executes(ctx -> NeroColoniesCommands.runSafely(
                                ctx.getSource(), "school learn", () -> learn(ctx.getSource(),
                                        IntegerArgumentType.getInteger(ctx, "neran"), null))))
                        .then(trade().executes(ctx -> NeroColoniesCommands.runSafely(ctx.getSource(),
                                "school learn", () -> learn(ctx.getSource(),
                                        IntegerArgumentType.getInteger(ctx, "neran"),
                                        IdentifierArgument.getId(ctx, "trade")))))));
    }

    /** The number of a Neran, as {@code info} lists them. */
    private static RequiredArgumentBuilder<CommandSourceStack, Integer> neran() {
        return Commands.argument("neran", CommandArguments.integer(1, SchoolView.MAX_PEOPLE))
                .suggests(CommandArguments.suggest((ctx, builder) -> {
                    SchoolView view = look(ctx.getSource());
                    if (view != null) {
                        for (int i = 0; i < view.people().size(); i++) {
                            if (view.people().get(i).entity() >= 0) {
                                builder.suggest(Integer.toString(i + 1), name(view.people().get(i)));
                            }
                        }
                    }
                    return builder.buildFuture();
                }));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Identifier> trade() {
        return Commands.argument("trade", IdentifierArgument.id())
                .suggests(CommandArguments.suggest((ctx, builder) -> {
                    SchoolView view = look(ctx.getSource());
                    if (view != null) {
                        String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
                        for (SchoolView.Trade trade : view.trades()) {
                            if (trade.id().toString().startsWith(typed) || trade.id().getPath().startsWith(typed)) {
                                builder.suggest(trade.id().toString(), Component.translatable(trade.name()));
                            }
                        }
                    }
                    return builder.buildFuture();
                }));
    }

    private static int learn(CommandSourceStack source, int number, @Nullable Identifier trade) {
        ServerPlayer player = source.getPlayer();
        Colony colony = TradeCommands.usable(source, player);
        SchoolView view = player == null || colony == null ? null : view(source, player, colony);
        if (view == null) {
            return 0;
        }
        String key = number > view.people().size() ? SchoolDesk.NO_NERAN
                : SchoolDesk.learn(player, colony, view.people().get(number - 1).entity(), trade);
        if (SchoolDesk.good(key)) {
            source.sendSuccess(() -> Component.translatable(key), false);
            return 1;
        }
        source.sendFailure(Component.translatable(key));
        return 0;
    }

    /** The School of the colony the player stands in, for suggestions, or null. */
    @Nullable
    private static SchoolView look(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        Colony colony = player == null ? null : TradeCommands.here(source);
        return colony == null || !TradeCommands.mayLook(player, colony) ? null : view(source, player, colony);
    }

    @Nullable
    private static SchoolView view(CommandSourceStack source, ServerPlayer player, Colony colony) {
        if (ColonyLife.isSandbox(source.getServer(), colony.colonyId())) {
            return SchoolView.exhibit(colony.name());
        }
        ServerLevel level = source.getServer().getLevel(colony.dimension());
        return level == null ? null
                : SchoolView.of(level, colony, ColonyPermissions.can(player, colony, ColonyPermissions.Action.PLAN));
    }

    private static int info(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        Colony colony = TradeCommands.usable(source, player);
        SchoolView view = player == null || colony == null ? null : view(source, player, colony);
        if (view == null) {
            return 0;
        }
        List<Component> lines = new ArrayList<>();
        lines.add(!view.enabled() ? Component.translatable("gui.nerocolonies.school.off")
                : view.level() == 0 ? Component.translatable("gui.nerocolonies.school.none")
                : Component.translatable(KEY + (view.teacher() ? "header" : "header.no_teacher"), view.name(),
                        view.level(), view.seats()));
        for (int i = 0; i < view.people().size(); i++) {
            SchoolView.Person one = view.people().get(i);
            Component line = Component.translatable(KEY + "person", i + 1, name(one), work(one));
            if (!one.talent().isEmpty()) {
                line = line.copy().append(" ").append(Component.translatable(one.child()
                        ? "gui.nerocolonies.school.leans" : "gui.nerocolonies.school.talent",
                        Component.translatable(one.talent())));
            }
            if (!one.wish().isEmpty()) {
                line = line.copy().append(" ").append(Component.translatable("gui.nerocolonies.school.learns",
                        Component.translatable(one.wish())));
            }
            lines.add(line);
        }
        lines.forEach(line -> source.sendSuccess(() -> line, false));
        return 1;
    }

    private static Component name(SchoolView.Person one) {
        return Component.translatable(one.name().isEmpty() ? "gui.nerocolonies.school.unnamed" : one.name());
    }

    private static Component work(SchoolView.Person one) {
        return one.child() ? Component.translatable("gui.nerocolonies.school.child")
                : one.trade().isEmpty() ? Component.translatable("gui.nerocolonies.school.no_trade")
                : Component.translatable(one.master() ? "gui.nerocolonies.school.master"
                        : "gui.nerocolonies.school.trade", Component.translatable(one.trade()), one.level());
    }
}
