package za.co.neroland.nerocolonies.entity.ai.profession;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.PathLighting;
import za.co.neroland.nerocolonies.content.ProfessionDefinition;
import za.co.neroland.nerocolonies.entity.ColonistEntity;

/**
 * The <b>Lamplighter</b>: walks the colony's laid paths and sets a light beside every
 * {@value za.co.neroland.nerocolonies.colony.PathLights#SPACING}th cell or so, one light per call, from
 * colony storage (see {@link PathLighting} for where a light may go and what it is made of). With
 * {@code lamplighterEnabled} or paths off, no laid path cell wanting a light, or nothing in store, it stands
 * at its post. Lighting puts nothing into storage, so it is not productive work: the trade's small rolled
 * output (a torch now and then) is what it adds to the stores.
 */
final class LampWork {

    private LampWork() {
    }

    static boolean work(ServerLevel level, ColonistEntity neran, Colony colony, ProfessionDefinition profession,
            BlockPos anchor) {
        if (!PathLighting.enabled(level, colony) || !PathLighting.stocked(level, colony)) {
            return WorkSupport.atPost(neran, anchor, profession.workRadius());
        }
        WorkMemory memory = neran.workMemory();
        PathLighting.Spot spot = PathLighting.next(level, colony, memory.lampCursor);
        if (spot == null) {
            memory.lampCursor += 32;
            return WorkSupport.atPost(neran, anchor, profession.workRadius());
        }
        if (!WorkSupport.reach(neran, spot.path())) {
            return false;
        }
        PathLighting.Result result = PathLighting.place(level, colony, spot);
        if (result == PathLighting.Result.PLACED) {
            WorkSupport.strike(neran, spot.spot());
            memory.lampCursor = spot.next();
            return true;
        }
        if (result == PathLighting.Result.SKIP) {
            memory.lampCursor = spot.next();
            return false;
        }
        return WorkSupport.atPost(neran, anchor, profession.workRadius()); // nothing in store: wait at the post
    }
}
