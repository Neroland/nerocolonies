package za.co.neroland.nerocolonies.command;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.duty.DeliveryDuty;
import za.co.neroland.nerocolonies.colony.duty.Duties;
import za.co.neroland.nerocolonies.colony.duty.Duty;
import za.co.neroland.nerocolonies.colony.duty.JobDesk;
import za.co.neroland.nerocolonies.colony.duty.NoticeDuty;
import za.co.neroland.nerocolonies.colony.duty.TrophyDuty;
import za.co.neroland.nerocolonies.colony.duty.WatchDuty;
import za.co.neroland.nerocolonies.colony.orders.OrderDesk;
import za.co.neroland.nerocolonies.content.ItemAmount;
import za.co.neroland.nerocolonies.content.ItemTarget;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.platform.VersionCompat;
import za.co.neroland.nerolandcore.command.CommandArguments;

/**
 * {@code /nerocolonies jobs …} (since 1.15.0) and what a Neran with such a job tells a member who talks to it.
 * {@link JobDesk} decides who may do what.
 */
public final class JobCommands {

    private static final String MESSAGE = "message.nerocolonies.jobs.";

    @FunctionalInterface
    private interface Act {
        String run(ServerPlayer player, Colony colony);
    }

    private JobCommands() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> node() {
        LiteralArgumentBuilder<CommandSourceStack> turn = Commands.literal("switch");
        for (Duty duty : Duty.values()) {
            turn.then(Commands.literal(duty.id())
                    .then(Commands.literal("on").executes(ctx -> act(ctx.getSource(), "switch",
                            (player, colony) -> JobDesk.turn(player, colony, duty, true))))
                    .then(Commands.literal("off").executes(ctx -> act(ctx.getSource(), "switch",
                            (player, colony) -> JobDesk.turn(player, colony, duty, false)))));
        }
        return Commands.literal("jobs")
                .executes(ctx -> lines(ctx.getSource(), "list", JobCommands::list))
                .then(turn)
                .then(Commands.literal("notices")
                        .executes(ctx -> lines(ctx.getSource(), "notices", JobCommands::notices)))
                .then(Commands.literal("deliver")
                        .then(Commands.argument("notice", CommandArguments.integer(1, 16))
                                .executes(ctx -> act(ctx.getSource(), "deliver", (player, colony) -> JobDesk.handIn(
                                        player, colony, IntegerArgumentType.getInteger(ctx, "notice"))))))
                .then(Commands.literal("expedition")
                        .then(Commands.argument("nerans", CommandArguments.integer(1, 16))
                                .executes(ctx -> act(ctx.getSource(), "expedition", (player, colony) ->
                                        JobDesk.relics(player, colony,
                                                IntegerArgumentType.getInteger(ctx, "nerans"))))))
                .then(Commands.literal("embassy")
                        .executes(ctx -> lines(ctx.getSource(), "embassy", JobCommands::embassy))
                        .then(Commands.literal("none").executes(ctx -> act(ctx.getSource(), "embassy",
                                (player, colony) -> JobDesk.faction(player, colony, null))))
                        .then(Commands.literal("choose")
                                .then(Commands.argument("faction", CommandArguments.greedyString())
                                        .suggests(CommandArguments.suggest((ctx, builder) -> {
                                            Colony colony = TradeCommands.here(ctx.getSource());
                                            ServerLevel level = colony == null ? null
                                                    : OrderDesk.home(ctx.getSource().getServer(), colony);
                                            if (level != null) {
                                                DeliveryDuty.factions(Duties.post(level, colony, Duty.DELIVERIES))
                                                        .forEach(id -> builder.suggest(id.toString()));
                                            }
                                            return builder.buildFuture();
                                        }))
                                        .executes(ctx -> act(ctx.getSource(), "embassy", (player, colony) -> {
                                            Identifier id = Identifier.tryParse(
                                                    StringArgumentType.getString(ctx, "faction").trim());
                                            return id == null ? JobDesk.NO_FACTION
                                                    : JobDesk.faction(player, colony, id);
                                        })))));
    }

    // --- running --------------------------------------------------------------------

    private static int act(CommandSourceStack source, String label, Act act) {
        return NeroColoniesCommands.runSafely(source, "jobs " + label, () -> {
            ServerPlayer player = source.getPlayer();
            Colony colony = TradeCommands.usable(source, player);
            if (player == null || colony == null) {
                return 0;
            }
            String answer = act.run(player, colony);
            if (JobDesk.good(answer)) {
                source.sendSuccess(() -> Component.translatable(answer), false);
                return 1;
            }
            source.sendFailure(Component.translatable(answer));
            return 0;
        });
    }

    @FunctionalInterface
    private interface Page {
        List<Component> of(ServerPlayer player, ServerLevel level, Colony colony);
    }

    private static int lines(CommandSourceStack source, String label, Page page) {
        return NeroColoniesCommands.runSafely(source, "jobs " + label, () -> {
            ServerPlayer player = source.getPlayer();
            Colony colony = TradeCommands.usable(source, player);
            ServerLevel level = colony == null ? null : OrderDesk.home(source.getServer(), colony);
            if (player == null || level == null) {
                return 0;
            }
            for (Component line : page.of(player, level, colony)) {
                source.sendSuccess(() -> line, false);
            }
            return 1;
        });
    }

    // --- what is shown --------------------------------------------------------------

    private static List<Component> list(ServerPlayer player, ServerLevel level, Colony colony) {
        Map<Duty, Duties.Post> posts = Duties.posts(level, colony);
        if (posts.isEmpty()) {
            return List.of(Component.translatable(MESSAGE + "none"));
        }
        List<Component> out = new ArrayList<>();
        out.add(Component.translatable(MESSAGE + "header", colony.name()));
        posts.forEach((duty, post) -> {
            out.add(Component.translatable(MESSAGE + "line", Component.translatable(duty.key()),
                    Component.translatable(post.placed().blueprint().name()),
                    state(level, colony, duty)));
            Duties.Outcome last = Duties.last(colony.colonyId(), duty);
            if (last != null && Duties.on(level.getServer(), colony, duty)) {
                last.lacks().forEach(lack -> out.add(Component.translatable(MESSAGE + "lacks",
                        name(lack.target()), lack.have(), lack.needed())));
            }
        });
        int morale = Duties.morale(colony.colonyId());
        if (morale > 0) {
            out.add(Component.translatable(MESSAGE + "morale", morale));
        }
        return out;
    }

    /** How a job stands, in words. */
    public static Component state(ServerLevel level, Colony colony, Duty duty) {
        return Component.translatable("job.nerocolonies.state." + stateId(level, colony, duty));
    }

    /** How a job stands: {@code off_server}, {@code off}, {@code idle} or how the last try went. */
    public static String stateId(ServerLevel level, Colony colony, Duty duty) {
        if (!duty.allowed()) {
            return "off_server";
        }
        if (!Duties.on(level.getServer(), colony, duty)) {
            return ColonyLife.isSandbox(level.getServer(), colony.colonyId()) ? "idle" : "off";
        }
        Duties.Outcome last = Duties.last(colony.colonyId(), duty);
        return last == null ? "idle" : last.state();
    }

    private static List<Component> notices(ServerPlayer player, ServerLevel level, Colony colony) {
        List<NoticeDuty.Notice> notices = NoticeDuty.notices(level, colony);
        List<Component> out = new ArrayList<>();
        out.add(Component.translatable(MESSAGE + (notices.isEmpty() ? "notices.none" : "notices")));
        for (int i = 0; i < notices.size(); i++) {
            NoticeDuty.Notice notice = notices.get(i);
            ItemTarget goods = notice.job().goods();
            MutableComponent reward = Component.empty();
            for (ItemAmount part : notice.job().reward()) {
                if (!reward.getSiblings().isEmpty()) {
                    reward.append(", ");
                }
                reward.append(part.count() + " ").append(part.toStack().getHoverName());
            }
            out.add(Component.translatable(MESSAGE + (notice.done() ? "notice.done" : "notice"), i + 1,
                    goods.count(), name(goods), reward));
        }
        return out;
    }

    private static List<Component> embassy(ServerPlayer player, ServerLevel level, Colony colony) {
        List<Identifier> factions = DeliveryDuty.factions(Duties.post(level, colony, Duty.DELIVERIES));
        if (factions.isEmpty()) {
            return List.of(Component.translatable(JobDesk.NO_BUILDING));
        }
        List<Component> out = new ArrayList<>();
        out.add(Component.translatable(MESSAGE + "embassy"));
        factions.forEach(id -> out.add(Component.literal("  " + id)));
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

    // --- talking to a Neran ----------------------------------------------------------

    /**
     * What a Neran with a job adds when a member talks to it: a Clerk the day's notices (and it takes the goods of
     * one when the member holds them), a Curator the owner's trophies to the owner, a Lookout what is coming.
     */
    public static void told(ServerPlayer player, ColonistEntity neran) {
        Colony colony = neran.colony();
        if (colony == null || !(neran.level() instanceof ServerLevel level) || neran.professionId() == null) {
            return;
        }
        for (Duty duty : Duties.of(level, colony, neran.professionId())) {
            Supplier<List<Component>> says = switch (duty) {
                case NOTICES -> () -> clerk(player, level, colony);
                case TROPHIES -> () -> TrophyDuty.shown(player, level, colony);
                case WATCH -> () -> watch(colony);
                default -> List::of;
            };
            says.get().forEach(line -> VersionCompat.systemMessage(player, line));
        }
    }

    private static List<Component> clerk(ServerPlayer player, ServerLevel level, Colony colony) {
        List<NoticeDuty.Notice> notices = NoticeDuty.notices(level, colony);
        for (int i = 0; i < notices.size(); i++) {
            if (!notices.get(i).done() && notices.get(i).job().goods().matches(player.getMainHandItem())) {
                return List.of(Component.translatable(JobDesk.handIn(player, colony, i + 1)));
            }
        }
        return notices(player, level, colony);
    }

    private static List<Component> watch(Colony colony) {
        List<Component> out = new ArrayList<>();
        long now = System.currentTimeMillis();
        for (WatchDuty.Warning warning : WatchDuty.warnings(colony.colonyId())) {
            out.add(warning.started() ? Component.translatable(MESSAGE + "watch.is_on", warning.name())
                    : Component.translatable(MESSAGE + "watch.comes", warning.name(), warning.minutes(now)));
        }
        return out.isEmpty() ? List.of(Component.translatable(MESSAGE + "watch.quiet")) : out;
    }
}
