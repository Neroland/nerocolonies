package za.co.neroland.nerocolonies.command;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiFunction;
import java.util.function.Function;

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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyPermissions;
import za.co.neroland.nerocolonies.colony.designs.Design;
import za.co.neroland.nerocolonies.colony.designs.DesignDesk;
import za.co.neroland.nerocolonies.colony.designs.DesignView;
import za.co.neroland.nerocolonies.content.ProfessionDefinition;
import za.co.neroland.nerolandcore.command.CommandArguments;

/**
 * {@code /nerocolonies designs …} (since 1.16.0): what the Design Book's screen does, for the colony the player
 * stands in. {@link DesignDesk} decides who may do what, exactly as it does for the screen. Share codes are too long
 * for a chat line, so copying and pasting them stays with the book.
 */
final class DesignCommands {

    private static final String KEY = "command.nerocolonies.designs.";
    private static final int LONGEST_BILL = 40;

    private DesignCommands() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("designs")
                .then(Commands.literal("info").executes(ctx -> NeroColoniesCommands.runSafely(ctx.getSource(),
                        "designs info", () -> info(ctx.getSource()))))
                .then(Commands.literal("materials").then(number()
                        .executes(ctx -> NeroColoniesCommands.runSafely(ctx.getSource(), "designs materials",
                                () -> materials(ctx.getSource(), number(ctx), 1)))
                        .then(Commands.argument("level", CommandArguments.integer(1, Design.MAX_LEVELS))
                                .executes(ctx -> NeroColoniesCommands.runSafely(ctx.getSource(),
                                        "designs materials", () -> materials(ctx.getSource(), number(ctx),
                                                IntegerArgumentType.getInteger(ctx, "level")))))))
                .then(Commands.literal("read").executes(ctx -> NeroColoniesCommands.runSafely(ctx.getSource(),
                        "designs read", () -> draw(ctx.getSource(), DesignDesk::read))))
                .then(Commands.literal("load").then(file().executes(ctx -> NeroColoniesCommands.runSafely(
                        ctx.getSource(), "designs load", () -> draw(ctx.getSource(), (player, colony) ->
                                DesignDesk.load(player, colony, StringArgumentType.getString(ctx, "file")))))))
                .then(Commands.literal("add")
                        .then(Commands.literal("home").then(run(name(), "add", ctx ->
                                add(ctx, Design.Purpose.HOME))))
                        .then(Commands.literal("social").then(run(name(), "add", ctx ->
                                add(ctx, Design.Purpose.SOCIAL))))
                        .then(Commands.literal("work").then(trade().then(run(name(), "add", ctx ->
                                add(ctx, Design.Purpose.WORK)))))
                        .then(Commands.literal("level").then(run(number(), "add", ctx -> (player, colony) -> {
                            DesignView view = DesignDesk.view(player, colony);
                            if (row(view, number(ctx)) == null) {
                                return DesignDesk.NO_DESIGN;
                            }
                            DesignDesk.setup(player, colony, view.setup().name(), null, null, number(ctx));
                            return DesignDesk.add(player, colony);
                        }))))
                .then(Commands.literal("save").then(run(number(), "save", ctx -> (player, colony) ->
                        DesignDesk.save(player, colony, number(ctx)))))
                .then(Commands.literal("delete").then(run(number(), "delete", ctx -> (player, colony) ->
                        DesignDesk.delete(player, colony, number(ctx)))));
    }

    private static BiFunction<ServerPlayer, Colony, String> add(CommandContext<CommandSourceStack> ctx,
            Design.Purpose purpose) {
        return (player, colony) -> {
            Identifier trade = purpose == Design.Purpose.WORK ? IdentifierArgument.getId(ctx, "trade") : null;
            String said = DesignDesk.setup(player, colony, StringArgumentType.getString(ctx, "name"), purpose, trade,
                    0L);
            return said.isEmpty() ? DesignDesk.add(player, colony) : said;
        };
    }

    // --- arguments ----------------------------------------------------------

    /** The number of a design, as {@code info} lists them. */
    private static RequiredArgumentBuilder<CommandSourceStack, Long> number() {
        return Commands.argument("design", CommandArguments.longArg(1L, Long.MAX_VALUE))
                .suggests(CommandArguments.suggest((ctx, builder) -> {
                    DesignView view = look(ctx.getSource());
                    if (view != null) {
                        for (DesignView.Row row : view.designs()) {
                            builder.suggest(Long.toString(row.number()), Component.literal(row.name()));
                        }
                    }
                    return builder.buildFuture();
                }));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Identifier> trade() {
        return Commands.argument("trade", IdentifierArgument.id())
                .suggests(CommandArguments.suggest((ctx, builder) -> {
                    DesignView view = look(ctx.getSource());
                    if (view != null) {
                        String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
                        for (Identifier trade : view.trades()) {
                            if (trade.toString().startsWith(typed) || trade.getPath().startsWith(typed)) {
                                builder.suggest(trade.toString());
                            }
                        }
                    }
                    return builder.buildFuture();
                }));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> file() {
        return Commands.argument("file", CommandArguments.word())
                .suggests(CommandArguments.suggest((ctx, builder) -> {
                    DesignView view = look(ctx.getSource());
                    if (view != null) {
                        view.files().stream().filter(name -> name.startsWith(
                                builder.getRemaining().toLowerCase(Locale.ROOT))).forEach(builder::suggest);
                    }
                    return builder.buildFuture();
                }));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> name() {
        return Commands.argument("name", CommandArguments.greedyString());
    }

    private static long number(CommandContext<CommandSourceStack> ctx) {
        return LongArgumentType.getLong(ctx, "design");
    }

    // --- running ------------------------------------------------------------

    private static <T extends ArgumentBuilder<CommandSourceStack, T>> T run(T node, String label,
            Function<CommandContext<CommandSourceStack>, BiFunction<ServerPlayer, Colony, String>> act) {
        return node.executes(ctx -> NeroColoniesCommands.runSafely(ctx.getSource(), "designs " + label,
                () -> act(ctx.getSource(), act.apply(ctx))));
    }

    private static int act(CommandSourceStack source, BiFunction<ServerPlayer, Colony, String> act) {
        ServerPlayer player = source.getPlayer();
        Colony colony = TradeCommands.usable(source, player);
        if (player == null || colony == null) {
            return 0;
        }
        String key = act.apply(player, colony);
        if (DesignDesk.good(key)) {
            source.sendSuccess(() -> Component.translatable(key), false);
            return 1;
        }
        source.sendFailure(Component.translatable(key));
        return 0;
    }

    /** Reads a drawing and says what it is and what is wrong with it. */
    private static int draw(CommandSourceStack source, BiFunction<ServerPlayer, Colony, String> act) {
        int done = act(source, act);
        ServerPlayer player = source.getPlayer();
        Colony colony = done == 0 || player == null ? null : TradeCommands.here(source);
        DesignView.Draft draft = colony == null ? null : DesignDesk.view(player, colony).draft();
        if (draft == null) {
            return done;
        }
        for (DesignView.Size size : draft.levels()) {
            source.sendSuccess(() -> size(size), false);
        }
        if (draft.leftOut() > 0) {
            source.sendSuccess(() -> Component.translatable("gui.nerocolonies.design.left_out", draft.leftOut()),
                    false);
        }
        for (DesignView.Problem problem : draft.problems()) {
            source.sendFailure(Component.translatable(problem.problem().langKey(), problem.count()));
        }
        if (draft.problems().isEmpty()) {
            source.sendSuccess(() -> Component.translatable("gui.nerocolonies.design.fine"), false);
        }
        return done;
    }

    /** What the colony the player stands in has, for suggestions; only those who plan its buildings see it. */
    @Nullable
    private static DesignView look(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        Colony colony = player == null ? null : TradeCommands.here(source);
        return colony == null || !ColonyPermissions.can(player, colony, ColonyPermissions.Action.PLAN) ? null
                : DesignDesk.view(player, colony);
    }

    @Nullable
    private static DesignView.Row row(DesignView view, long number) {
        for (DesignView.Row row : view.designs()) {
            if (row.number() == number) {
                return row;
            }
        }
        return null;
    }

    // --- info ---------------------------------------------------------------

    private static Component size(DesignView.Size size) {
        return Component.translatable("gui.nerocolonies.design.size", size.width(), size.depth(), size.height(),
                size.blocks());
    }

    private static Component purpose(DesignView.Row row) {
        Identifier trade = row.trade().isEmpty() ? null : Identifier.tryParse(row.trade());
        return trade == null ? Component.translatable("gui.nerocolonies.design.purpose." + row.purpose().id())
                : Component.translatable("gui.nerocolonies.design.purpose.work_of",
                        Component.translatable(ProfessionDefinition.nameKey(trade)));
    }

    private static int info(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        Colony colony = TradeCommands.usable(source, player);
        if (player == null || colony == null) {
            return 0;
        }
        DesignView view = DesignDesk.view(player, colony);
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable(KEY + "header", view.name(), view.designs().size(), view.limit()));
        for (DesignView.Row row : view.designs()) {
            lines.add(Component.translatable(KEY + "row", row.number(), row.name(), purpose(row),
                    row.levels().size(), row.standing()));
        }
        lines.forEach(line -> source.sendSuccess(() -> line, false));
        return Math.max(1, view.designs().size());
    }

    private static int materials(CommandSourceStack source, long number, int level) {
        ServerPlayer player = source.getPlayer();
        Colony colony = TradeCommands.usable(source, player);
        if (player == null || colony == null) {
            return 0;
        }
        String said = DesignDesk.choose(player, colony, number, level);
        DesignView view = DesignDesk.view(player, colony);
        DesignView.Row row = row(view, number);
        if (!said.isEmpty() || row == null) {
            source.sendFailure(Component.translatable(said.isEmpty() ? DesignDesk.NO_DESIGN : said));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable(KEY + "materials", row.name(), view.level()), false);
        int listed = 0;
        for (DesignView.Material material : view.bill()) {
            if (++listed > LONGEST_BILL) {
                source.sendSuccess(() -> Component.translatable(KEY + "more", view.bill().size() - LONGEST_BILL),
                        false);
                break;
            }
            source.sendSuccess(() -> Component.translatable(KEY + "material", material.count(),
                    name(material.item()), material.have()), false);
        }
        return Math.max(1, view.bill().size());
    }

    private static Component name(Identifier item) {
        return BuiltInRegistries.ITEM.containsKey(item)
                ? new ItemStack(BuiltInRegistries.ITEM.getValue(item)).getHoverName()
                : Component.literal(item.toString());
    }
}
