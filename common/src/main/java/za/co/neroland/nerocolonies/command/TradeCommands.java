package za.co.neroland.nerocolonies.command;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.client.TradeText;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyPermissions;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.colony.trade.ExpeditionKind;
import za.co.neroland.nerocolonies.colony.trade.TradeDesk;
import za.co.neroland.nerocolonies.colony.trade.TradeRules;
import za.co.neroland.nerocolonies.colony.trade.TradeView;
import za.co.neroland.nerocolonies.platform.VersionCompat;
import za.co.neroland.nerolandcore.command.CommandArguments;

/**
 * {@code /nerocolonies trade …} (since 1.10.0): everything the Trade Dock's screen does, for the colony
 * the player stands in. Other colonies are named. {@link TradeDesk} decides who may do what, exactly as
 * it does for the screen.
 */
final class TradeCommands {

    private static final String KEY = "command.nerocolonies.trade.";

    /** What one subcommand does for a player in a colony. Returns the answer's language key. */
    @FunctionalInterface
    private interface Act {
        String run(ServerPlayer player, Colony colony, MinecraftServer server);
    }

    private TradeCommands() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> node() {
        LiteralArgumentBuilder<CommandSourceStack> expedition = Commands.literal("expedition");
        for (ExpeditionKind kind : ExpeditionKind.values()) {
            expedition.then(Commands.literal(kind.id())
                    .then(run(Commands.argument("party", CommandArguments.integer(1, 64)), "expedition",
                            ctx -> (player, colony, server) -> TradeDesk.expedition(player, colony, kind,
                                    IntegerArgumentType.getInteger(ctx, "party")))));
        }
        return Commands.literal("trade")
                .then(Commands.literal("info")
                        .executes(ctx -> NeroColoniesCommands.runSafely(ctx.getSource(), "trade info",
                                () -> info(ctx.getSource()))))
                .then(Commands.literal("link").then(run(lastName(), "link", ctx -> (player, colony, server) ->
                        TradeDesk.link(player, colony, other(server, player, colony, name(ctx))))))
                .then(Commands.literal("unlink").then(run(lastName(), "unlink", ctx -> (player, colony, server) -> {
                    TradeView.Sister sister = sister(server, player, colony, name(ctx));
                    return sister == null ? TradeDesk.NOT_LINKED : TradeDesk.unlink(player, colony, sister.id());
                })))
                .then(Commands.literal("lane")
                        .then(Commands.literal("open").then(run(lastName(), "lane open",
                                ctx -> (player, colony, server) -> {
                                    TradeView.Sister sister = sister(server, player, colony, name(ctx));
                                    return sister == null ? TradeDesk.NOT_LINKED
                                            : TradeDesk.openLane(player, colony, sister.id());
                                })))
                        .then(Commands.literal("close").then(run(lastName(), "lane close",
                                ctx -> (player, colony, server) -> TradeDesk.closeLane(player, colony,
                                        lane(server, player, colony, name(ctx), false))))))
                .then(Commands.literal("order").then(firstName()
                        .then(Commands.argument("item", IdentifierArgument.id())
                                .suggests(CommandArguments.suggest((ctx, builder) -> {
                                    String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
                                    for (Identifier id : BuiltInRegistries.ITEM.keySet()) {
                                        if (id.toString().startsWith(typed) || id.getPath().startsWith(typed)) {
                                            builder.suggest(id.toString());
                                        }
                                    }
                                    return builder.buildFuture();
                                }))
                                .then(run(Commands.argument("amount",
                                                CommandArguments.integer(0, TradeRules.MAX_KEEP)), "order",
                                        ctx -> (player, colony, server) -> TradeDesk.order(player, colony,
                                                lane(server, player, colony, name(ctx), false),
                                                IdentifierArgument.getId(ctx, "item"),
                                                IntegerArgumentType.getInteger(ctx, "amount")))))))
                .then(Commands.literal("reserve").then(firstName()
                        .then(run(Commands.argument("items", CommandArguments.integer(0, TradeRules.MAX_KEEP)),
                                "reserve", ctx -> (player, colony, server) -> TradeDesk.reserve(player, colony,
                                        lane(server, player, colony, name(ctx), false),
                                        IntegerArgumentType.getInteger(ctx, "items"))))))
                .then(Commands.literal("price").then(firstName()
                        .then(run(Commands.argument("credits", CommandArguments.longArg(0L, TradeRules.MAX_PRICE)),
                                "price", ctx -> (player, colony, server) -> TradeDesk.ask(player, colony,
                                        lane(server, player, colony, name(ctx), false),
                                        LongArgumentType.getLong(ctx, "credits"))))))
                .then(Commands.literal("pay").then(firstName()
                        .then(run(Commands.argument("credits", CommandArguments.longArg(0L, TradeRules.MAX_PRICE)),
                                "pay", ctx -> (player, colony, server) -> TradeDesk.bid(player, colony,
                                        lane(server, player, colony, name(ctx), true),
                                        LongArgumentType.getLong(ctx, "credits"))))))
                .then(Commands.literal("pause").then(run(lastName(), "pause", ctx -> (player, colony, server) ->
                        TradeDesk.pause(player, colony, lane(server, player, colony, name(ctx), false), true))))
                .then(Commands.literal("resume").then(run(lastName(), "resume", ctx -> (player, colony, server) ->
                        TradeDesk.pause(player, colony, lane(server, player, colony, name(ctx), false), false))))
                .then(expedition);
    }

    // --- arguments ----------------------------------------------------------

    /** A colony name as the last argument: spaces need no quotes. */
    private static RequiredArgumentBuilder<CommandSourceStack, String> lastName() {
        return names(Commands.argument("name", CommandArguments.greedyString()), false);
    }

    /** A colony name with more to follow: one with spaces is quoted, and offered that way. */
    private static RequiredArgumentBuilder<CommandSourceStack, String> firstName() {
        return names(Commands.argument("name", CommandArguments.string()), true);
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> names(
            RequiredArgumentBuilder<CommandSourceStack, String> argument, boolean quote) {
        return argument.suggests(CommandArguments.suggest((ctx, builder) -> {
            ServerPlayer player = ctx.getSource().getPlayer();
            Colony colony = here(ctx.getSource());
            if (player != null && colony != null && mayLook(player, colony)) {
                String typed = builder.getRemaining().toLowerCase(Locale.ROOT).replace("\"", "");
                for (TradeView.Sister sister : view(ctx.getSource().getServer(), player, colony).sisters()) {
                    if (sister.name().toLowerCase(Locale.ROOT).startsWith(typed)) {
                        builder.suggest(quote ? StringArgumentType.escapeIfRequired(sister.name())
                                : sister.name());
                    }
                }
            }
            return builder.buildFuture();
        }));
    }

    private static String name(CommandContext<CommandSourceStack> ctx) {
        return StringArgumentType.getString(ctx, "name").trim();
    }

    // --- running ------------------------------------------------------------

    private static <T extends ArgumentBuilder<CommandSourceStack, T>> T run(T node, String label,
            java.util.function.Function<CommandContext<CommandSourceStack>, Act> act) {
        return node.executes(ctx -> NeroColoniesCommands.runSafely(ctx.getSource(), "trade " + label,
                () -> act(ctx.getSource(), act.apply(ctx))));
    }

    private static int act(CommandSourceStack source, Act act) {
        ServerPlayer player = source.getPlayer();
        Colony colony = usable(source, player);
        if (player == null || colony == null) {
            return 0;
        }
        MinecraftServer server = source.getServer();
        // An exhibit colony stores nothing, not even an empty account.
        String answer = ColonyLife.isSandbox(server, colony.colonyId()) ? TradeDesk.NOT_ALLOWED
                : act.run(player, colony, server);
        if (TradeDesk.good(answer)) {
            source.sendSuccess(() -> Component.translatable(answer), false);
            return 1;
        }
        source.sendFailure(Component.translatable(answer));
        return 0;
    }

    /** The colony the player stands in, or null after saying why there is none to act on. */
    @Nullable
    private static Colony usable(CommandSourceStack source, @Nullable ServerPlayer player) {
        if (player == null) {
            source.sendFailure(Component.translatable("command.nerocolonies.player_only"));
            return null;
        }
        Colony colony = here(source);
        if (colony == null) {
            source.sendFailure(Component.translatable("command.nerocolonies.colony.none_here"));
            return null;
        }
        if (!mayLook(player, colony)) {
            source.sendFailure(Component.translatable("command.nerocolonies.colony.no_access"));
            return null;
        }
        return colony;
    }

    @Nullable
    private static Colony here(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        return level == null || source.getServer() == null ? null : ColonyState.get(source.getServer())
                .colonyAt(level.dimension(), BlockPos.containing(source.getPosition()));
    }

    private static boolean mayLook(ServerPlayer player, Colony colony) {
        return VersionCompat.isGamemaster(player)
                || ColonyPermissions.effectiveRole(player, colony).member();
    }

    private static TradeView view(MinecraftServer server, ServerPlayer player, Colony colony) {
        return TradeView.of(server, colony, ColonyPermissions.can(player, colony, ColonyPermissions.Action.PLAN),
                other -> ColonyPermissions.can(player, other, ColonyPermissions.Action.PLAN));
    }

    /** A colony of this name that already has a tie with this one, or null. */
    @Nullable
    private static TradeView.Sister sister(MinecraftServer server, ServerPlayer player, Colony colony, String name) {
        for (TradeView.Sister sister : view(server, player, colony).sisters()) {
            if (sister.name().equalsIgnoreCase(name)) {
                return sister;
            }
        }
        return null;
    }

    /** The colony meant by a name: one with a tie first, then the only one of that name. */
    @Nullable
    private static Colony other(MinecraftServer server, ServerPlayer player, Colony colony, String name) {
        TradeView.Sister sister = sister(server, player, colony, name);
        return sister == null ? TradeDesk.named(server, player, name)
                : ColonyState.get(server).colony(sister.id());
    }

    /** The number of the lane to (or from) the colony of this name, or -1, which no lane has. */
    private static long lane(MinecraftServer server, ServerPlayer player, Colony colony, String name,
            boolean incoming) {
        TradeView view = view(server, player, colony);
        for (TradeView.Lane lane : incoming ? view.incoming() : view.lanes()) {
            if (lane.name().equalsIgnoreCase(name)) {
                return lane.id();
            }
        }
        return -1L;
    }

    // --- info ---------------------------------------------------------------

    private static int info(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        Colony colony = usable(source, player);
        if (player == null || colony == null) {
            return 0;
        }
        TradeView view = view(source.getServer(), player, colony);
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable(KEY + "header", view.name(), view.dockLevel(), view.lanes().size(),
                view.laneLimit()));
        lines.add(indent(Component.translatable("gui.nerocolonies.trade.totals", view.sent(), view.received())));
        if (view.onDock() > 0) {
            lines.add(indent(view.owed() > 0L
                    ? Component.translatable("gui.nerocolonies.trade.on_dock_owed", view.onDock(), view.owed())
                    : Component.translatable("gui.nerocolonies.trade.on_dock", view.onDock())));
        }
        for (TradeView.Sister sister : view.sisters()) {
            lines.add(Component.translatable(KEY + "sister", sister.name(),
                    Component.translatable(sister.tie().key())));
        }
        view.lanes().forEach(lane -> lane(lines, view, lane, false));
        view.incoming().forEach(lane -> lane(lines, view, lane, true));
        for (TradeView.Moving load : view.moving()) {
            Component name = load.name().isEmpty() ? Component.translatable("gui.nerocolonies.trade.gone")
                    : Component.literal(load.name());
            Component end = Component.translatable(load.incoming() ? "gui.nerocolonies.trade.from"
                    : "gui.nerocolonies.trade.to", name);
            lines.add(load.left() >= 0L && load.total() > 0L
                    ? Component.translatable(KEY + "load_timed", end, load.items(), TradeText.time(load.left()))
                    : Component.translatable(KEY + "load", end, load.items()));
        }
        TradeView.Away away = view.away();
        if (away.kind() != null) {
            lines.add(Component.translatable(KEY + "expedition", Component.translatable(away.kind().key()),
                    away.party(), TradeText.time(away.left())));
        }
        for (Component line : lines) {
            source.sendSuccess(() -> line, false);
        }
        return 1;
    }

    private static Component indent(Component line) {
        return Component.literal("  ").append(line);
    }

    private static void lane(List<Component> lines, TradeView view, TradeView.Lane lane, boolean incoming) {
        lines.add(Component.translatable(KEY + "lane",
                Component.translatable(incoming ? "gui.nerocolonies.trade.from" : "gui.nerocolonies.trade.to",
                        lane.name()), Component.translatable(lane.status().key())));
        for (TradeView.Order order : lane.orders()) {
            Component item = BuiltInRegistries.ITEM.containsKey(order.item())
                    ? new ItemStack(BuiltInRegistries.ITEM.getValue(order.item())).getHoverName()
                    : Component.literal(order.item().toString());
            lines.add(Component.translatable(KEY + "order", item, order.there(), order.keep(), order.loaded()));
        }
        if (view.money()) {
            MutableComponent price = Component.translatable(KEY + "price", lane.ask(), lane.bid());
            lines.add(price);
        }
    }
}
