package org.justnoone.jme.network;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import org.justnoone.jme.config.RouteTypeOverrideConfig;
import org.justnoone.jme.dashboard.DashboardClientInfo;
import org.justnoone.jme.dashboard.MagicDashboardServer;
import org.justnoone.jme.rail.PlatformStopPositionRegistry;
import org.justnoone.jme.rail.RouteWaypointRegistry;
import org.justnoone.jme.rail.StationCodeRegistry;
import org.justnoone.jme.rail.CarStopMarkerRegistry;
import org.mtr.core.data.Position;
import org.justnoone.jme.rail.AlternativePlatformRegistry;
import org.justnoone.jme.rail.CronTimetableRegistry;
import org.justnoone.jme.rail.DepotCancellationRegistry;
import org.justnoone.jme.rail.DepotRecallRegistry;
import org.justnoone.jme.rail.MagicRailConstants;
import org.justnoone.jme.rail.RouteTimetableRegistry;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Keeps clients in sync with the server's route types, alternative platforms, depot cancellation settings, cron
 * timetables and route timetables.
 * <p>
 * Both are stored in server-side config files. Previously each client only read its own local copy, so on a
 * dedicated server a selection was shown only on the machine that made it (and was lost when reopening the GUI
 * from another client). The server now pushes a snapshot on join and after every change.
 */
public final class MagicRouteStateSync {

    private static final int MAX_ENTRIES = 1 << 16;

    private MagicRouteStateSync() {
    }

    public static void sendTo(ServerPlayerEntity player) {
        if (player != null) {
            MagicNetworkingCompat.sendToPlayer(player, MagicRailConstants.SYNC_ROUTE_STATE_PACKET_ID, writeSnapshot());
        }
    }

    public static void broadcast(Object server) {
        if (!(server instanceof MinecraftServer)) {
            return;
        }
        for (final ServerPlayerEntity player : ((MinecraftServer) server).getPlayerManager().getPlayerList()) {
            sendTo(player);
        }
    }

    /**
     * Reads the packet on the network thread and returns the work that applies it, to be run on the client thread.
     */
    public static Runnable readSnapshot(PacketByteBuf packetByteBuf) {
        final Map<String, String> routeTypes = new HashMap<>();
        final Map<String, Boolean> alternativePlatformsEnabled = new HashMap<>();
        final Map<String, List<Long>> alternatives = new HashMap<>();

        final int routeTypeCount = Math.min(MAX_ENTRIES, packetByteBuf.readVarInt());
        for (int i = 0; i < routeTypeCount; i++) {
            routeTypes.put(packetByteBuf.readString(), packetByteBuf.readString());
        }

        final int enabledCount = Math.min(MAX_ENTRIES, packetByteBuf.readVarInt());
        for (int i = 0; i < enabledCount; i++) {
            alternativePlatformsEnabled.put(packetByteBuf.readString(), packetByteBuf.readBoolean());
        }

        final int alternativeCount = Math.min(MAX_ENTRIES, packetByteBuf.readVarInt());
        for (int i = 0; i < alternativeCount; i++) {
            final String key = packetByteBuf.readString();
            final int size = Math.min(MAX_ENTRIES, packetByteBuf.readVarInt());
            final List<Long> platformIds = new ArrayList<>(size);
            for (int j = 0; j < size; j++) {
                platformIds.add(packetByteBuf.readLong());
            }
            alternatives.put(key, platformIds);
        }

        final Map<Long, DepotCancellationRegistry.Settings> cancellations = new HashMap<>();
        final Map<Long, CronTimetableRegistry.Entry> cronTimetables = new HashMap<>();
        Boolean alternativePlatformsServerEnabled = null;
        if (packetByteBuf.readableBytes() > 0) {
            final int cancellationCount = Math.min(MAX_ENTRIES, packetByteBuf.readVarInt());
            for (int i = 0; i < cancellationCount; i++) {
                final long depotId = packetByteBuf.readLong();
                final boolean enabled = packetByteBuf.readBoolean();
                final int thresholdMinutes = packetByteBuf.readVarInt();
                cancellations.put(depotId, new DepotCancellationRegistry.Settings(enabled, thresholdMinutes, DepotCancellationRegistry.Action.DESPAWN));
            }

            final int cronCount = Math.min(MAX_ENTRIES, packetByteBuf.readVarInt());
            for (int i = 0; i < cronCount; i++) {
                final long depotId = packetByteBuf.readLong();
                final String expression = packetByteBuf.readString();
                final String zoneId = packetByteBuf.readString();
                final boolean enabled = packetByteBuf.readBoolean();
                cronTimetables.put(depotId, new CronTimetableRegistry.Entry(expression, zoneId, enabled));
            }

            // Appended in 1.3.6; older servers do not send it.
            if (packetByteBuf.readableBytes() > 0) {
                alternativePlatformsServerEnabled = packetByteBuf.readBoolean();
            }
        }

        // Appended in 1.5.0; older servers do not send it.
        final Map<Long, RouteTimetableRegistry.Entry> routeTimetables = new HashMap<>();
        if (packetByteBuf.readableBytes() > 0) {
            final int routeTimetableCount = Math.min(MAX_ENTRIES, packetByteBuf.readVarInt());
            for (int i = 0; i < routeTimetableCount; i++) {
                final long routeId = packetByteBuf.readLong();
                final long minimumDwellMillis = packetByteBuf.readVarLong();
                final int headcodeClass = packetByteBuf.readVarInt();
                final int stopCount = Math.min(MAX_ENTRIES, packetByteBuf.readVarInt());
                final long[] platformIds = new long[stopCount];
                final long[] offsets = new long[stopCount];
                for (int j = 0; j < stopCount; j++) {
                    platformIds[j] = packetByteBuf.readLong();
                    offsets[j] = packetByteBuf.readLong();
                }
                routeTimetables.put(routeId, new RouteTimetableRegistry.Entry(minimumDwellMillis, headcodeClass, platformIds, offsets));
            }
        }

        // Appended in 1.6.0.
        final Map<Long, DepotRecallRegistry.Settings> depotRecalls = new HashMap<>();
        if (packetByteBuf.readableBytes() > 0) {
            final int recallCount = Math.min(MAX_ENTRIES, packetByteBuf.readVarInt());
            for (int i = 0; i < recallCount; i++) {
                final long depotId = packetByteBuf.readLong();
                depotRecalls.put(depotId, readServiceHours(packetByteBuf));
            }
        }

        // Appended later in 1.6.0: station codes, route waypoints, platform stop positions and the web map's address.
        Map<Long, String> stationCodes = null;
        Map<Long, List<RouteWaypointRegistry.Waypoint>> routeWaypoints = null;
        Map<Long, String> stopPositions = null;
        boolean dashboardRunning = false;
        int dashboardPort = 0;
        String dashboardPublicUrl = "";
        boolean hasDashboardInfo = false;
        if (packetByteBuf.readableBytes() > 0) {
            stationCodes = new HashMap<>();
            final int codeCount = Math.min(MAX_ENTRIES, packetByteBuf.readVarInt());
            for (int i = 0; i < codeCount; i++) {
                final long stationId = packetByteBuf.readLong();
                stationCodes.put(stationId, packetByteBuf.readString());
            }

            routeWaypoints = new HashMap<>();
            final int routeCount = Math.min(MAX_ENTRIES, packetByteBuf.readVarInt());
            for (int i = 0; i < routeCount; i++) {
                final long routeId = packetByteBuf.readLong();
                routeWaypoints.put(routeId, readWaypoints(packetByteBuf));
            }

            stopPositions = new HashMap<>();
            final int stopCount = Math.min(MAX_ENTRIES, packetByteBuf.readVarInt());
            for (int i = 0; i < stopCount; i++) {
                final long platformId = packetByteBuf.readLong();
                stopPositions.put(platformId, packetByteBuf.readString());
            }

            dashboardRunning = packetByteBuf.readBoolean();
            dashboardPort = packetByteBuf.readVarInt();
            dashboardPublicUrl = packetByteBuf.readString();
            hasDashboardInfo = true;
        }

        // Car stop markers (after the web map's address).
        List<CarStopMarkerRegistry.Marker> carStopMarkers = null;
        if (packetByteBuf.readableBytes() > 0) {
            carStopMarkers = new ArrayList<>();
            final int markerCount = Math.min(MAX_ENTRIES, packetByteBuf.readVarInt());
            for (int i = 0; i < markerCount; i++) {
                final String dimension = packetByteBuf.readString();
                final long x = packetByteBuf.readLong();
                final long y = packetByteBuf.readLong();
                final long z = packetByteBuf.readLong();
                final String ruleText = packetByteBuf.readString();
                final long platformId = packetByteBuf.readLong();
                final double fraction = packetByteBuf.readDouble();
                final long fromX = packetByteBuf.readLong();
                final long fromY = packetByteBuf.readLong();
                final long fromZ = packetByteBuf.readLong();
                final CarStopMarkerRegistry.Style style = CarStopMarkerRegistry.Style.fromId(packetByteBuf.readString());
                final int markerRouteTypeCount = Math.min(64, packetByteBuf.readVarInt());
                final java.util.Set<String> markerRouteTypes = new java.util.TreeSet<>();
                for (int j = 0; j < markerRouteTypeCount; j++) {
                    markerRouteTypes.add(packetByteBuf.readString());
                }
                final double markerCarLength = packetByteBuf.readDouble();
                final CarStopMarkerRegistry.Rule rule = CarStopMarkerRegistry.Rule.parse(ruleText, new String[1]);
                if (rule != null) {
                    carStopMarkers.add(new CarStopMarkerRegistry.Marker(dimension, x, y, z, rule, platformId, fraction, fromX, fromY, fromZ, style, markerRouteTypes, markerCarLength));
                }
            }
        }
        final List<CarStopMarkerRegistry.Marker> finalCarStopMarkers = carStopMarkers;

        // The clock of each depot's service hours, when not the depot's own (appended in 1.6.1, after the car stop markers).
        if (packetByteBuf.readableBytes() > 0) {
            final int clockCount = Math.min(MAX_ENTRIES, packetByteBuf.readVarInt());
            for (int i = 0; i < clockCount; i++) {
                final long depotId = packetByteBuf.readLong();
                final int clock = packetByteBuf.readByte();
                final DepotRecallRegistry.Settings settings = depotRecalls.get(depotId);
                if (settings != null) {
                    depotRecalls.put(depotId, settings.withClock(clock));
                }
            }
        }

        final Boolean finalAlternativePlatformsServerEnabled = alternativePlatformsServerEnabled;
        final Map<Long, String> finalStationCodes = stationCodes;
        final Map<Long, List<RouteWaypointRegistry.Waypoint>> finalRouteWaypoints = routeWaypoints;
        final Map<Long, String> finalStopPositions = stopPositions;
        final boolean finalHasDashboardInfo = hasDashboardInfo;
        final boolean finalDashboardRunning = dashboardRunning;
        final int finalDashboardPort = dashboardPort;
        final String finalDashboardPublicUrl = dashboardPublicUrl;
        return () -> {
            RouteTypeOverrideConfig.applySyncedSnapshot(routeTypes, alternativePlatformsEnabled);
            AlternativePlatformRegistry.applySyncedSnapshot(alternatives);
            AlternativePlatformRegistry.setServerEnabled(finalAlternativePlatformsServerEnabled);
            DepotCancellationRegistry.applySyncedSnapshot(cancellations);
            CronTimetableRegistry.applySyncedSnapshot(cronTimetables);
            RouteTimetableRegistry.applySyncedSnapshot(routeTimetables);
            DepotRecallRegistry.applySyncedSnapshot(depotRecalls);
            if (finalStationCodes != null) {
                StationCodeRegistry.applySyncedSnapshot(finalStationCodes);
                RouteWaypointRegistry.applySyncedSnapshot(finalRouteWaypoints);
                PlatformStopPositionRegistry.applySyncedSnapshot(finalStopPositions);
            }
            if (finalHasDashboardInfo) {
                DashboardClientInfo.set(finalDashboardRunning, finalDashboardPort, finalDashboardPublicUrl);
            }
            if (finalCarStopMarkers != null) {
                CarStopMarkerRegistry.applySyncedSnapshot(finalCarStopMarkers);
            }
        };
    }

    public static void writeWaypoints(PacketByteBuf packetByteBuf, List<RouteWaypointRegistry.Waypoint> waypoints) {
        packetByteBuf.writeVarInt(waypoints.size());
        for (final RouteWaypointRegistry.Waypoint waypoint : waypoints) {
            packetByteBuf.writeVarInt(waypoint.afterIndex);
            packetByteBuf.writeLong(waypoint.fromPlatformId);
            packetByteBuf.writeLong(waypoint.position.getX());
            packetByteBuf.writeLong(waypoint.position.getY());
            packetByteBuf.writeLong(waypoint.position.getZ());
        }
    }

    public static List<RouteWaypointRegistry.Waypoint> readWaypoints(PacketByteBuf packetByteBuf) {
        final int count = Math.min(RouteWaypointRegistry.MAX_WAYPOINTS_PER_ROUTE + 1, packetByteBuf.readVarInt());
        final List<RouteWaypointRegistry.Waypoint> waypoints = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            final int afterIndex = packetByteBuf.readVarInt();
            final long fromPlatformId = packetByteBuf.readLong();
            final long x = packetByteBuf.readLong();
            final long y = packetByteBuf.readLong();
            final long z = packetByteBuf.readLong();
            waypoints.add(new RouteWaypointRegistry.Waypoint(afterIndex, fromPlatformId, new Position(x, y, z)));
        }
        return waypoints;
    }

    private static PacketByteBuf writeSnapshot() {
        final PacketByteBuf packetByteBuf = PacketByteBufs.create();

        final Map<String, String> routeTypes = RouteTypeOverrideConfig.getRouteTypesSnapshot();
        packetByteBuf.writeVarInt(routeTypes.size());
        routeTypes.forEach((routeId, routeType) -> {
            packetByteBuf.writeString(routeId);
            packetByteBuf.writeString(routeType);
        });

        final Map<String, Boolean> alternativePlatformsEnabled = RouteTypeOverrideConfig.getAlternativePlatformsEnabledSnapshot();
        packetByteBuf.writeVarInt(alternativePlatformsEnabled.size());
        alternativePlatformsEnabled.forEach((routeId, enabled) -> {
            packetByteBuf.writeString(routeId);
            packetByteBuf.writeBoolean(enabled);
        });

        final Map<String, List<Long>> alternatives = AlternativePlatformRegistry.getSnapshot();
        packetByteBuf.writeVarInt(alternatives.size());
        alternatives.forEach((key, platformIds) -> {
            packetByteBuf.writeString(key);
            packetByteBuf.writeVarInt(platformIds.size());
            platformIds.forEach(packetByteBuf::writeLong);
        });

        final Map<Long, DepotCancellationRegistry.Settings> cancellations = DepotCancellationRegistry.getSnapshot();
        packetByteBuf.writeVarInt(cancellations.size());
        cancellations.forEach((depotId, settings) -> {
            packetByteBuf.writeLong(depotId);
            packetByteBuf.writeBoolean(settings.enabled);
            packetByteBuf.writeVarInt(settings.thresholdMinutes);
        });

        final Map<Long, CronTimetableRegistry.Entry> cronTimetables = CronTimetableRegistry.getSnapshot();
        packetByteBuf.writeVarInt(cronTimetables.size());
        cronTimetables.forEach((depotId, entry) -> {
            packetByteBuf.writeLong(depotId);
            packetByteBuf.writeString(entry.expression);
            packetByteBuf.writeString(entry.zoneId);
            packetByteBuf.writeBoolean(entry.enabled);
        });

        packetByteBuf.writeBoolean(AlternativePlatformRegistry.isEnabled());

        final Map<Long, RouteTimetableRegistry.Entry> routeTimetables = RouteTimetableRegistry.getSnapshot();
        packetByteBuf.writeVarInt(routeTimetables.size());
        routeTimetables.forEach((routeId, entry) -> {
            packetByteBuf.writeLong(routeId);
            packetByteBuf.writeVarLong(entry.minimumDwellMillis);
            packetByteBuf.writeVarInt(entry.headcodeClass);
            packetByteBuf.writeVarInt(entry.offsets.length);
            for (int i = 0; i < entry.offsets.length; i++) {
                packetByteBuf.writeLong(entry.platformIds[i]);
                packetByteBuf.writeLong(entry.offsets[i]);
            }
        });

        final Map<Long, DepotRecallRegistry.Settings> depotRecalls = DepotRecallRegistry.getSnapshot();
        packetByteBuf.writeVarInt(depotRecalls.size());
        depotRecalls.forEach((depotId, settings) -> {
            packetByteBuf.writeLong(depotId);
            writeServiceHours(packetByteBuf, settings);
        });

        final Map<Long, String> stationCodes = StationCodeRegistry.getSnapshot();
        packetByteBuf.writeVarInt(stationCodes.size());
        stationCodes.forEach((stationId, code) -> {
            packetByteBuf.writeLong(stationId);
            packetByteBuf.writeString(code);
        });

        final Map<Long, List<RouteWaypointRegistry.Waypoint>> routeWaypoints = RouteWaypointRegistry.getSnapshot();
        packetByteBuf.writeVarInt(routeWaypoints.size());
        routeWaypoints.forEach((routeId, waypoints) -> {
            packetByteBuf.writeLong(routeId);
            writeWaypoints(packetByteBuf, waypoints);
        });

        final Map<Long, String> stopPositions = PlatformStopPositionRegistry.getSnapshot();
        packetByteBuf.writeVarInt(stopPositions.size());
        stopPositions.forEach((platformId, stopPosition) -> {
            packetByteBuf.writeLong(platformId);
            packetByteBuf.writeString(stopPosition);
        });

        packetByteBuf.writeBoolean(MagicDashboardServer.isRunning());
        packetByteBuf.writeVarInt(MagicDashboardServer.PORT);
        packetByteBuf.writeString(MagicDashboardServer.getPublicUrl());

        final List<CarStopMarkerRegistry.Marker> carStopMarkers = CarStopMarkerRegistry.getSnapshot();
        packetByteBuf.writeVarInt(carStopMarkers.size());
        for (final CarStopMarkerRegistry.Marker marker : carStopMarkers) {
            packetByteBuf.writeString(marker.dimension);
            packetByteBuf.writeLong(marker.x);
            packetByteBuf.writeLong(marker.y);
            packetByteBuf.writeLong(marker.z);
            packetByteBuf.writeString(marker.rule.toString());
            packetByteBuf.writeLong(marker.platformId);
            packetByteBuf.writeDouble(marker.fraction);
            packetByteBuf.writeLong(marker.fromX);
            packetByteBuf.writeLong(marker.fromY);
            packetByteBuf.writeLong(marker.fromZ);
            packetByteBuf.writeString(marker.style.id);
            packetByteBuf.writeVarInt(marker.routeTypes.size());
            marker.routeTypes.forEach(packetByteBuf::writeString);
            packetByteBuf.writeDouble(marker.carLength);
        }

        final Map<Long, Integer> serviceHourClocks = new HashMap<>();
        depotRecalls.forEach((depotId, settings) -> {
            if (settings.clock != DepotRecallRegistry.Settings.CLOCK_DEPOT) {
                serviceHourClocks.put(depotId, settings.clock);
            }
        });
        packetByteBuf.writeVarInt(serviceHourClocks.size());
        serviceHourClocks.forEach((depotId, clock) -> {
            packetByteBuf.writeLong(depotId);
            packetByteBuf.writeByte(clock);
        });

        return packetByteBuf;
    }

    public static void writeServiceHours(PacketByteBuf packetByteBuf, DepotRecallRegistry.Settings settings) {
        packetByteBuf.writeVarInt(settings.starts.length);
        for (int i = 0; i < settings.starts.length; i++) {
            packetByteBuf.writeVarInt(settings.starts[i]);
            packetByteBuf.writeVarInt(settings.ends[i]);
        }
    }

    public static DepotRecallRegistry.Settings readServiceHours(PacketByteBuf packetByteBuf) {
        final int count = Math.min(DepotRecallRegistry.MAX_PERIODS, packetByteBuf.readVarInt());
        final int[] starts = new int[count];
        final int[] ends = new int[count];
        for (int i = 0; i < count; i++) {
            starts[i] = packetByteBuf.readVarInt();
            ends[i] = packetByteBuf.readVarInt();
        }
        return new DepotRecallRegistry.Settings(starts, ends);
    }
}
