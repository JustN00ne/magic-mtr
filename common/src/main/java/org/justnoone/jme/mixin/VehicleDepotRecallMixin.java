package org.justnoone.jme.mixin;

import org.justnoone.jme.rail.DepotRecall;
import org.mtr.core.data.Vehicle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Return-to-depot times of looping depots ({@link DepotRecall}): a looping train gets the way back to its siding when
 * the return window starts, and its looping path back when it is sent out again.
 */
@Mixin(value = Vehicle.class, remap = false)
public abstract class VehicleDepotRecallMixin {

    @Inject(method = "simulate", at = @At("HEAD"), remap = false)
    private void jme$returnToDepot(CallbackInfo ci) {
        DepotRecall.tick((Vehicle) (Object) this);
    }

    @Inject(method = "startUp", at = @At("HEAD"), remap = false)
    private void jme$restoreLoop(long departureIndex, long sidingDepartureTime, CallbackInfo ci) {
        DepotRecall.restoreLoop((Vehicle) (Object) this);
    }
}
