/*
 * Universal rails. Licence notices: THIRD_PARTY_NOTICES (in the jar).
 */
package org.justnoone.jme.mixin;

import org.justnoone.jme.rail.universal.FreeAngle;
import org.mtr.core.data.Data;
import org.mtr.core.data.PathData;
import org.mtr.core.data.Position;
import org.mtr.core.data.Rail;
import org.mtr.core.tool.Angle;
import org.mtr.core.tool.Vector;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectObjectImmutablePair;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Paths over rails at free angles. On the client a path's rail is looked up in the client's rail data when the data it
 * is written with has no rails yet (tried again every 250 ms until found); a path's default rail keeps the exact angles
 * instead of MTR's 16 directions.
 */
@Mixin(value = PathData.class, remap = false)
public abstract class UniversalPathDataMixin {

    @Unique
    private static final long JME_RESOLVE_INTERVAL_MILLIS = 250L;

    @Shadow(remap = false)
    private Rail rail;

    @Unique
    private volatile boolean jme$unresolvedRail;
    @Unique
    private long jme$nextResolveMillis;

    @Shadow(remap = false)
    public abstract Position getOrderedPosition1();

    @Shadow(remap = false)
    public abstract Position getOrderedPosition2();

    @Inject(method = "writePathCache(Lorg/mtr/core/data/Data;)V", at = @At("HEAD"), cancellable = true, remap = false)
    private void jme$writePathCache(Data data, CallbackInfo ci) {
        if (data.positionsToRail.isEmpty()) {
            final Data clientData = jme$getClientData();
            if (clientData != null && clientData != data) {
                if (jme$tryResolve(clientData)) {
                    ci.cancel();
                    return;
                }
                jme$unresolvedRail = true;
                jme$nextResolveMillis = System.currentTimeMillis() + JME_RESOLVE_INTERVAL_MILLIS;
                return;
            }
        }
        jme$unresolvedRail = false;
    }

    @Inject(method = "getPosition(D)Lorg/mtr/core/tool/Vector;", at = @At("HEAD"), remap = false)
    private void jme$retryResolve(double distance, CallbackInfoReturnable<Vector> cir) {
        if (jme$unresolvedRail) {
            final long now = System.currentTimeMillis();
            if (now >= jme$nextResolveMillis) {
                jme$nextResolveMillis = now + JME_RESOLVE_INTERVAL_MILLIS;
                final Data clientData = jme$getClientData();
                if (clientData != null) {
                    jme$tryResolve(clientData);
                }
            }
        }
    }

    @Redirect(method = "defaultRail()Lorg/mtr/core/data/Rail;", at = @At(value = "INVOKE", target = "Lorg/mtr/core/data/Rail;getAngles(Lorg/mtr/core/data/Position;FLorg/mtr/core/data/Position;F)Lorg/mtr/libraries/it/unimi/dsi/fastutil/objects/ObjectObjectImmutablePair;"), require = 0, remap = false)
    private ObjectObjectImmutablePair<Angle, Angle> jme$exactDefaultAngles(Position position1, float angle1, Position position2, float angle2) {
        final float angleDifference = (float) Math.toDegrees(Math.atan2(position2.getZ() - position1.getZ(), position2.getX() - position1.getX()));
        final Angle start = FreeAngle.fromDegrees(angle1 + (Angle.similarFacing(angleDifference, angle1) ? 0F : 180F));
        final Angle end = FreeAngle.fromDegrees(angle2 + (Angle.similarFacing(angleDifference, angle2) ? 180F : 0F));
        return new ObjectObjectImmutablePair<>(start, end);
    }

    @Unique
    private boolean jme$tryResolve(Data data) {
        try {
            final Rail resolved = Data.tryGet(data.positionsToRail, getOrderedPosition1(), getOrderedPosition2());
            if (resolved != null) {
                rail = resolved;
                jme$unresolvedRail = false;
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /**
     * The client's rail data, or null on a dedicated server (where the client classes are missing).
     */
    @Unique
    private static Data jme$getClientData() {
        try {
            return org.mtr.mod.client.MinecraftClientData.getInstance();
        } catch (Throwable ignored) {
            return null;
        }
    }
}
