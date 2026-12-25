/*
 * Universal rails. Licence notices: THIRD_PARTY_NOTICES (in the jar).
 */
package org.justnoone.jme.mixin;

import org.justnoone.jme.client.render.RailRollRenderHelper;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectObjectImmutablePair;
import org.mtr.mapping.holder.Vector3d;
import org.mtr.mod.render.PositionAndRotation;
import org.mtr.mod.render.RenderVehicles;
import org.mtr.mod.render.StoredMatrixTransformations;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/**
 * Rolls trains with the rails' roll (universal rails' superelevation or tilt): the car bodies, bogies and the gangways
 * between cars. MAGIC's own rail tilt is applied separately (RenderVehiclesTiltMixin).
 */
@Mixin(value = RenderVehicles.class, remap = false)
public class UniversalRenderVehiclesMixin {

    @Inject(method = "render(JLorg/mtr/mapping/holder/Vector3d;)V", at = @At("HEAD"), require = 0, remap = false)
    private static void jme$beginUniversalVehicleFrame(long millisElapsed, Vector3d cameraShakeOffset, CallbackInfo ci) {
        RailRollRenderHelper.beginVehicleFrame();
    }

    @Inject(method = "getStoredMatrixTransformations(ZLorg/mtr/mod/render/PositionAndRotation;D)Lorg/mtr/mod/render/StoredMatrixTransformations;", at = @At("RETURN"), require = 0, remap = false)
    private static void jme$rollVehicleBody(boolean useOffset, PositionAndRotation positionAndRotation, double rotationDegrees, CallbackInfoReturnable<StoredMatrixTransformations> cir) {
        if (cir.getReturnValue() != null) {
            RailRollRenderHelper.applyTrainRoll(cir.getReturnValue(), positionAndRotation, useOffset);
        }
    }

    @Redirect(method = "lambda$render$14", at = @At(value = "INVOKE", target = "Lorg/mtr/mod/render/RenderVehicles;getRenderPositionAndRotation(Lorg/mtr/mapping/holder/Vector3d;Ljava/lang/Double;Lorg/mtr/mod/render/PositionAndRotation;Lorg/mtr/mod/render/PositionAndRotation;Lorg/mtr/mapping/holder/Vector3d;)Lorg/mtr/mod/render/PositionAndRotation;"), require = 0, remap = false)
    private static PositionAndRotation jme$captureCarFrame(Vector3d offsetVector, Double offsetRotation, PositionAndRotation ridingCarPositionAndRotation, PositionAndRotation absoluteVehicleCarPositionAndRotation, Vector3d cameraShakeOffset) {
        final boolean isRidingCar = ridingCarPositionAndRotation != null && ridingCarPositionAndRotation == absoluteVehicleCarPositionAndRotation;
        RailRollRenderHelper.beginCarFrame(absoluteVehicleCarPositionAndRotation, isRidingCar);
        return RenderVehicles.getRenderPositionAndRotation(offsetVector, offsetRotation, ridingCarPositionAndRotation, absoluteVehicleCarPositionAndRotation, cameraShakeOffset);
    }

    @ModifyVariable(method = "lambda$render$14", at = @At("HEAD"), argsOnly = true, index = 1, require = 0, remap = false)
    private static ObjectObjectImmutablePair<?, ?> jme$captureBogieSource(ObjectObjectImmutablePair<?, ?> vehicleCarDetails) {
        RailRollRenderHelper.captureBogieSource(vehicleCarDetails);
        return vehicleCarDetails;
    }

    @ModifyArgs(method = "lambda$render$12", at = @At(value = "INVOKE", target = "Lorg/mtr/mod/render/RenderVehicles;renderConnection(ZZZLorg/mtr/mod/render/RenderVehicles$PreviousConnectionPositions;Lorg/mtr/mapping/holder/Identifier;Lorg/mtr/mapping/holder/Identifier;Lorg/mtr/mapping/holder/Identifier;Lorg/mtr/mapping/holder/Identifier;Lorg/mtr/mapping/holder/Identifier;Lorg/mtr/mapping/holder/Identifier;Lorg/mtr/mod/render/PositionAndRotation;ZDDDDDDZ)V"), require = 0, remap = false)
    private static void jme$rollConnection(Args args) {
        // Arguments 10 and 11 are the connection's position and whether it uses the offset; 17 is its oscillation (roll).
        final double rollDegrees = RailRollRenderHelper.getConnectionRollDegrees(args.get(10), args.<Boolean>get(11));
        if (rollDegrees != 0) {
            args.set(17, args.<Double>get(17) + rollDegrees);
        }
    }
}
