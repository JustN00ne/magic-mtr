package org.justnoone.jme.rail;

import org.justnoone.jme.mixin.SavedRailBasePositionAccessor;
import org.mtr.core.data.Data;
import org.mtr.core.data.Platform;
import org.mtr.core.data.Position;
import org.mtr.core.data.Rail;
import org.mtr.core.tool.Vector;

import javax.annotation.Nullable;

/**
 * Links a car stop marker to the MTR platform next to it: the platform whose rail passes closest to the marker, within
 * {@link #MAX_HORIZONTAL_DISTANCE} blocks to the side and {@link #MAX_VERTICAL_DISTANCE} up or down. The marker's place
 * along that platform is where it is level with the platform's rail.
 * <p>
 * Distances are measured to the rail itself, following its curve: on a curved platform the straight line between the
 * platform's two ends can be many blocks away from the track (inside the curve), so markers beside the track were not
 * found, and the place along the platform is the distance along the curve (which is how trains stop at it, see
 * {@link PlatformStopPositionRegistry#adjustStoppingPoint}). The straight line is only used when the platform's rail is
 * not loaded.
 */
public final class CarStopMarkerLinker {

    public static final double MAX_HORIZONTAL_DISTANCE = 6;
    public static final double MAX_VERTICAL_DISTANCE = 4;
    /**
     * Distance between the points the rail's curve is sampled at, in blocks; the closest point is then found on the
     * straight pieces between them.
     */
    private static final double SAMPLE_STEP = 0.5;
    private static final int MAX_SAMPLES = 4096;

    private CarStopMarkerLinker() {
    }

    /**
     * @param error set to why no platform was found
     * @return the marker linked to the closest platform, or {@code null}
     */
    @Nullable
    public static CarStopMarkerRegistry.Marker link(Data data, String dimension, long x, long y, long z, CarStopMarkerRegistry.Rule rule, CarStopMarkerRegistry.Style style, String[] error) {
        if (data == null) {
            error[0] = "MTR's data for this dimension is not loaded";
            return null;
        }
        final double markerX = x + 0.5;
        final double markerZ = z + 0.5;
        Platform best = null;
        Position bestFrom = null;
        double bestDistance = Double.MAX_VALUE;
        double bestFraction = 0;
        final double[] result = new double[3];
        for (final Platform platform : data.platforms) {
            final SavedRailBasePositionAccessor accessor = (SavedRailBasePositionAccessor) (Object) platform;
            final Position position1 = accessor.jme$getPosition1();
            final Position position2 = accessor.jme$getPosition2();
            if (position1 == null || position2 == null) {
                continue;
            }
            final Rail rail = Data.tryGet(data.positionsToRail, position1, position2);
            if (!closestOnRail(rail, position1, markerX, markerZ, result)) {
                closestOnChord(position1, position2, markerX, markerZ, result);
            }
            final double horizontal = result[0];
            final double railY = result[2];
            if (horizontal > MAX_HORIZONTAL_DISTANCE || Math.abs(y - railY) > MAX_VERTICAL_DISTANCE || horizontal >= bestDistance) {
                continue;
            }
            best = platform;
            bestFrom = position1;
            bestDistance = horizontal;
            bestFraction = result[1];
        }
        if (best == null) {
            error[0] = "No MTR platform within " + (int) MAX_HORIZONTAL_DISTANCE + " blocks of the marker";
            return null;
        }
        return new CarStopMarkerRegistry.Marker(dimension, x, y, z, rule, best.getId(), bestFraction, bestFrom.getX(), bestFrom.getY(), bestFrom.getZ(), style);
    }

    /**
     * The point of the platform's rail closest to the marker (horizontally), following the rail's curve.
     *
     * @param result set to the horizontal distance, the fraction of the rail's length from {@code from}, and the rail's
     *               height there
     * @return {@code false} if the rail is missing (nothing is set then)
     */
    private static boolean closestOnRail(@Nullable Rail rail, Position from, double markerX, double markerZ, double[] result) {
        if (rail == null || rail.railMath == null) {
            return false;
        }
        final double length = rail.railMath.getLength();
        if (!(length > 0) || Double.isInfinite(length)) {
            return false;
        }
        // Cheap rejection: the marker is far from the rail's bounding box.
        final double margin = MAX_HORIZONTAL_DISTANCE + 1;
        if (markerX < rail.railMath.minX - margin || markerX > rail.railMath.maxX + 1 + margin || markerZ < rail.railMath.minZ - margin || markerZ > rail.railMath.maxZ + 1 + margin) {
            result[0] = Double.MAX_VALUE;
            result[1] = 0;
            result[2] = from.getY();
            return true;
        }
        // The curve runs in the rail's own direction, which can start at either end of the platform: walk it from the
        // end at "from", so the fraction is measured from there.
        final Vector start = rail.railMath.getPosition(0, false);
        final Vector end = rail.railMath.getPosition(length, false);
        final double fromX = from.getX() + 0.5;
        final double fromZ = from.getZ() + 0.5;
        final boolean reverse = squared(end.x - fromX, end.z - fromZ) < squared(start.x - fromX, start.z - fromZ);
        final int samples = (int) Math.max(1, Math.min(MAX_SAMPLES, Math.ceil(length / SAMPLE_STEP)));

        double bestDistanceSquared = Double.MAX_VALUE;
        double bestAlong = 0;
        double bestY = from.getY();
        Vector previous = rail.railMath.getPosition(0, reverse);
        double previousAlong = 0;
        for (int i = 1; i <= samples; i++) {
            final double along = length * i / samples;
            final Vector point = rail.railMath.getPosition(along, reverse);
            final double dx = point.x - previous.x;
            final double dz = point.z - previous.z;
            final double segmentSquared = dx * dx + dz * dz;
            final double t = segmentSquared <= 1e-9 ? 0 : Math.max(0, Math.min(1, ((markerX - previous.x) * dx + (markerZ - previous.z) * dz) / segmentSquared));
            final double distanceSquared = squared(markerX - (previous.x + dx * t), markerZ - (previous.z + dz * t));
            if (distanceSquared < bestDistanceSquared) {
                bestDistanceSquared = distanceSquared;
                bestAlong = previousAlong + (along - previousAlong) * t;
                bestY = previous.y + (point.y - previous.y) * t;
            }
            previous = point;
            previousAlong = along;
        }
        result[0] = Math.sqrt(bestDistanceSquared);
        result[1] = bestAlong / length;
        result[2] = bestY;
        return true;
    }

    /**
     * {@link #closestOnRail} on the straight line between the platform's ends, for when its rail is not loaded.
     */
    private static void closestOnChord(Position position1, Position position2, double markerX, double markerZ, double[] result) {
        final double ax = position1.getX() + 0.5;
        final double az = position1.getZ() + 0.5;
        final double dx = position2.getX() - position1.getX();
        final double dz = position2.getZ() - position1.getZ();
        final double lengthSquared = dx * dx + dz * dz;
        final double t = lengthSquared <= 1e-9 ? 0 : Math.max(0, Math.min(1, ((markerX - ax) * dx + (markerZ - az) * dz) / lengthSquared));
        result[0] = Math.hypot(markerX - (ax + dx * t), markerZ - (az + dz * t));
        result[1] = t;
        result[2] = position1.getY() + (position2.getY() - position1.getY()) * t;
    }

    private static double squared(double x, double z) {
        return x * x + z * z;
    }

    /**
     * The platform's number and station, for messages.
     */
    public static String describe(Data data, long platformId) {
        final Platform platform = data == null ? null : data.platformIdMap.get(platformId);
        if (platform == null) {
            return "an unknown platform";
        }
        final String station = platform.getStationName();
        return "platform " + platform.getName() + (station == null || station.isEmpty() ? "" : " (" + station.replace('|', ' ') + ")");
    }
}
