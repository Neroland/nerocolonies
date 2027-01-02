package za.co.neroland.nerocolonies.command;

import java.util.ArrayList;
import java.util.List;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.commands.arguments.coordinates.Coordinates;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.walls.WallDesk;
import za.co.neroland.nerocolonies.colony.walls.WallGrade;
import za.co.neroland.nerocolonies.content.ItemTarget;
import za.co.neroland.nerocolonies.platform.VersionCompat;

/**
 * {@code /nerocolonies walls …} and {@code /nerocolonies bell …} (since 2.0.0). {@link WallDesk} decides who may do
 * what.
 */
final class WallCommands {

    private static final String WALLS = "message.nerocolonies.walls.";
    private static final String BELL = "message.nerocolonies.bell.";

    @FunctionalInterface
    private interface Act {
        String run(ServerPlayer player, Colony colony);
    }

    private WallCommands() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> walls() {
        LiteralArgumentBuilder<CommandSourceStack> upgrade = Commands.literal("upgrade");
        for (WallGrade grade : WallGrade.values()) {
            if (grade != WallGrade.WOOD) {
                upgrade.then(Commands.literal(grade.id()).executes(ctx -> act(ctx.getSource(), "walls upgrade",
                        (player, colony) -> WallDesk.upgrade(player, colony, grade))));
            }
        }
        return Commands.literal("walls")
                .executes(ctx -> show(ctx.getSource(), "walls", WallCommands::wallLines))
                .then(Commands.literal("around").executes(ctx -> act(ctx.getSource(), "walls around",
                        WallDesk::around)))
                .then(Commands.literal("draw").then(place("from").then(place("to")
                        .executes(ctx -> act(ctx.getSource(), "walls draw", (player, colony) ->
                                WallDesk.draw(player, colony, at(ctx, "from"), at(ctx, "to")))))))
                .then(upgrade)
                .then(Commands.literal("gate").then(place("place")
                        .executes(ctx -> act(ctx.getSource(), "walls gate", (player, colony) ->
                                WallDesk.gate(player, colony, at(ctx, "place"))))))
                .then(Commands.literal("remove")
                        .then(Commands.literal("all").executes(ctx -> act(ctx.getSource(), "walls remove",
                                (player, colony) -> WallDesk.remove(player, colony, null))))
                        .then(place("place").executes(ctx -> act(ctx.getSource(), "walls remove",
                                (player, colony) -> WallDesk.remove(player, colony, at(ctx, "place"))))));
    }

    static LiteralArgumentBuilder<CommandSourceStack> bell() {
        return Commands.literal("bell")
                .executes(ctx -> show(ctx.getSource(), "bell", WallCommands::bellLines))
                .then(Commands.literal("ring").executes(ctx -> act(ctx.getSource(), "bell ring", WallDesk::ring)))
                .then(Commands.literal("clear").executes(ctx -> act(ctx.getSource(), "bell clear", WallDesk::clear)));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Coordinates> place(String name) {
        return Commands.argument(name, BlockPosArgument.blockPos());
    }

    private static BlockPos at(CommandContext<CommandSourceStack> ctx, String name) {
        return ctx.getArgument(name, Coordinates.class).getBlockPos(ctx.getSource());
    }

    private static int act(CommandSourceStack source, String label, Act act) {
        return NeroColoniesCommands.runSafely(source, label, () -> {
            ServerPlayer player = source.getPlayer();
            Colony colony = TradeCommands.usable(source, player);
            if (player == null || colony == null) {
                return 0;
            }
            // Places are in the world the player stands in, so that has to be the colony's own.
            String answer = VersionCompat.level(player).dimension().equals(colony.dimension())
                    ? act.run(player, colony) : WallDesk.OUTSIDE;
            if (WallDesk.good(answer)) {
                source.sendSuccess(() -> Component.translatable(answer), false);
                return 1;
            }
            source.sendFailure(Component.translatable(answer));
            return 0;
        });
    }

    @FunctionalInterface
    private interface Page {
        List<Component> of(Colony colony, WallDesk.View view);
    }

    private static int show(CommandSourceStack source, String label, Page page) {
        return NeroColoniesCommands.runSafely(source, label, () -> {
            Colony colony = TradeCommands.usable(source, source.getPlayer());
            if (colony == null) {
                return 0;
            }
            for (Component line : page.of(colony, WallDesk.view(source.getServer(), colony))) {
                source.sendSuccess(() -> line, false);
            }
            return 1;
        });
    }

    private static List<Component> wallLines(Colony colony, WallDesk.View view) {
        if (view.walls() == 0) {
            return List.of(view.leaving() > 0 ? Component.translatable(WALLS + "leaving", view.leaving())
                    : Component.translatable(WALLS + "none"));
        }
        List<Component> out = new ArrayList<>();
        out.add(Component.translatable(WALLS + "header", colony.name()));
        out.add(Component.translatable(WALLS + "length", view.length(),
                Component.translatable(WALLS + "grade." + view.grade())));
        out.add(Component.translatable(WALLS + "extras", view.towers(), view.gates()));
        out.add(Component.translatable(WALLS + "blocks", view.standing(), view.waiting()));
        if (view.gaps() > 0) {
            out.add(Component.translatable(WALLS + "gaps", view.gaps()));
        }
        if (view.leaving() > 0) {
            out.add(Component.translatable(WALLS + "leaving", view.leaving()));
        }
        if (view.lacks() != null) {
            out.add(Component.translatable(WALLS + "lacks", name(view.lacks())).withStyle(ChatFormatting.GOLD));
        }
        out.add(Component.translatable(WALLS + (view.shut() ? "gates_shut" : "gates_open")));
        return out;
    }

    private static List<Component> bellLines(Colony colony, WallDesk.View view) {
        if (view.bells() == 0) {
            return List.of(Component.translatable(WallDesk.NO_BELL));
        }
        return List.of(Component.translatable(BELL + "count", view.bells()),
                view.cause().isEmpty() ? Component.translatable(WallDesk.CALM)
                        : Component.translatable(BELL + "alarm." + view.cause(), colony.name()));
    }

    private static Component name(ItemTarget target) {
        if (target.item().isPresent() && BuiltInRegistries.ITEM.containsKey(target.item().get())) {
            return new ItemStack(BuiltInRegistries.ITEM.getValue(target.item().get())).getHoverName();
        }
        return target.tag().<Component>map(id -> Component.translatableWithFallback(
                "tag.item." + id.getNamespace() + "." + id.getPath().replace('/', '.'), "#" + id))
                .orElseGet(() -> Component.literal(target.label()));
    }
}
