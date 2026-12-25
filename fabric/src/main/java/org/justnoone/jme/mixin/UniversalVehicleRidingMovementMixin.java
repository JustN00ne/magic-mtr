/*
 * Universal rails. Licence notices: THIRD_PARTY_NOTICES (in the jar).
 */
package org.justnoone.jme.mixin;

import org.justnoone.jme.client.render.RailRollRenderHelper;
import org.mtr.mapping.holder.Vector3d;
import org.mtr.mod.client.VehicleRidingMovement;
import org.mtr.mod.render.PositionAndRotation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Moves a player riding a train with the car's roll on universal rails, so they stay inside the rolled car.
 */
@Mixin(value = VehicleRidingMovement.class, remap = false)
public class UniversalVehicleRidingMovementMixin {

    @Redirect(method = "movePlayer(JJILorg/mtr/libraries/it/unimi/dsi/fastutil/objects/ObjectArrayList;Lorg/mtr/mod/client/GangwayMovementPositions;Lorg/mtr/mod/client/GangwayMovementPositions;Lorg/mtr/mod/client/GangwayMovementPositions;Lorg/mtr/mod/render/PositionAndRotation;)V",
            at = @At(value = "INVOKE", target = "Lorg/mtr/mod/render/PositionAndRotation;transformForwards(Ljava/lang/Object;Lorg/mtr/mod/render/PositionAndRotation$Rotate;Lorg/mtr/mod/render/PositionAndRotation$Rotate;Lorg/mtr/mod/render/PositionAndRotation$Translate;)Ljava/lang/Object;"),
            require = 0, remap = false)
    private static Object jme$rollRidingPlayerPosition(PositionAndRotation positionAndRotation, Object value, PositionAndRotation.Rotate pitchRotate, PositionAndRotation.Rotate yawRotate, PositionAndRotation.Translate translate) {
        final double rollDegrees = RailRollRenderHelper.getCurrentCarRollDegrees();
        if (value instanceof Vector3d && Double.isFinite(rollDegrees) && rollDegrees != 0) {
            final Vector3d local = (Vector3d) value;
            final double radians = Math.toRadians(rollDegrees);
            final double cos = Math.cos(radians);
            final double sin = Math.sin(radians);
            final double localX = local.getXMapped();
            final double localY = local.getYMapped();
            return positionAndRotation.transformForwards(new Vector3d(localX * cos - localY * sin, localX * sin + localY * cos, local.getZMapped()), pitchRotate, yawRotate, translate);
        }
        return positionAndRotation.transformForwards(value, pitchRotate, yawRotate, translate);
    }
}
