package org.justnoone.jme.mixin;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.mtr.core.data.Depot;
import org.mtr.core.data.Siding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A depot refresh that cannot find a way along its stops (rails removed, a platform cut off) takes its trains off.
 * <p>
 * MTR only gives the sidings a new path, and with it clears their trains, when the refresh succeeds. When it fails the
 * sidings keep the old path and their trains keep running over rails that are no longer there. Here the failed refresh
 * clears each siding's trains and its old way out, route and way back, as MTR does for a siding with no depot: the
 * siding then holds an idle train and sends none out until a refresh finds a way again.
 */
@Mixin(value = Depot.class, remap = false)
public abstract class DepotFailedRefreshMixin {

    @Unique
    private static final Logger JME_LOGGER = LogManager.getLogger("MAGIC");

    @Inject(method = "updateGenerationStatus(Lorg/mtr/core/data/Depot$GeneratedStatus;JJLjava/lang/String;)V", at = @At("HEAD"), remap = false, require = 0)
    private void jme$clearTrainsOnFailedRefresh(Depot.GeneratedStatus status, long sidingOrPlatformId1, long sidingOrPlatformId2, String message, CallbackInfo ci) {
        if (status != Depot.GeneratedStatus.PATH_NOT_FOUND) {
            return;
        }
        try {
            final Depot depot = (Depot) (Object) this;
            int cleared = 0;
            for (final Siding siding : depot.savedRails) {
                final SidingVehiclesAccessor vehicles = (SidingVehiclesAccessor) (Object) siding;
                cleared += vehicles.jme$getVehicles().size();
                siding.clearVehicles();
                final SidingRecallAccessor paths = (SidingRecallAccessor) (Object) siding;
                paths.jme$getPathSidingToMainRoute().clear();
                paths.jme$getPathMainRoute().clear();
                paths.jme$getPathMainRouteToSiding().clear();
            }
            if (cleared > 0) {
                JME_LOGGER.info("[MAGIC] Depot {}: no way found along its stops; {} train(s) taken off until a refresh finds one", depot.getName(), cleared);
            }
        } catch (Throwable throwable) {
            JME_LOGGER.warn("[MAGIC] Could not take the trains of a failed depot refresh off", throwable);
        }
    }
}
