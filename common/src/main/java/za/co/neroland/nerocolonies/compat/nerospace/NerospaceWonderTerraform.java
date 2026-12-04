package za.co.neroland.nerocolonies.compat.nerospace;

import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;

import za.co.neroland.nerospace.api.NerospaceTerraforming;
import za.co.neroland.nerospace.api.TerraformRegion;
import za.co.neroland.nerospace.api.TerraformRequest;

/**
 * A wonder's terraform overlay, through Nerospace's public terraforming API (since NeroColonies 0.20.0, needs
 * Nerospace 2.9.0): {@code NerospaceTerraforming.applyTrusted} and {@code rollbackTrusted}, the actorless calls
 * for server-side systems that govern their own ground, and {@code region} to read back how far an overlay has
 * spread. NeroColonies decides the radius itself (clamped to its own claim and kept clear of every other claim,
 * see {@code WonderRules}), so the claim policy has nothing to add.
 *
 * <p>A separate class from {@link NerospaceBridge} so that a Nerospace without the trusted calls (before 2.9.0)
 * fails only here, with a {@link LinkageError} the bridge catches once and then stops asking.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> no player is involved; the region id names a colony and a wonder.
 */
final class NerospaceWonderTerraform {

    private NerospaceWonderTerraform() {
    }

    static boolean apply(ServerLevel level, Identifier regionId, BlockPos centre, int radius, int stage) {
        int r = Math.clamp(radius, 1, TerraformRequest.MAX_RADIUS);
        int s = Math.clamp(stage, 0, TerraformRequest.MAX_STAGE);
        TerraformRequest request = new TerraformRequest(regionId, centre, r, s, 1.0F);
        if (NerospaceTerraforming.applyTrusted(level, request)) {
            return true;
        }
        // false also means "already stored exactly so": read it back
        Optional<TerraformRegion> held = NerospaceTerraforming.region(level, regionId);
        return held.isPresent() && held.get().radius() == r && held.get().center().equals(request.center());
    }

    static int radius(ServerLevel level, Identifier regionId) {
        Optional<TerraformRegion> region = NerospaceTerraforming.region(level, regionId);
        return region.isPresent() ? region.get().radius() : -1;
    }

    static boolean rollback(ServerLevel level, Identifier regionId) {
        return NerospaceTerraforming.rollbackTrusted(level, regionId);
    }
}
