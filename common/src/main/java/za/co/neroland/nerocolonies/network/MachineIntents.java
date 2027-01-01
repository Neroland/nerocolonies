package za.co.neroland.nerocolonies.network;

import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.machines.MachineDesk;
import za.co.neroland.nerocolonies.colony.machines.TaggedMachine;
import za.co.neroland.nerocolonies.content.ItemTarget;
import za.co.neroland.nerocolonies.menu.MachineTagMenu;

/**
 * What the server does with a {@link MachineIntentPayload} (since 1.14.0). The sender must have a tagged machine
 * open and still be near it. Who may do what is {@link MachineDesk}'s decision.
 */
public final class MachineIntents {

    private MachineIntents() {
    }

    /** Server thread. A request that does not fit the open menu is dropped without an answer. */
    public static void handle(MachineIntentPayload payload, ServerPlayer player) {
        if (player == null || !payload.validOp() || !(player.containerMenu instanceof MachineTagMenu menu)
                || menu.containerId != payload.menu() || !menu.stillValid(player) || !menu.allowAction()) {
            return;
        }
        BlockPos pos = menu.pos();
        if (pos == null) {
            return;
        }
        String answer = run(payload, player, pos);
        if (payload.op() == MachineIntentPayload.OP_UNTAG && MachineDesk.good(answer)) {
            player.closeContainer();
        } else {
            menu.push(answer);
        }
    }

    private static String run(MachineIntentPayload payload, ServerPlayer player, BlockPos pos) {
        return switch (payload.op()) {
            case MachineIntentPayload.OP_LINE -> {
                ItemTarget target = target(payload.text());
                yield target == null ? MachineDesk.NO_ITEM : MachineDesk.line(player, pos, target, payload.flag(),
                        Math.max(0, payload.number()), Math.max(0, payload.reserve()));
            }
            case MachineIntentPayload.OP_FACE -> {
                TaggedMachine.Role[] roles = TaggedMachine.Role.values();
                yield payload.number() < 0 || payload.number() >= roles.length ? MachineDesk.NO_SIDE
                        : MachineDesk.face(player, pos, roles[payload.number()], payload.text());
            }
            case MachineIntentPayload.OP_OUTPUT -> MachineDesk.output(player, pos, payload.flag());
            case MachineIntentPayload.OP_POWER -> MachineDesk.power(player, pos, payload.flag());
            case MachineIntentPayload.OP_SUGGEST -> MachineDesk.suggest(player, pos);
            case MachineIntentPayload.OP_UNTAG -> MachineDesk.untag(player, pos);
            default -> MachineDesk.NOT_ALLOWED;
        };
    }

    /** An item id or a {@code #tag}, or null when it is neither. */
    @Nullable
    public static ItemTarget target(String text) {
        boolean tag = text.startsWith("#");
        Identifier id = Identifier.tryParse(tag ? text.substring(1) : text);
        if (id == null || id.getPath().isEmpty()) {
            return null;
        }
        return tag ? new ItemTarget(Optional.empty(), Optional.of(id), 1)
                : new ItemTarget(Optional.of(id), Optional.empty(), 1);
    }
}
