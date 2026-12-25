package org.justnoone.jme.mixin;

import org.justnoone.jme.config.JmeConfig;
import org.justnoone.jme.rail.JamAlerts;
import org.mtr.core.data.Vehicle;
import org.mtr.core.data.VehiclePosition;
import org.mtr.core.data.Position;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.Object2ObjectAVLTreeMap;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import javax.annotation.Nullable;

/**
 * Feeds {@link JamAlerts}: every simulation step of a standing train ({@code simulateStopped}) and of a moving one
 * ({@code simulateMoving}). Does nothing while jam alerts are off.
 */
@Mixin(value = Vehicle.class, remap = false)
public abstract class VehicleJamAlertMixin {

    @Inject(method = "simulateStopped", at = @At("HEAD"), remap = false, require = 0)
    private void jme$trackStoppedForJamAlerts(
            long millisElapsed,
            @Nullable ObjectArrayList<Object2ObjectAVLTreeMap<Position, Object2ObjectAVLTreeMap<Position, VehiclePosition>>> vehiclePositions,
            int currentIndex,
            CallbackInfo ci
    ) {
        if (!JmeConfig.jamAlertsEnabled()) {
            return;
        }
        try {
            final Vehicle self = (Vehicle) (Object) this;
            JamAlerts.onStopped(self, ((NameColorDataAccessor) (Object) this).jme$getData(), ((VehicleRailProgressAccessor) (Object) this).jme$getRailProgress(), currentIndex, millisElapsed);
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = "simulateMoving", at = @At("HEAD"), remap = false, require = 0)
    private void jme$trackMovingForJamAlerts(
            long millisElapsed,
            @Nullable ObjectArrayList<Object2ObjectAVLTreeMap<Position, Object2ObjectAVLTreeMap<Position, VehiclePosition>>> vehiclePositions,
            int currentIndex,
            CallbackInfo ci
    ) {
        if (!JmeConfig.jamAlertsEnabled()) {
            return;
        }
        try {
            JamAlerts.onMoving((Vehicle) (Object) this, ((NameColorDataAccessor) (Object) this).jme$getData());
        } catch (Throwable ignored) {
        }
    }
}
