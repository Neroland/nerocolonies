package za.co.neroland.nerocolonies.colony.machines;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.protection.ClaimChecks;
import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyPermissions;
import za.co.neroland.nerocolonies.colony.ColonyPower;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.colony.LinkedCrates;
import za.co.neroland.nerocolonies.colony.MachineTending;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.content.ItemTarget;
import za.co.neroland.nerocolonies.content.TendingRules;
import za.co.neroland.nerocolonies.platform.VersionCompat;

/**
 * Everything a person can do with a tagged machine (since 1.14.0), in one place for the tag, its screen and the
 * commands. Each call checks the permission and the block itself, and answers with the language key of what
 * happened. Who asked is never kept.
 */
public final class MachineDesk {

    private static final String KEY = "message.nerocolonies.machines.";

    public static final String DONE = KEY + "done";
    public static final String TAGGED = KEY + "tagged";
    public static final String TAGGED_EMPTY = KEY + "tagged_empty";
    public static final String OPENED = "";
    public static final String UNTAGGED = KEY + "untagged";
    public static final String SUGGESTED = KEY + "suggested";
    public static final String NOT_TAGGED = KEY + "not_tagged";
    public static final String NO_MACHINE = KEY + "no_machine";
    public static final String NOT_ALLOWED = KEY + "not_allowed";
    public static final String NO_ITEM = KEY + "no_item";
    public static final String TOO_MANY_LINES = KEY + "too_many_lines";
    public static final String NO_SUGGESTION = KEY + "no_suggestion";
    public static final String NO_SIDE = KEY + "no_side";

    /** Blocks that never get a tag: chests and other storage, and blocks that belong to one player. */
    public static final TagKey<Block> REFUSED = TagKey.create(Registries.BLOCK,
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "not_machines"));

    private MachineDesk() {
    }

    /** Whether the answer is a success, for its colour. */
    public static boolean good(String key) {
        return key.isEmpty() || key.equals(DONE) || key.equals(TAGGED) || key.equals(TAGGED_EMPTY)
                || key.equals(UNTAGGED) || key.equals(SUGGESTED);
    }

    @Nullable
    private static Colony colonyAt(ServerLevel level, BlockPos pos) {
        return ColonyState.get(level.getServer()).colonyAt(level.dimension(), pos);
    }

    /** Whether a use of the tag on this block is meant for the tag at all: it holds items or takes energy. */
    public static boolean candidate(ServerPlayer player, BlockPos pos) {
        ServerLevel level = VersionCompat.level(player);
        return level.isLoaded(pos) && (level.getBlockEntity(pos) instanceof Container
                || ColonyPower.hasEnergy(level, pos) || tagAt(level, pos) != null);
    }

    /** The tag on a block, or null. */
    @Nullable
    public static TaggedMachine tagAt(ServerLevel level, BlockPos pos) {
        Colony colony = colonyAt(level, pos);
        return colony == null ? null : MachineTags.get(level.getServer()).at(colony.colonyId(), pos);
    }

    // --- tagging ----------------------------------------------------------------------

    /** Tags a machine with its preset's settings. An already tagged one keeps its settings. */
    public static String tag(ServerPlayer player, BlockPos pos) {
        ServerLevel level = VersionCompat.level(player);
        MinecraftServer server = level.getServer();
        Colony colony = colonyAt(level, pos);
        BlockState state = level.getBlockState(pos);
        BlockEntity entity = level.getBlockEntity(pos);
        boolean container = entity instanceof Container;
        boolean own = colony != null && !ColonyLife.isSandbox(server, colony.colonyId());
        MachineTags tags = MachineTags.get(server);
        TaggedMachine old = own ? tags.at(colony.colonyId(), pos) : null;
        if (old != null && TaggedMachines.gone(level, old)) {
            old = null;
        }
        boolean tended = false;
        if (own && old == null) {
            MachineTending.Machine machine = MachineTending.machineAt(level, colony, pos);
            tended = machine != null && !machine.tagged();
        }
        String refused = MachineRules.refusal(new MachineRules.Site(NeroColoniesConfig.PLAYER_MACHINES.get(), own,
                own && ColonyPermissions.can(player, colony, ColonyPermissions.Action.PLAN),
                own && mayTouch(player, level, pos, entity),
                container || ColonyPower.hasEnergy(level, pos),
                state.is(REFUSED) || state.is(LinkedCrates.TAG), tended, old != null,
                own ? tags.of(colony.colonyId()).size() : 0, NeroColoniesConfig.MAX_TAGGED_MACHINES.get()));
        if (refused != null) {
            return KEY + refused;
        }
        if (old != null) {
            return OPENED;
        }
        Identifier block = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        TaggedMachine fresh = TaggedMachine.fresh(pos, block, ColonyDefinitions.machinePreset(server, block));
        tags.put(colony.colonyId(), fresh);
        return fresh.tended() || !container ? TAGGED : TAGGED_EMPTY;
    }

    /** Another mod's claim, a locked container, or one that refuses this player keeps the tag off. */
    private static boolean mayTouch(ServerPlayer player, ServerLevel level, BlockPos pos,
            @Nullable BlockEntity entity) {
        if (!ClaimChecks.mayInteract(player, level, pos)) {
            return false;
        }
        if (entity instanceof BaseContainerBlockEntity locked && !locked.canOpen(player)) {
            return false;
        }
        return !(entity instanceof Container container)
                || player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) > 36.0D
                || container.stillValid(player);
    }

    /** Takes the tag off. The machine and what is in it stay as they are. */
    public static String untag(ServerPlayer player, BlockPos pos) {
        ServerLevel level = VersionCompat.level(player);
        Colony colony = colonyAt(level, pos);
        if (colony == null || MachineTags.get(level.getServer()).at(colony.colonyId(), pos) == null) {
            return NOT_TAGGED;
        }
        if (!ColonyPermissions.can(player, colony, ColonyPermissions.Action.PLAN)) {
            return NOT_ALLOWED;
        }
        MachineTags.get(level.getServer()).remove(colony.colonyId(), pos);
        MachineLabels.hide(level, pos);
        return UNTAGGED;
    }

    /** Takes every tag of a colony off, wherever its machines stand. Returns how many, or -1 when not allowed. */
    public static int untagAll(ServerPlayer player, Colony colony) {
        if (!ColonyPermissions.can(player, colony, ColonyPermissions.Action.PLAN)) {
            return -1;
        }
        MachineTags tags = MachineTags.get(VersionCompat.level(player).getServer());
        int count = tags.of(colony.colonyId()).size();
        tags.forget(colony.colonyId());
        return count;
    }

    // --- settings ---------------------------------------------------------------------

    /** Sets what to keep of one item; {@code keep} 0 takes the line off. */
    public static String line(ServerPlayer player, BlockPos pos, ItemTarget target, boolean fuel, int keep,
            int reserve) {
        if (keep > 0 && !target.present()) {
            return NO_ITEM;
        }
        return change(player, pos, machine -> {
            TaggedMachine next = machine.line(target, fuel, Math.min(keep, TendingRules.MAX_KEEP), reserve);
            return next;
        }, TOO_MANY_LINES, DONE);
    }

    public static String face(ServerPlayer player, BlockPos pos, TaggedMachine.Role role, String face) {
        return TendingRules.face(face) == null ? NO_SIDE
                : change(player, pos, machine -> machine.withFace(role, face), NO_SIDE, DONE);
    }

    public static String output(ServerPlayer player, BlockPos pos, boolean on) {
        return change(player, pos, machine -> machine.withOutput(on), DONE, DONE);
    }

    public static String power(ServerPlayer player, BlockPos pos, boolean on) {
        return change(player, pos, machine -> machine.withPower(on), DONE, DONE);
    }

    /** Puts the preset's settings back. */
    public static String suggest(ServerPlayer player, BlockPos pos) {
        MinecraftServer server = VersionCompat.level(player).getServer();
        return change(player, pos, machine -> {
            var preset = ColonyDefinitions.machinePreset(server, machine.block());
            return preset == null ? null : TaggedMachine.fresh(machine.pos(), machine.block(), preset);
        }, NO_SUGGESTION, SUGGESTED);
    }

    private static String change(ServerPlayer player, BlockPos pos,
            java.util.function.UnaryOperator<TaggedMachine> edit, String refused, String done) {
        ServerLevel level = VersionCompat.level(player);
        Colony colony = colonyAt(level, pos);
        MachineTags tags = MachineTags.get(level.getServer());
        TaggedMachine machine = colony == null ? null : tags.at(colony.colonyId(), pos);
        if (machine == null || TaggedMachines.gone(level, machine)) {
            return NOT_TAGGED;
        }
        if (!ColonyPermissions.can(player, colony, ColonyPermissions.Action.PLAN)
                || !ClaimChecks.mayInteract(player, level, pos)) {
            return NOT_ALLOWED;
        }
        TaggedMachine next = edit.apply(machine);
        if (next == null) {
            return refused;
        }
        if (!next.equals(machine)) {
            tags.put(colony.colonyId(), next);
        }
        return done;
    }
}
