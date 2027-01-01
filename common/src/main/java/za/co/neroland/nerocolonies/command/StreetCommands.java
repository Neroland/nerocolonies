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
import za.co.neroland.nerocolonies.colony.streets.StreetDesk;
import za.co.neroland.nerocolonies.content.ItemTarget;
import za.co.neroland.nerocolonies.platform.VersionCompat;

/**
 * {@code /nerocolonies streets …} and {@code /nerocolonies tram …} (since 2.0.0). {@link StreetDesk} decides who may
 * do what.
 */
final class StreetCommands {

    private static final String STREETS = "message.nerocolonies.streets.";
    private static final String TRAM = "message.nerocolonies.tram.";

    @FunctionalInterface
    private interface Act {
        String run(ServerPlayer player, Colony colony);
    }

    private StreetCommands() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> streets() {
        return Commands.literal("streets")
                .executes(ctx -> show(ctx.getSource(), "streets", StreetCommands::streetLines))
                .then(Commands.literal("draw").then(place("from").then(place("to")
                        .executes(ctx -> act(ctx.getSource(), "streets draw", (player, colony) ->
                                StreetDesk.draw(player, colony, at(ctx, "from"), at(ctx, "to")))))))
                .then(Commands.literal("remove").then(place("from").then(place("to")
                        .executes(ctx -> act(ctx.getSource(), "streets remove", (player, colony) ->
                                StreetDesk.remove(player, colony, at(ctx, "from"), at(ctx, "to")))))));
    }

    static LiteralArgumentBuilder<CommandSourceStack> tram() {
        return Commands.literal("tram")
                .executes(ctx -> show(ctx.getSource(), "tram", StreetCommands::tramLines))
                .then(Commands.literal("stop").then(place("place")
                        .executes(ctx -> act(ctx.getSource(), "tram stop", (player, colony) ->
                                StreetDesk.addStop(player, colony, at(ctx, "place"))))))
                .then(Commands.literal("clear").executes(ctx -> act(ctx.getSource(), "tram clear",
                        (player, colony) -> StreetDesk.clearTram(player, colony, false))))
                .then(Commands.literal("auto").executes(ctx -> act(ctx.getSource(), "tram auto",
                        (player, colony) -> StreetDesk.clearTram(player, colony, true))));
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
                    ? act.run(player, colony) : StreetDesk.NO_WAY;
            if (StreetDesk.good(answer)) {
                source.sendSuccess(() -> Component.translatable(answer), false);
                return 1;
            }
            source.sendFailure(Component.translatable(answer));
            return 0;
        });
    }

    @FunctionalInterface
    private interface Page {
        List<Component> of(Colony colony, StreetDesk.View view);
    }

    private static int show(CommandSourceStack source, String label, Page page) {
        return NeroColoniesCommands.runSafely(source, label, () -> {
            Colony colony = TradeCommands.usable(source, source.getPlayer());
            if (colony == null) {
                return 0;
            }
            for (Component line : page.of(colony, StreetDesk.view(source.getServer(), colony))) {
                source.sendSuccess(() -> line, false);
            }
            return 1;
        });
    }

    private static List<Component> streetLines(Colony colony, StreetDesk.View view) {
        if (view == null || view.street() + view.wide() + view.waiting() + view.steps() + view.bridges() == 0) {
            return List.of(Component.translatable(STREETS + "none"));
        }
        List<Component> out = new ArrayList<>();
        out.add(Component.translatable(STREETS + "header", colony.name()));
        out.add(Component.translatable(STREETS + "paved", view.street(), view.wide()));
        out.add(Component.translatable(STREETS + "extras", view.lamps(), view.signs(), view.steps(), view.bridges()));
        if (view.waiting() > 0) {
            out.add(Component.translatable(STREETS + "waiting", view.waiting()));
        }
        if (view.lacks() != null) {
            out.add(Component.translatable(STREETS + "lacks", name(view.lacks())).withStyle(ChatFormatting.GOLD));
        }
        return out;
    }

    private static List<Component> tramLines(Colony colony, StreetDesk.View view) {
        if (view == null) {
            return List.of(Component.translatable(TRAM + "none"));
        }
        List<Component> out = new ArrayList<>();
        out.add(Component.translatable(view.tram(), view.waiting()));
        if (view.stops() > 0) {
            out.add(Component.translatable(TRAM + "stops", view.stops(), view.track()));
        }
        return out;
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
