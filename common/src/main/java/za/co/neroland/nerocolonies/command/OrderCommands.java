package za.co.neroland.nerocolonies.command;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyPermissions;
import za.co.neroland.nerocolonies.colony.orders.OrderDesk;
import za.co.neroland.nerocolonies.colony.orders.OrderView;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerolandcore.command.CommandArguments;

/**
 * {@code /nerocolonies orders …} (since 1.13.0): everything the Order Board's screen does, for the colony the
 * player stands in. {@link OrderDesk} decides who may do what, exactly as it does for the screen.
 */
final class OrderCommands {

    private static final String KEY = "command.nerocolonies.orders.";

    /** What one subcommand does for a player in a colony. */
    @FunctionalInterface
    private interface Act {
        OrderDesk.Handed run(ServerPlayer player, Colony colony);
    }

    private OrderCommands() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("orders")
                .then(Commands.literal("info").executes(ctx -> NeroColoniesCommands.runSafely(ctx.getSource(),
                        "orders info", () -> info(ctx.getSource()))))
                .then(Commands.literal("makes").executes(ctx -> NeroColoniesCommands.runSafely(ctx.getSource(),
                        "orders makes", () -> makes(ctx.getSource()))))
                .then(Commands.literal("make").then(item().then(run(amount(), "make", ctx -> (player, colony) ->
                        said(OrderDesk.place(player, colony, IdentifierArgument.getId(ctx, "item"), amount(ctx),
                                false))))))
                .then(Commands.literal("keep").then(item().then(run(amount(), "keep", ctx -> (player, colony) ->
                        said(OrderDesk.place(player, colony, IdentifierArgument.getId(ctx, "item"), amount(ctx),
                                true))))))
                .then(Commands.literal("change").then(number().then(run(amount(), "change",
                        ctx -> (player, colony) -> said(OrderDesk.count(player, colony, number(ctx),
                                amount(ctx)))))))
                .then(Commands.literal("cancel").then(run(number(), "cancel", ctx -> (player, colony) ->
                        said(OrderDesk.cancel(player, colony, number(ctx))))))
                .then(Commands.literal("sooner").then(run(number(), "sooner", ctx -> (player, colony) ->
                        said(OrderDesk.move(player, colony, number(ctx), true)))))
                .then(Commands.literal("later").then(run(number(), "later", ctx -> (player, colony) ->
                        said(OrderDesk.move(player, colony, number(ctx), false)))))
                .then(run(Commands.literal("collect"), "collect", ctx -> OrderDesk::collect));
    }

    private static OrderDesk.Handed said(String key) {
        return new OrderDesk.Handed(key, null);
    }

    // --- arguments ----------------------------------------------------------

    /** Something this colony can make. */
    private static RequiredArgumentBuilder<CommandSourceStack, Identifier> item() {
        return Commands.argument("item", IdentifierArgument.id())
                .suggests(CommandArguments.suggest((ctx, builder) -> {
                    OrderView view = look(ctx.getSource());
                    if (view != null) {
                        String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
                        for (OrderView.Make make : view.makes()) {
                            if (make.item().toString().startsWith(typed) || make.item().getPath().startsWith(typed)) {
                                builder.suggest(make.item().toString());
                            }
                        }
                    }
                    return builder.buildFuture();
                }));
    }

    /** The number of an order, as {@code info} lists them. */
    private static RequiredArgumentBuilder<CommandSourceStack, Long> number() {
        return Commands.argument("order", CommandArguments.longArg(0L, Long.MAX_VALUE))
                .suggests(CommandArguments.suggest((ctx, builder) -> {
                    OrderView view = look(ctx.getSource());
                    if (view != null) {
                        for (OrderView.Row row : view.orders()) {
                            builder.suggest(Long.toString(row.id()), name(row.item()));
                        }
                    }
                    return builder.buildFuture();
                }));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Integer> amount() {
        // The server's own limit may be lower; the desk says so.
        return Commands.argument("amount", CommandArguments.integer(1, NeroColoniesConfig.LARGEST_ORDER));
    }

    private static long number(CommandContext<CommandSourceStack> ctx) {
        return LongArgumentType.getLong(ctx, "order");
    }

    private static int amount(CommandContext<CommandSourceStack> ctx) {
        return IntegerArgumentType.getInteger(ctx, "amount");
    }

    // --- running ------------------------------------------------------------

    private static <T extends ArgumentBuilder<CommandSourceStack, T>> T run(T node, String label,
            Function<CommandContext<CommandSourceStack>, Act> act) {
        return node.executes(ctx -> NeroColoniesCommands.runSafely(ctx.getSource(), "orders " + label,
                () -> act(ctx.getSource(), act.apply(ctx))));
    }

    private static int act(CommandSourceStack source, Act act) {
        ServerPlayer player = source.getPlayer();
        Colony colony = TradeCommands.usable(source, player);
        if (player == null || colony == null) {
            return 0;
        }
        OrderDesk.Handed answer = act.run(player, colony);
        Component line = answer.goods() == null ? Component.translatable(answer.key())
                : Component.translatable(answer.key(), answer.goods());
        if (OrderDesk.good(answer.key())) {
            source.sendSuccess(() -> line, false);
            return 1;
        }
        source.sendFailure(line);
        return 0;
    }

    /** The orders of the colony the player stands in, for suggestions, or null. */
    @org.jetbrains.annotations.Nullable
    private static OrderView look(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        Colony colony = player == null ? null : TradeCommands.here(source);
        return colony == null || !TradeCommands.mayLook(player, colony) ? null : view(source, player, colony);
    }

    private static OrderView view(CommandSourceStack source, ServerPlayer player, Colony colony) {
        return ColonyLife.isSandbox(source.getServer(), colony.colonyId()) ? OrderView.exhibit(colony.name())
                : OrderView.of(source.getServer(), colony,
                        ColonyPermissions.can(player, colony, ColonyPermissions.Action.PLAN));
    }

    // --- info ---------------------------------------------------------------

    private static int info(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        Colony colony = TradeCommands.usable(source, player);
        if (player == null || colony == null) {
            return 0;
        }
        OrderView view = view(source, player, colony);
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable(KEY + "header", view.name(), view.orders().size(), view.limit(),
                view.filled()));
        if (view.waiting() > 0) {
            lines.add(Component.translatable(KEY + "waiting", view.waiting()));
        }
        for (OrderView.Row row : view.orders()) {
            lines.add(Component.translatable(KEY + (row.keep() ? "keep" : "once"), row.id(), row.count(),
                    name(row.item()), row.have(), Component.translatable(OrderView.key(row.state()))));
            if (!row.lacks().isEmpty()) {
                List<String> parts = new ArrayList<>();
                for (OrderView.Lack lack : row.lacks()) {
                    parts.add(lack.count() + " " + lack.item());
                }
                lines.add(Component.translatable(KEY + "missing", String.join(", ", parts)));
            }
        }
        lines.forEach(line -> source.sendSuccess(() -> line, false));
        return Math.max(1, view.orders().size());
    }

    private static int makes(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        Colony colony = TradeCommands.usable(source, player);
        if (player == null || colony == null) {
            return 0;
        }
        List<OrderView.Make> makes = view(source, player, colony).makes();
        if (makes.isEmpty()) {
            source.sendSuccess(() -> Component.translatable(KEY + "makes_none"), false);
            return 0;
        }
        List<String> names = makes.stream().map(make -> "minecraft".equals(make.item().getNamespace())
                ? make.item().getPath() : make.item().toString()).sorted().toList();
        source.sendSuccess(() -> Component.translatable(KEY + "makes", names.size()), false);
        source.sendSuccess(() -> Component.literal(String.join(", ", names)), false);
        return names.size();
    }

    private static Component name(Identifier item) {
        return BuiltInRegistries.ITEM.containsKey(item)
                ? new ItemStack(BuiltInRegistries.ITEM.getValue(item)).getHoverName()
                : Component.literal(item.toString());
    }
}
