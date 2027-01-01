package za.co.neroland.nerocolonies.command;

import java.util.Locale;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.tour.TourDesk;
import za.co.neroland.nerocolonies.colony.tour.TourRules;
import za.co.neroland.nerolandcore.command.CommandArguments;

/**
 * {@code /nerocolonies tour …} (since 2.0.0): a tour of the colony the player stands in, for everybody its beacon
 * offers one. {@link TourDesk} decides, exactly as it does for the screen.
 */
final class TourCommands {

    private TourCommands() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("tour")
                .executes(ctx -> run(ctx.getSource(), TourRules.Choice.FULL))
                .then(Commands.literal("full").executes(ctx -> run(ctx.getSource(), TourRules.Choice.FULL)))
                .then(Commands.literal("trade").then(Commands.argument("trade", IdentifierArgument.id())
                        .suggests(CommandArguments.suggest((ctx, builder) -> {
                            TourDesk.Choices choices = choices(ctx.getSource());
                            if (choices != null) {
                                String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
                                for (TourDesk.Trade trade : choices.trades()) {
                                    if (trade.id().startsWith(typed)
                                            || trade.id().substring(trade.id().indexOf(':') + 1).startsWith(typed)) {
                                        builder.suggest(trade.id(), Component.translatable(trade.nameKey()));
                                    }
                                }
                            }
                            return builder.buildFuture();
                        }))
                        .executes(ctx -> run(ctx.getSource(), new TourRules.Choice(TourRules.Kind.TRADE,
                                IdentifierArgument.getId(ctx, "trade").toString())))))
                .then(Commands.literal("mod").then(Commands.argument("mod", StringArgumentType.word())
                        .suggests(CommandArguments.suggest((ctx, builder) -> {
                            TourDesk.Choices choices = choices(ctx.getSource());
                            if (choices != null) {
                                String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
                                choices.mods().stream().filter(mod -> mod.startsWith(typed)).forEach(builder::suggest);
                            }
                            return builder.buildFuture();
                        }))
                        .executes(ctx -> run(ctx.getSource(), new TourRules.Choice(TourRules.Kind.MOD,
                                StringArgumentType.getString(ctx, "mod"))))))
                .then(Commands.literal("next").executes(ctx -> NeroColoniesCommands.runSafely(ctx.getSource(),
                        "tour next", () -> answer(ctx.getSource(), player -> TourDesk.next(player)))))
                .then(Commands.literal("stop").executes(ctx -> NeroColoniesCommands.runSafely(ctx.getSource(),
                        "tour stop", () -> answer(ctx.getSource(), player -> TourDesk.stop(player)))));
    }

    @Nullable
    private static TourDesk.Choices choices(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        Colony colony = player == null ? null : TradeCommands.here(source);
        return colony == null ? null : TourDesk.choices(player, colony);
    }

    private static int run(CommandSourceStack source, TourRules.Choice choice) {
        return NeroColoniesCommands.runSafely(source, "tour", () -> answer(source, player -> {
            Colony colony = TradeCommands.here(source);
            return colony == null ? "message.nerocolonies.needs.no_colony" : TourDesk.start(player, colony, choice);
        }));
    }

    private static int answer(CommandSourceStack source, java.util.function.Function<ServerPlayer, String> asked) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.translatable("command.nerocolonies.player_only"));
            return 0;
        }
        String key = asked.apply(player);
        if (key.isEmpty()) {
            return 1;
        }
        if (key.equals(TourDesk.STARTED)) {
            source.sendSuccess(() -> Component.translatable(key), false);
            return 1;
        }
        source.sendFailure(Component.translatable(key));
        return 0;
    }
}
