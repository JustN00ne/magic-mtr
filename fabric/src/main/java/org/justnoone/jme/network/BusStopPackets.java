package org.justnoone.jme.network;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import org.justnoone.jme.Jme;
import org.justnoone.jme.block.BlockAxleCounter;
import org.justnoone.jme.config.RouteTypeOverrideConfig;
import org.justnoone.jme.util.BusStopLine;
import org.justnoone.jme.util.RouteTypeKeys;
import org.mtr.core.data.Platform;
import org.mtr.core.data.Route;
import org.mtr.core.data.RoutePlatformData;
import org.mtr.core.data.TransportMode;
import org.mtr.core.simulation.Simulator;
import org.mtr.mapping.holder.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * What a bus or tram stop sign shows for its platform. A client that sees a sign asks the server, because MTR only tells
 * clients the routes' names and stops, not their types, numbers or depots.
 */
public final class BusStopPackets {

    public static final Identifier PACKET_ID = new Identifier(Jme.MOD_ID, "bus_stop");
    private static final int MAX_LINES = 32;
    private static final int MAX_STOPS = 64;
    private static final int MAX_NAME = 128;

    private BusStopPackets() {
    }

    public static void register() {
        MagicNetworkingCompat.registerServerReceiver(PACKET_ID, (server, player, buf) -> {
            final long platformId = buf.readLong();
            MagicNetworkingCompat.executeOnServer(server, () -> answer(player, platformId));
        });
    }

    public static void request(long platformId) {
        final PacketByteBuf buf = PacketByteBufs.create();
        buf.writeLong(platformId);
        MagicNetworkingCompat.sendToServer(PACKET_ID, buf);
    }

    private static void answer(ServerPlayerEntity player, long platformId) {
        if (!(player.getEntityWorld() instanceof net.minecraft.server.world.ServerWorld)) {
            return;
        }
        final net.minecraft.server.world.ServerWorld world = (net.minecraft.server.world.ServerWorld) player.getEntityWorld();
        final Simulator simulator = BlockAxleCounter.getSimulator(new org.mtr.mapping.holder.World(world));
        if (simulator == null) {
            return;
        }
        simulator.run(() -> {
            final List<BusStopLine> lines = readLines(simulator.platformIdMap.get(platformId));
            world.getServer().execute(() -> {
                final PacketByteBuf buf = PacketByteBufs.create();
                buf.writeLong(platformId);
                write(buf, lines);
                MagicNetworkingCompat.sendToPlayer(player, PACKET_ID, buf);
            });
        });
    }

    /**
     * The bus and tram routes in service (run by a depot, not hidden) that go on from the platform.
     */
    private static List<BusStopLine> readLines(Platform platform) {
        final List<BusStopLine> lines = new ArrayList<>();
        if (platform == null || platform.getTransportMode() != TransportMode.TRAIN) {
            return lines;
        }
        for (final Route route : platform.routes) {
            final int kind = BusStopLine.kind(RouteTypeKeys.getEffectiveKey(route.getRouteType(), RouteTypeOverrideConfig.getRouteType(RouteTypeKeys.toRouteIdHex(route.getId()))));
            if (kind < 0 || route.getHidden() || route.depots.isEmpty()) {
                continue;
            }
            final List<String> stops = new ArrayList<>();
            boolean passed = false;
            for (final RoutePlatformData stop : route.getRoutePlatforms()) {
                if (stop.platform == null) {
                    continue;
                }
                if (passed) {
                    final String name = BusStopLine.first(stop.platform.getStationName());
                    if (!name.isEmpty() && (stops.isEmpty() || !stops.get(stops.size() - 1).equals(name))) {
                        stops.add(name);
                    }
                }
                passed |= stop.platform.getId() == platform.getId();
            }
            final boolean circular = route.getCircularState() != Route.CircularState.NONE;
            if (!stops.isEmpty() || circular) {
                lines.add(new BusStopLine(BusStopLine.number(route.getRouteNumber(), route.getName()), kind == 1, stops));
            }
        }
        return BusStopLine.merge(lines);
    }

    private static void write(PacketByteBuf buf, List<BusStopLine> lines) {
        final int count = Math.min(MAX_LINES, lines.size());
        buf.writeVarInt(count);
        for (final BusStopLine line : lines.subList(0, count)) {
            buf.writeString(cut(line.number), MAX_NAME);
            buf.writeBoolean(line.tram);
            final List<String> stops = BusStopLine.shown(line.stops, MAX_STOPS);
            buf.writeVarInt(stops.size());
            for (final String stop : stops) {
                buf.writeString(cut(stop), MAX_NAME);
            }
        }
    }

    public static List<BusStopLine> read(PacketByteBuf buf) {
        final List<BusStopLine> lines = new ArrayList<>();
        final int count = Math.min(MAX_LINES, buf.readVarInt());
        for (int i = 0; i < count; i++) {
            final String number = buf.readString(MAX_NAME);
            final boolean tram = buf.readBoolean();
            final List<String> stops = new ArrayList<>();
            final int stopCount = Math.min(MAX_STOPS, buf.readVarInt());
            for (int j = 0; j < stopCount; j++) {
                stops.add(buf.readString(MAX_NAME));
            }
            lines.add(new BusStopLine(number, tram, stops));
        }
        return lines;
    }

    /**
     * Packets count a name's length in bytes of UTF-8 too: at most 3 a letter.
     */
    private static String cut(String name) {
        return name.length() > MAX_NAME / 3 ? name.substring(0, MAX_NAME / 3) : name;
    }
}
