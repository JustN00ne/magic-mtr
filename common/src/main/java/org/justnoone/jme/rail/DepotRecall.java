package org.justnoone.jme.rail;

import org.justnoone.jme.mixin.NameColorDataAccessor;
import org.justnoone.jme.mixin.SidingRecallAccessor;
import org.justnoone.jme.mixin.VehicleMutableExtraDataAccessor;
import org.justnoone.jme.mixin.VehicleScheduleAccessor;
import org.justnoone.jme.mixin.VehicleSidingAccessor;
import org.justnoone.jme.util.CronTimetables;
import org.mtr.core.data.Data;
import org.mtr.core.data.Depot;
import org.mtr.core.data.PathData;
import org.mtr.core.data.Position;
import org.mtr.core.data.Siding;
import org.mtr.core.data.Vehicle;
import org.mtr.core.data.VehicleExtraData;
import org.mtr.core.serializer.JsonReader;
import org.mtr.core.simulation.Simulator;
import org.mtr.core.tool.Utilities;
import org.mtr.libraries.com.google.gson.JsonArray;
import org.mtr.libraries.com.google.gson.JsonObject;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;

import javax.annotation.Nullable;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

/**
 * Sends the trains of a "Repeat Indefinitely" depot back to their sidings outside its service hours
 * ({@link DepotRecallRegistry}). The "return window" below is the time outside them.
 * <p>
 * MTR gives a looping train a path made of the way out of the siding, the route, and a marker that sends it back to the
 * start of the route, forever: the way back to the siding is calculated but never used. During the return window each
 * looping train gets the same path with the way back in place of the marker, so it finishes the lap it is on, leaves
 * the loop where the way back starts and parks on its siding, as a train of a depot without "Repeat Indefinitely"
 * does. The siding sends no trains out during the window. When a parked train is sent out again it gets MTR's looping
 * path back.
 */
public final class DepotRecall {

    private static final double POSITION_EPSILON = 1e-6;

    private DepotRecall() {
    }

    /**
     * Called every simulation step of a train (server side). Gives a looping train the way back to its siding once the
     * depot's return window has started.
     */
    public static void tick(Vehicle vehicle) {
        if (DepotRecallRegistry.isEmpty() || vehicle == null || !vehicle.getIsOnRoute()) {
            return;
        }
        final VehicleExtraData extraData = vehicle.vehicleExtraData;
        if (extraData == null || !isLooping(extraData.immutablePath)) {
            return;
        }
        final Siding siding = ((VehicleSidingAccessor) (Object) vehicle).jme$getSiding();
        final DepotRecallRegistry.Settings settings = getSettings(siding);
        if (settings == null) {
            return;
        }
        final Data data = getServerData(siding);
        if (data == null || elapsedInWindow((Depot) siding.area, settings, data, data.getCurrentMillis()) < 0) {
            return;
        }

        final List<PathData> path = extraData.immutablePath;
        final ObjectArrayList<PathData> wayBack = ((SidingRecallAccessor) (Object) siding).jme$getPathMainRouteToSiding();
        if (wayBack == null || wayBack.isEmpty()) {
            return;
        }
        final int exitIndex = findExit(path, ((org.justnoone.jme.mixin.VehicleExtraDataAccessor) (Object) extraData).jme$getRepeatIndex1(), wayBack.get(0));
        if (exitIndex < 0) {
            return;
        }
        // Already past the point where the way back starts on this lap: finish the lap, the next one ends there.
        final double railProgress = ((VehicleScheduleAccessor) (Object) vehicle).jme$getRailProgress();
        if (railProgress > path.get(exitIndex).getEndDistance() - POSITION_EPSILON) {
            return;
        }

        final ObjectArrayList<PathData> newPath = new ObjectArrayList<>(path.subList(0, exitIndex + 1));
        final double offset = path.get(exitIndex).getEndDistance() - wayBack.get(0).getStartDistance();
        for (final PathData pathData : wayBack) {
            newPath.add(Math.abs(offset) < POSITION_EPSILON ? pathData : new PathData(pathData, pathData.getStartDistance() + offset, pathData.getEndDistance() + offset));
        }

        final VehicleExtraData returning = copyWithPath(extraData, newPath);
        if (returning == null) {
            return;
        }
        ((VehicleMutableExtraDataAccessor) (Object) vehicle).jme$setVehicleExtraData(returning);
        ((TimetableAligned) (Object) vehicle).jme$alignTimetable(path, returning.immutablePath, exitIndex + 1);
    }

    /**
     * Called when a train leaves its siding (server side). A train that came back during a return window still has the
     * one-way path; give it MTR's looping path again.
     */
    public static void restoreLoop(Vehicle vehicle) {
        if (vehicle == null || vehicle.vehicleExtraData == null || isLooping(vehicle.vehicleExtraData.immutablePath)) {
            return;
        }
        final Siding siding = ((VehicleSidingAccessor) (Object) vehicle).jme$getSiding();
        if (siding == null || !(siding.area instanceof Depot) || getServerData(siding) == null) {
            return;
        }
        final Depot depot = (Depot) siding.area;
        if (!depot.getRepeatInfinitely() || depot.getTransportMode().continuousMovement) {
            return;
        }
        final SidingRecallAccessor paths = (SidingRecallAccessor) (Object) siding;
        if (paths.jme$getPathSidingToMainRoute().isEmpty() || paths.jme$getPathMainRoute().isEmpty() || paths.jme$getDefaultPathData() == null) {
            return;
        }
        final VehicleExtraData looping = VehicleExtraData.create(
                depot.getId(),
                siding.getId(),
                siding.getRailLength(),
                siding.getVehicleCars(),
                paths.jme$getPathSidingToMainRoute(),
                paths.jme$getPathMainRoute(),
                paths.jme$getPathMainRouteToSiding(),
                paths.jme$getDefaultPathData(),
                true,
                siding.getAcceleration(),
                siding.getDeceleration(),
                siding.getIsManual(),
                siding.getMaxManualSpeed(),
                siding.getManualToAutomaticTime()
        );
        if (isLooping(looping.immutablePath)) {
            ((VehicleMutableExtraDataAccessor) (Object) vehicle).jme$setVehicleExtraData(looping);
        }
    }

    /**
     * @return whether the siding may send a train out now (always, unless its depot is in its return window)
     */
    public static boolean mayDepart(Siding siding) {
        if (DepotRecallRegistry.isEmpty()) {
            return true;
        }
        final DepotRecallRegistry.Settings settings = getSettings(siding);
        final Data data = settings == null ? null : getServerData(siding);
        return data == null || elapsedInWindow((Depot) siding.area, settings, data, data.getCurrentMillis()) < 0;
    }

    /**
     * Whether a departure board should list an arrival at {@code arrivalMillis}. Inside the return window only trains
     * already running are listed, and only while they can still be on their last lap.
     */
    public static boolean keepArrival(Siding siding, long arrivalMillis, boolean realtime) {
        if (DepotRecallRegistry.isEmpty()) {
            return true;
        }
        final DepotRecallRegistry.Settings settings = getSettings(siding);
        final Data data = settings == null ? null : getServerData(siding);
        if (data == null) {
            return true;
        }
        final long elapsed = elapsedInWindow((Depot) siding.area, settings, data, arrivalMillis);
        if (elapsed < 0) {
            return true;
        }
        if (!realtime) {
            return false;
        }
        // A train past the exit when the window starts runs at most one more full lap before it leaves the loop.
        final double lapMillis = ((SidingRecallAccessor) (Object) siding).jme$getTimeOffsetForRepeating();
        return lapMillis <= 0 || elapsed <= 2 * lapMillis;
    }

    /**
     * @return milliseconds since the depot's last service period ended, if it is out of service at {@code millis}, else
     * -1. Uses the clock the service hours are set to, by default the depot's: Minecraft time, or real time in the time
     * zone of the depot's cron timetable (else the server's). Minecraft time is in real milliseconds too (scaled by the
     * length of a Minecraft day).
     */
    public static long elapsedInWindow(Depot depot, DepotRecallRegistry.Settings settings, Data data, long millis) {
        final long dayMillis;
        final long timeOfDay;
        if (settings.usesRealTime(depot.getUseRealTime())) {
            final CronTimetableRegistry.Entry cron = CronTimetableRegistry.get(depot.getId());
            final ZoneId zone = cron != null ? cron.zone : CronTimetables.resolveZone("");
            dayMillis = CronTimetables.MILLIS_PER_DAY;
            timeOfDay = Instant.ofEpochMilli(millis).atZone(zone).toLocalTime().toNanoOfDay() / 1_000_000L;
        } else if (data instanceof Simulator) {
            final Simulator simulator = (Simulator) data;
            dayMillis = simulator.getGameMillisPerDay();
            if (dayMillis <= 0) {
                return -1;
            }
            timeOfDay = Math.floorMod(millis - simulator.getMillisOfGameMidnight(), dayMillis);
        } else {
            return -1;
        }
        return settings.timeSinceServiceEnded(timeOfDay, dayMillis);
    }

    /**
     * @return the return window of the siding's depot, if the depot loops and has one
     */
    @Nullable
    private static DepotRecallRegistry.Settings getSettings(@Nullable Siding siding) {
        if (siding == null || !(siding.area instanceof Depot) || siding.getIsManual()) {
            return null;
        }
        final Depot depot = (Depot) siding.area;
        if (!depot.getRepeatInfinitely() || depot.getTransportMode().continuousMovement) {
            return null;
        }
        return DepotRecallRegistry.get(depot.getId());
    }

    /**
     * @return the simulator the siding belongs to, or {@code null} on the client
     */
    @Nullable
    private static Data getServerData(Siding siding) {
        final Data data = ((NameColorDataAccessor) (Object) siding).jme$getData();
        return data instanceof Simulator ? data : null;
    }

    /**
     * MTR ends a looping path with a marker reaching to {@link Double#MAX_VALUE} (see {@code VehicleExtraData#create}).
     */
    private static boolean isLooping(@Nullable List<PathData> path) {
        return path != null && !path.isEmpty() && path.get(path.size() - 1).getEndDistance() == Double.MAX_VALUE;
    }

    /**
     * @return the last path index of the lap (at or after {@code lapStart}, before the marker) that ends where the way
     * back to the siding starts, or -1
     */
    private static int findExit(List<PathData> path, int lapStart, PathData wayBackStart) {
        final Position start = travelStart(wayBackStart);
        if (start == null) {
            return -1;
        }
        for (int i = path.size() - 2; i >= Math.max(0, lapStart); i--) {
            if (start.equals(travelEnd(path.get(i)))) {
                return i;
            }
        }
        return -1;
    }

    @Nullable
    private static Position travelStart(PathData pathData) {
        return pathData == null ? null : pathData.reversePositions ? pathData.getOrderedPosition2() : pathData.getOrderedPosition1();
    }

    @Nullable
    private static Position travelEnd(PathData pathData) {
        return pathData == null ? null : pathData.reversePositions ? pathData.getOrderedPosition1() : pathData.getOrderedPosition2();
    }

    /**
     * Copies the train's data (passengers, route and stop information, doors) with a one-way path.
     */
    @Nullable
    private static VehicleExtraData copyWithPath(VehicleExtraData extraData, ObjectArrayList<PathData> newPath) {
        try {
            final JsonObject json = Utilities.getJsonObjectFromData(extraData);
            final JsonArray pathArray = new JsonArray();
            for (final PathData pathData : newPath) {
                pathArray.add(Utilities.getJsonObjectFromData(pathData));
            }
            json.add("path", pathArray);
            json.addProperty("repeatIndex2", 0L);
            json.addProperty("totalDistance", newPath.get(newPath.size() - 1).getEndDistance());
            return new VehicleExtraData(new JsonReader(json));
        } catch (Throwable ignored) {
            return null;
        }
    }
}
