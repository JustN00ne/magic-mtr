package org.justnoone.jme.rail;

import org.justnoone.jme.mixin.SavedRailBasePositionAccessor;
import org.mtr.core.data.Data;
import org.mtr.core.data.Platform;
import org.mtr.core.data.Position;

import javax.annotation.Nullable;

/**
 * Links a car stop marker to the MTR platform next to it: the platform whose rail passes closest to the marker, within
 * {@link #MAX_HORIZONTAL_DISTANCE} blocks to the side and {@link #MAX_VERTICAL_DISTANCE} up or down. The marker's place
 * along that platform is where it is level with the platform's rail.
 */
public final class CarStopMarkerLinker {

    public static final double MAX_HORIZONTAL_DISTANCE = 6;
    public static final double MAX_VERTICAL_DISTANCE = 4;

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
        for (final Platform platform : data.platforms) {
            final SavedRailBasePositionAccessor accessor = (SavedRailBasePositionAccessor) (Object) platform;
            final Position position1 = accessor.jme$getPosition1();
            final Position position2 = accessor.jme$getPosition2();
            if (position1 == null || position2 == null) {
                continue;
            }
            final double ax = position1.getX() + 0.5;
            final double az = position1.getZ() + 0.5;
            final double dx = position2.getX() - position1.getX();
            final double dz = position2.getZ() - position1.getZ();
            final double lengthSquared = dx * dx + dz * dz;
            final double t = lengthSquared <= 1e-9 ? 0 : Math.max(0, Math.min(1, ((markerX - ax) * dx + (markerZ - az) * dz) / lengthSquared));
            final double horizontal = Math.hypot(markerX - (ax + dx * t), markerZ - (az + dz * t));
            final double railY = position1.getY() + (position2.getY() - position1.getY()) * t;
            if (horizontal > MAX_HORIZONTAL_DISTANCE || Math.abs(y - railY) > MAX_VERTICAL_DISTANCE || horizontal >= bestDistance) {
                continue;
            }
            best = platform;
            bestFrom = position1;
            bestDistance = horizontal;
            bestFraction = t;
        }
        if (best == null) {
            error[0] = "No MTR platform within " + (int) MAX_HORIZONTAL_DISTANCE + " blocks of the marker";
            return null;
        }
        return new CarStopMarkerRegistry.Marker(dimension, x, y, z, rule, best.getId(), bestFraction, bestFrom.getX(), bestFrom.getY(), bestFrom.getZ(), style);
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
