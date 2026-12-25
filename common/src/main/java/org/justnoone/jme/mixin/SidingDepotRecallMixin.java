package org.justnoone.jme.mixin;

import org.justnoone.jme.rail.DepotRecall;
import org.mtr.core.data.Platform;
import org.mtr.core.data.Siding;
import org.mtr.core.operation.ArrivalResponse;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Return-to-depot times of looping depots ({@link DepotRecall}): no train leaves the siding during the return window,
 * and departure boards do not list trains that will not come.
 */
@Mixin(value = Siding.class, remap = false)
public abstract class SidingDepotRecallMixin {

    @Unique
    private static final ThreadLocal<int[]> JME_RECALL_ARRIVALS_START = ThreadLocal.withInitial(() -> new int[1]);

    @Inject(method = "matchDeparture", at = @At("RETURN"), cancellable = true, remap = false)
    private void jme$holdDuringReturnWindow(CallbackInfoReturnable<Integer> cir) {
        if (cir.getReturnValueI() >= 0 && !DepotRecall.mayDepart((Siding) (Object) this)) {
            cir.setReturnValue(-1);
        }
    }

    @Inject(method = "getArrivals", at = @At("HEAD"), remap = false)
    private void jme$rememberRecallArrivalsStart(long currentMillis, Platform platform, long count, ObjectArrayList<ArrivalResponse> arrivals, CallbackInfo ci) {
        JME_RECALL_ARRIVALS_START.get()[0] = arrivals == null ? 0 : arrivals.size();
    }

    @Inject(method = "getArrivals", at = @At("RETURN"), remap = false)
    private void jme$dropArrivalsDuringReturnWindow(long currentMillis, Platform platform, long count, ObjectArrayList<ArrivalResponse> arrivals, CallbackInfo ci) {
        if (arrivals == null) {
            return;
        }
        final Siding siding = (Siding) (Object) this;
        for (int i = arrivals.size() - 1; i >= JME_RECALL_ARRIVALS_START.get()[0]; i--) {
            final ArrivalResponse arrival = arrivals.get(i);
            if (arrival != null && !DepotRecall.keepArrival(siding, arrival.getArrival(), arrival.getRealtime())) {
                arrivals.remove(i);
            }
        }
    }
}
