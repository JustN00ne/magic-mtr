/*
 * Universal rails. Licence notices: THIRD_PARTY_NOTICES (in the jar).
 */
package org.justnoone.jme.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.mtr.core.data.Position;
import org.mtr.core.data.Rail;
import org.mtr.core.path.SidingPathFinder;
import org.mtr.core.tool.Angle;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Paths through nodes at free angles. MTR only continues a path along a rail that leaves a node in exactly the
 * direction the path arrived in; rails at free angles differ slightly, so a rail within the tolerance (22.5 degrees,
 * or the system property {@code magic.pathAngleTolerance}, 0 to 45) also continues the path, but only if it is about
 * as well aligned (within 0.5 degrees) as the best aligned rail at that node, so a path never turns off a straight
 * line into a branch.
 */
@Mixin(value = SidingPathFinder.class, remap = false)
public abstract class UniversalSidingPathFinderMixin {

    @Unique
    private static final float JME_MAX_TURN_DEVIATION = jme$readTolerance();
    @Unique
    private static final float JME_BEST_MATCH_SLACK = 0.5F;
    @Unique
    private static final ThreadLocal<Angle> JME_CACHED_RAIL_ANGLE = new ThreadLocal<>();
    @Unique
    private static final ThreadLocal<Float> JME_BEST_DEVIATION = new ThreadLocal<>();

    @Shadow(remap = false)
    @Final
    private Object2ObjectOpenHashMap<Position, Object2ObjectOpenHashMap<Position, Rail>> positionsToRail;

    @Unique
    private static float jme$readTolerance() {
        for (final String property : new String[]{"magic.pathAngleTolerance", "fangsu.pathAngleTolerance"}) {
            try {
                final String value = System.getProperty(property);
                if (value != null) {
                    final float tolerance = Float.parseFloat(value.trim());
                    if (!Float.isNaN(tolerance)) {
                        return Math.max(0F, Math.min(45F, tolerance));
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return 22.5F;
    }

    @Unique
    private static float jme$deviation(Angle a, Angle b) {
        final float difference = Math.abs(a.angleDegrees - b.angleDegrees) % 360F;
        return Math.min(difference, 360F - difference);
    }

    @Inject(method = "getConnections(JLorg/mtr/core/path/SidingPathFinder$PositionAndAngle;Ljava/lang/Long;)Lorg/mtr/libraries/it/unimi/dsi/fastutil/objects/ObjectArrayList;", at = @At("HEAD"), require = 0, remap = false)
    private void jme$findBestDeviation(long elapsed, @Coerce Object node, Long timeOffset, CallbackInfoReturnable<?> cir) {
        float best = Float.NaN;
        try {
            final UniversalPathNodeAccessor accessor = (UniversalPathNodeAccessor) node;
            final Position position = accessor.jme$getPosition();
            final Angle angle = accessor.jme$getAngle();
            final Object2ObjectOpenHashMap<Position, Rail> rails = angle != null && position != null && positionsToRail != null ? positionsToRail.get(position) : null;
            if (rails != null) {
                for (final Rail rail : rails.values()) {
                    if (rail != null && rail.getSpeedLimitMetersPerMillisecond(position) > 0) {
                        final Angle railAngle = rail.getStartAngle(position);
                        if (railAngle != null) {
                            final float deviation = jme$deviation(angle, railAngle);
                            best = Float.isNaN(best) ? deviation : Math.min(best, deviation);
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
            best = Float.NaN;
        }
        JME_BEST_DEVIATION.set(best);
    }

    @WrapOperation(method = "lambda$getConnections$0", at = @At(value = "INVOKE", target = "Lorg/mtr/core/data/Rail;getSpeedLimitMetersPerMillisecond(Lorg/mtr/core/data/Position;)D"), remap = false)
    private static double jme$precomputeRailAngle(Rail rail, Position position, Operation<Double> original) {
        final double speedLimit = original.call(rail, position);
        JME_CACHED_RAIL_ANGLE.set(speedLimit > 0 ? rail.getStartAngle(position) : null);
        return speedLimit;
    }

    @ModifyExpressionValue(method = "lambda$getConnections$0", at = @At(value = "INVOKE", ordinal = 3), remap = false)
    private static Angle jme$matchNodeAngle(Angle nodeAngle) {
        final Angle railAngle = JME_CACHED_RAIL_ANGLE.get();
        if (nodeAngle == null || railAngle == null || nodeAngle == railAngle) {
            return nodeAngle;
        }
        final float deviation = jme$deviation(nodeAngle, railAngle);
        final Float bestBoxed = JME_BEST_DEVIATION.get();
        final float best = bestBoxed == null ? Float.NaN : bestBoxed;
        return deviation <= JME_MAX_TURN_DEVIATION && (Float.isNaN(best) || deviation <= best + JME_BEST_MATCH_SLACK) ? railAngle : nodeAngle;
    }

    @ModifyExpressionValue(method = "lambda$getConnections$0", at = @At(value = "INVOKE", target = "Lorg/mtr/core/data/Rail;getStartAngle(Lorg/mtr/core/data/Position;)Lorg/mtr/core/tool/Angle;", ordinal = 0), remap = false)
    private static Angle jme$reuseCachedRailAngle(Angle original) {
        final Angle cached = JME_CACHED_RAIL_ANGLE.get();
        return cached != null ? cached : original;
    }
}
