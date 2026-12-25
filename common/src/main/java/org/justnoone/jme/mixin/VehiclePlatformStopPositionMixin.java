package org.justnoone.jme.mixin;

import org.justnoone.jme.rail.PlatformStopPositionRegistry;
import org.mtr.core.data.PathData;
import org.mtr.core.data.Vehicle;
import org.mtr.core.data.VehicleExtraData;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Field;
import java.util.List;

@Mixin(value = Vehicle.class, remap = false)
public abstract class VehiclePlatformStopPositionMixin {

    @Shadow
    public VehicleExtraData vehicleExtraData;

    @Unique
    private double jme$stoppedPlatformProgressOverride = Double.NaN;
    @Unique
    private static volatile Field jme$railProgressField;

    @Redirect(
            method = "getPathStoppingPoint()D",
            at = @At(value = "INVOKE", target = "Lorg/mtr/core/data/PathData;getEndDistance()D", ordinal = 0),
            require = 0
    )
    private double jme$getAdjustedPassedPlatformPoint(PathData pathData) {
        final double adjustedStoppingPoint = jme$adjustStoppingPoint(pathData);
        return adjustedStoppingPoint == pathData.getEndDistance() ? adjustedStoppingPoint : adjustedStoppingPoint - 1.0e-4D;
    }

    @Redirect(
            method = "getPathStoppingPoint()D",
            at = @At(value = "INVOKE", target = "Lorg/mtr/core/data/PathData;getEndDistance()D", ordinal = 1),
            require = 0
    )
    private double jme$getAdjustedPathStoppingPoint(PathData pathData) {
        return jme$adjustStoppingPoint(pathData);
    }

    @Redirect(
            method = "setNextStoppingIndex()V",
            at = @At(value = "INVOKE", target = "Lorg/mtr/core/tool/Utilities;getIndexFromConditionalList(Ljava/util/List;D)I"),
            require = 0
    )
    private int jme$getNextStoppingSearchIndex(List<PathData> path, double railProgress) {
        final int pathIndex = org.mtr.core.tool.Utilities.getIndexFromConditionalList(path, railProgress);
        if (path == null || pathIndex < 0 || pathIndex >= path.size()) {
            return pathIndex;
        }

        final PathData pathData = path.get(pathIndex);
        if (pathData == null || !jme$isEffectivelyAdjusted(pathData)) {
            return pathIndex;
        }

        final double adjustedStoppingPoint = jme$adjustStoppingPoint(pathData);
        if (Math.abs(railProgress - adjustedStoppingPoint) < 1.0e-3D) {
            return Math.min(pathIndex + 1, path.size());
        }
        return pathIndex;
    }


    @Inject(
            method = "simulateStopped(JLorg/mtr/libraries/it/unimi/dsi/fastutil/objects/ObjectArrayList;I)V",
            at = @At("HEAD"),
            require = 0
    )
    private void jme$normalizeAdjustedStopProgress(long millisElapsed, ObjectArrayList<?> trains, int pathIndex, CallbackInfo ci) {
        if (vehicleExtraData == null || vehicleExtraData.immutablePath == null || pathIndex < 0 || pathIndex >= vehicleExtraData.immutablePath.size()) {
            return;
        }
        final PathData pathData = vehicleExtraData.immutablePath.get(pathIndex);
        if (pathData == null || !jme$isEffectivelyAdjusted(pathData)) {
            return;
        }

        final double adjustedStoppingPoint = jme$adjustStoppingPoint(pathData);
        final double railProgress = jme$getRailProgress();
        // If we are within 0.5 blocks of the adjusted stopping point, clamp it perfectly
        // so that the override triggers.
        if (Math.abs(railProgress - adjustedStoppingPoint) < 0.5D) {
            jme$setRailProgress(adjustedStoppingPoint);
        }
    }

    @ModifyArg(
            method = "simulate(JLorg/mtr/libraries/it/unimi/dsi/fastutil/objects/ObjectArrayList;Lorg/mtr/libraries/it/unimi/dsi/fastutil/longs/Long2LongAVLTreeMap;)V",
            at = @At(value = "INVOKE", target = "Lorg/mtr/core/data/Vehicle;simulateStopped(JLorg/mtr/libraries/it/unimi/dsi/fastutil/objects/ObjectArrayList;I)V"),
            index = 2,
            require = 0
    )
    private int jme$useNextSegmentForAdjustedPlatformStop(int pathIndex) {
        jme$stoppedPlatformProgressOverride = Double.NaN;
        if (vehicleExtraData == null || vehicleExtraData.immutablePath == null || pathIndex < 0 || pathIndex >= vehicleExtraData.immutablePath.size()) {
            return pathIndex;
        }

        final PathData pathData = vehicleExtraData.immutablePath.get(pathIndex);
        if (pathData == null || !jme$isEffectivelyAdjusted(pathData)) {
            return pathIndex;
        }

        final double adjustedStoppingPoint = jme$adjustStoppingPoint(pathData);
        if (pathIndex + 1 < vehicleExtraData.immutablePath.size() && Math.abs(jme$getRailProgress() - adjustedStoppingPoint) < 1.0e-4D) {
            jme$stoppedPlatformProgressOverride = adjustedStoppingPoint;
            return pathIndex + 1;
        }
        return pathIndex;
    }

    @Redirect(
            method = "simulateStopped(JLorg/mtr/libraries/it/unimi/dsi/fastutil/objects/ObjectArrayList;I)V",
            at = @At(value = "INVOKE", target = "Lorg/mtr/core/data/PathData;getStartDistance()D", ordinal = 0),
            require = 0
    )
    private double jme$getManualStoppedPlatformProgress(PathData pathData) {
        return jme$getStoppedPlatformProgress(pathData);
    }

    @Redirect(
            method = "simulateStopped(JLorg/mtr/libraries/it/unimi/dsi/fastutil/objects/ObjectArrayList;I)V",
            at = @At(value = "INVOKE", target = "Lorg/mtr/core/data/PathData;getStartDistance()D", ordinal = 2),
            require = 0
    )
    private double jme$getAutomaticStoppedPlatformProgress(PathData pathData) {
        return jme$getStoppedPlatformProgress(pathData);
    }

    @Redirect(
            method = "simulateStopped(JLorg/mtr/libraries/it/unimi/dsi/fastutil/objects/ObjectArrayList;I)V",
            at = @At(value = "FIELD", target = "Lorg/mtr/core/data/Vehicle;railProgress:D", opcode = Opcodes.PUTFIELD),
            require = 0
    )
    private void jme$setStoppedRailProgress(Vehicle vehicle, double value) {
        if (!Double.isFinite(jme$stoppedPlatformProgressOverride)) {
            jme$setRailProgress(value);
            return;
        }

        // If we have an override, we must determine if the train is reversing.
        // If it is NOT reversing, we return early to keep the train at the adjusted stopping point.
        // If it IS reversing, we must apply the new 'value' (which is the opposite rail coordinate),
        // but adjusted by the distance the train DID NOT travel on the platform!
        if (vehicle.vehicleExtraData != null && vehicle.vehicleExtraData.immutablePath != null) {
            int pathIndex = org.mtr.core.tool.Utilities.getIndexFromConditionalList(vehicle.vehicleExtraData.immutablePath, jme$stoppedPlatformProgressOverride);
            if (pathIndex >= 0 && pathIndex < vehicle.vehicleExtraData.immutablePath.size()) {
                PathData currentPathData = vehicle.vehicleExtraData.immutablePath.get(pathIndex);
                int nextIndex = ((VehicleExtraDataAccessor) vehicle.vehicleExtraData).jme$getRepeatIndex2() > 0 && pathIndex + 1 >= ((VehicleExtraDataAccessor) vehicle.vehicleExtraData).jme$getRepeatIndex2() ? ((VehicleExtraDataAccessor) vehicle.vehicleExtraData).jme$getRepeatIndex1() : pathIndex + 1;
                if (nextIndex < vehicle.vehicleExtraData.immutablePath.size()) {
                    PathData nextPathData = vehicle.vehicleExtraData.immutablePath.get(nextIndex);
                    if (currentPathData != null && nextPathData != null && currentPathData.isOppositeRail(nextPathData)) {
                        // The train is reversing!
                        // MTR sets value = nextPathData.getStartDistance() + trainLength.
                        // But the train stopped early at jme$stoppedPlatformProgressOverride.
                        // Distance not traveled = currentPathData.getEndDistance() - jme$stoppedPlatformProgressOverride.
                        // When reversing, the train's head is shifted forward on the opposite rail by this untraveled distance.
                        double untraveledDistance = currentPathData.getEndDistance() - jme$stoppedPlatformProgressOverride;
                        jme$setRailProgress(value + untraveledDistance);
                        return;
                    }
                    if (nextIndex != pathIndex + 1) {
                        // "Repeat infinitely" depots: the path holds the loop's first platform twice, at the end of the
                        // depot's path (just before repeatIndex1) and again at the end of the loop (just before
                        // repeatIndex2). Leaving the second copy, MTR jumps back to the start of the loop. Keeping the
                        // train where it stopped (as for a continuous path) made it run on to the end of the loop and
                        // stop a second time there (at the platform's end) before jumping. Make the jump instead, to
                        // the same place on the first copy of the platform.
                        final PathData loopPlatform = nextIndex > 0 ? vehicle.vehicleExtraData.immutablePath.get(nextIndex - 1) : null;
                        if (currentPathData != null && loopPlatform != null && loopPlatform.isSameRail(currentPathData)) {
                            jme$setRailProgress(loopPlatform.getStartDistance() + (jme$stoppedPlatformProgressOverride - currentPathData.getStartDistance()));
                        } else {
                            jme$setRailProgress(value);
                        }
                        return;
                    }
                }
            }
        }

        // Not reversing, just stopped in the middle of a continuous path. Ignore the MTR snap to next rail.
    }

    @Inject(
            method = "simulateStopped(JLorg/mtr/libraries/it/unimi/dsi/fastutil/objects/ObjectArrayList;I)V",
            at = @At("TAIL"),
            require = 0
    )
    private void jme$clearStoppedPlatformProgressOverride(long millisElapsed, ObjectArrayList<?> trains, int pathIndex, CallbackInfo ci) {
        jme$stoppedPlatformProgressOverride = Double.NaN;
    }

    /**
     * Whether this train stops somewhere else than at the end of the platform (a stop position, or a car stop marker
     * that matches its number of cars); otherwise MTR's own stopping is left alone.
     */
    @Unique
    private boolean jme$isEffectivelyAdjusted(PathData pathData) {
        return PlatformStopPositionRegistry.isAdjusted(pathData.getSavedRailBaseId()) && jme$adjustStoppingPoint(pathData) < pathData.getEndDistance() - 1.0e-6D;
    }

    private double jme$adjustStoppingPoint(PathData pathData) {
        final double defaultStoppingPoint = pathData.getEndDistance();
        final double trainLength = vehicleExtraData == null ? 0D : vehicleExtraData.getTotalVehicleLength();
        final int carCount = vehicleExtraData == null ? 0 : vehicleExtraData.immutableVehicleCars.size();
        // Dutch car stop markers only apply to some route types (MAGIC's, eg Intercity), and French TGV boards to trains
        // whose cars or route say TGV, see CarStopMarkerRegistry.
        final VehicleExtraData extraData = vehicleExtraData;
        return PlatformStopPositionRegistry.adjustStoppingPoint(pathData, defaultStoppingPoint, trainLength, carCount, () -> new org.justnoone.jme.rail.CarStopMarkerRegistry.Train(
                carCount,
                trainLength,
                () -> extraData == null ? "" : org.justnoone.jme.util.RouteTypeKeys.getEffectiveKey(
                        extraData.getThisRouteType(),
                        org.justnoone.jme.config.RouteTypeOverrideConfig.getRouteType(org.justnoone.jme.util.RouteTypeKeys.toRouteIdHex(extraData.getThisRouteId()))
                ),
                () -> {
                    final java.util.List<String> ids = new java.util.ArrayList<>();
                    if (extraData != null) {
                        extraData.immutableVehicleCars.forEach(car -> ids.add(car.getVehicleId()));
                    }
                    return ids;
                },
                () -> extraData == null ? "" : extraData.getThisRouteName()
        ));
    }

    private double jme$getStoppedPlatformProgress(PathData pathData) {
        if (Double.isFinite(jme$stoppedPlatformProgressOverride)) {
            return jme$stoppedPlatformProgressOverride;
        }
        if (!jme$isEffectivelyAdjusted(pathData)) {
            return pathData.getStartDistance();
        }
        return jme$adjustStoppingPoint(pathData);
    }

    @Unique
    private double jme$getRailProgress() {
        try {
            return jme$getRailProgressField().getDouble(this);
        } catch (Exception ignored) {
            return Double.NaN;
        }
    }

    @Unique
    private void jme$setRailProgress(double value) {
        try {
            jme$getRailProgressField().setDouble(this, value);
        } catch (Exception ignored) {
        }
    }

    @Unique
    private static Field jme$getRailProgressField() throws NoSuchFieldException {
        Field field = jme$railProgressField;
        if (field != null) {
            return field;
        }

        Class<?> targetClass = Vehicle.class;
        while (targetClass != null) {
            try {
                field = targetClass.getDeclaredField("railProgress");
                field.setAccessible(true);
                jme$railProgressField = field;
                return field;
            } catch (NoSuchFieldException ignored) {
                targetClass = targetClass.getSuperclass();
            }
        }
        throw new NoSuchFieldException("railProgress");
    }
}
