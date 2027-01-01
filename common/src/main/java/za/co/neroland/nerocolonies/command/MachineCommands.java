package za.co.neroland.nerocolonies.command;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.commands.arguments.coordinates.Coordinates;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.machines.MachineDesk;
import za.co.neroland.nerocolonies.colony.machines.MachineTags;
import za.co.neroland.nerocolonies.colony.machines.MachineView;
import za.co.neroland.nerocolonies.colony.machines.TaggedMachine;
import za.co.neroland.nerocolonies.content.ItemTarget;
import za.co.neroland.nerocolonies.content.TendingRules;
import za.co.neroland.nerocolonies.network.MachineIntents;
import za.co.neroland.nerolandcore.command.CommandArguments;

/**
 * {@code /nerocolonies machines …} (since 1.14.0): everything a Machine Tag and its screen do.
 * {@link MachineDesk} decides who may do what, exactly as it does for the screen.
 */
final class MachineCommands {

    private static final String MESSAGE = "message.nerocolonies.machines.";

    /** What one subcommand does to a machine. Returns the answer's language key. */
    @FunctionalInterface
    private interface Act {
        String run(ServerPlayer player, BlockPos pos);
    }

    private MachineCommands() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> node() {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("machines")
                .then(Commands.literal("list")
                        .executes(ctx -> NeroColoniesCommands.runSafely(ctx.getSource(), "machines list",
                                () -> list(ctx.getSource()))))
                .then(Commands.literal("tag").then(run(pos(), "tag", ctx -> MachineDesk::tag)))
                .then(Commands.literal("untag")
                        .then(Commands.literal("all")
                                .executes(ctx -> NeroColoniesCommands.runSafely(ctx.getSource(),
                                        "machines untag all", () -> untagAll(ctx.getSource()))))
                        .then(run(pos(), "untag", ctx -> MachineDesk::untag)))
                .then(Commands.literal("keep").then(line(false)))
                .then(Commands.literal("fuel").then(line(true)))
                .then(Commands.literal("output").then(onOff("output", MachineDesk::output)))
                .then(Commands.literal("power").then(onOff("power", MachineDesk::power)))
                .then(Commands.literal("suggest").then(run(pos(), "suggest", ctx -> MachineDesk::suggest)));
        RequiredArgumentBuilder<CommandSourceStack, Coordinates> sides = pos();
        for (TaggedMachine.Role role : TaggedMachine.Role.values()) {
            LiteralArgumentBuilder<CommandSourceStack> which =
                    Commands.literal(role.name().toLowerCase(java.util.Locale.ROOT));
            for (String face : TendingRules.FACES) {
                which.then(run(Commands.literal(face), "side",
                        ctx -> (player, pos) -> MachineDesk.face(player, pos, role, face)));
            }
            sides.then(which);
        }
        return root.then(Commands.literal("side").then(sides));
    }

    // --- arguments ----------------------------------------------------------

    private static RequiredArgumentBuilder<CommandSourceStack, Coordinates> pos() {
        return Commands.argument("machine", BlockPosArgument.blockPos());
    }

    /** {@code <machine> <amount> <leave> <item or #tag>}. */
    private static RequiredArgumentBuilder<CommandSourceStack, Coordinates> line(boolean fuel) {
        return pos().then(Commands.argument("amount", CommandArguments.integer(0, TendingRules.MAX_KEEP))
                .then(Commands.argument("leave", CommandArguments.integer(0, TendingRules.MAX_KEEP))
                        .then(run(Commands.argument("item", CommandArguments.greedyString())
                                .suggests(CommandArguments.suggest((ctx, builder) -> {
                                    String typed = builder.getRemainingLowerCase();
                                    for (Identifier id : BuiltInRegistries.ITEM.keySet()) {
                                        if (id.toString().startsWith(typed) || id.getPath().startsWith(typed)) {
                                            builder.suggest(id.toString());
                                        }
                                    }
                                    return builder.buildFuture();
                                })), fuel ? "fuel" : "keep", ctx -> (player, pos) -> {
                                    ItemTarget target = MachineIntents.target(
                                            StringArgumentType.getString(ctx, "item").trim());
                                    return target == null ? MachineDesk.NO_ITEM : MachineDesk.line(player, pos,
                                            target, fuel, IntegerArgumentType.getInteger(ctx, "amount"),
                                            IntegerArgumentType.getInteger(ctx, "leave"));
                                }))));
    }

    @FunctionalInterface
    private interface Switch {
        String set(ServerPlayer player, BlockPos pos, boolean on);
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Coordinates> onOff(String label, Switch change) {
        return pos()
                .then(run(Commands.literal("on"), label, ctx -> (player, pos) -> change.set(player, pos, true)))
                .then(run(Commands.literal("off"), label, ctx -> (player, pos) -> change.set(player, pos, false)));
    }

    // --- running ------------------------------------------------------------

    private static <T extends ArgumentBuilder<CommandSourceStack, T>> T run(T node, String label,
            Function<CommandContext<CommandSourceStack>, Act> act) {
        return node.executes(ctx -> {
            BlockPos pos = BlockPosArgument.getLoadedBlockPos(ctx, "machine");
            return NeroColoniesCommands.runSafely(ctx.getSource(), "machines " + label,
                    () -> act(ctx.getSource(), act.apply(ctx), pos));
        });
    }

    private static int act(CommandSourceStack source, Act act, BlockPos pos) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.translatable("command.nerocolonies.player_only"));
            return 0;
        }
        if (!za.co.neroland.nerocolonies.platform.VersionCompat.level(player).dimension()
                .equals(source.getLevel().dimension())) {
            source.sendFailure(Component.translatable(MachineDesk.NO_MACHINE));
            return 0;
        }
        String answer = act.run(player, pos);
        if (MachineDesk.good(answer)) {
            source.sendSuccess(() -> Component.translatable(answer.isEmpty() ? MachineDesk.DONE : answer), false);
            return 1;
        }
        source.sendFailure(Component.translatable(answer));
        return 0;
    }

    private static int untagAll(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        Colony colony = TradeCommands.usable(source, player);
        if (player == null || colony == null) {
            return 0;
        }
        int count = MachineDesk.untagAll(player, colony);
        if (count < 0) {
            source.sendFailure(Component.translatable(MachineDesk.NOT_ALLOWED));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable(MESSAGE + "removed_all", count), false);
        return 1;
    }

    /** Every tagged machine by name, never where it stands. */
    private static int list(CommandSourceStack source) {
        Colony colony = TradeCommands.usable(source, source.getPlayer());
        ServerLevel level = colony == null ? null : source.getServer().getLevel(colony.dimension());
        if (colony == null || level == null) {
            return 0;
        }
        List<Component> lines = new ArrayList<>();
        for (TaggedMachine machine : MachineTags.get(source.getServer()).of(colony.colonyId())) {
            MachineView view = MachineView.of(level, colony, machine, false);
            lines.add(Component.translatable(MESSAGE + "list.line", name(view.block()),
                    Component.translatable("gui.nerocolonies.machine.status." + view.status(),
                            waiting(view.waiting()))));
            if (lines.size() == 1) {
                lines.add(0, Component.translatable(MESSAGE + "list", view.count(), view.cap()));
            }
        }
        if (lines.isEmpty()) {
            lines.add(Component.translatable(MESSAGE + "none"));
        }
        for (Component line : lines) {
            source.sendSuccess(() -> line, false);
        }
        return 1;
    }

    private static Component name(Identifier block) {
        return BuiltInRegistries.BLOCK.containsKey(block) ? BuiltInRegistries.BLOCK.getValue(block).getName()
                : Component.literal(block.toString());
    }

    private static Component waiting(String target) {
        Identifier id = target.isEmpty() || target.startsWith("#") ? null : Identifier.tryParse(target);
        return id != null && BuiltInRegistries.ITEM.containsKey(id)
                ? new net.minecraft.world.item.ItemStack(BuiltInRegistries.ITEM.getValue(id)).getHoverName()
                : Component.literal(target);
    }
}
