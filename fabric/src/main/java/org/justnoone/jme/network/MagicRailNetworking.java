package org.justnoone.jme.network;

import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import org.justnoone.jme.block.BlockTrainDetector;
import org.justnoone.jme.config.RouteTypeOverrideConfig;
import org.justnoone.jme.rail.AlternativePlatformRegistry;
import org.justnoone.jme.rail.BrushRailProfile;
import org.justnoone.jme.rail.CronTimetableRegistry;
import org.justnoone.jme.rail.DepotCancellationRegistry;
import org.justnoone.jme.rail.DepotRecallRegistry;
import org.justnoone.jme.rail.MagicRailConstants;
import org.justnoone.jme.rail.MagicRailRotationRegistry;
import org.justnoone.jme.rail.MagicRailTiltRegistry;

import org.justnoone.jme.rail.PlatformStopPositionRegistry;
import org.justnoone.jme.rail.RouteTimetableRegistry;
import org.justnoone.jme.rail.CarStopMarkerLinker;
import org.justnoone.jme.rail.CarStopMarkerRegistry;
import org.justnoone.jme.rail.RouteWaypointRegistry;
import org.justnoone.jme.rail.StationCodeRegistry;
import org.justnoone.jme.rail.VirtualPlatformRegistry;
import org.justnoone.jme.mixin.SidingVehiclesAccessor;
import org.justnoone.jme.mixin.VehicleExtraDataDoorInvoker;
import org.mtr.core.data.Route;
import org.mtr.core.data.Siding;
import org.mtr.core.data.Vehicle;
import org.mtr.core.simulation.Simulator;
import org.mtr.core.data.Rail;
import org.mtr.core.tool.Vector;
import org.mtr.mapping.holder.ItemStack;
import org.mtr.mod.Items;
import org.mtr.mod.item.ItemNodeModifierBase;
import org.mtr.mod.packet.PacketUpdateData;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

public final class MagicRailNetworking {

    private MagicRailNetworking() {
    }

    public static void registerServer() {
        MagicNetworkingCompat.registerServerReceiver(MagicRailConstants.SET_SPEED_PACKET_ID, (server, player, buf) -> {
            final int speedKmh = MagicRailConstants.clampToStep(buf.readVarInt());
            final Hand hand = decodeHand(buf.readVarInt());
            final String style = buf.readString();
            final Rail.Shape shape;
            try {
                shape = Rail.Shape.valueOf(buf.readString());
            } catch (Exception ignored) {
                return;
            }
            final int tiltStart = MagicRailConstants.clampTiltDegrees(buf.readVarInt());
            final int tiltMiddle = MagicRailConstants.clampTiltDegrees(buf.readVarInt());
            final int tiltEnd = MagicRailConstants.clampTiltDegrees(buf.readVarInt());
            double rotationStart = MagicRailConstants.DEFAULT_ROTATION_DEGREES;
            double rotationEnd = MagicRailConstants.DEFAULT_ROTATION_DEGREES;
            if (buf.readableBytes() >= 16) {
                rotationStart = buf.readDouble();
                rotationEnd = buf.readDouble();
            }
            final double finalRotationStart = rotationStart;
            final double finalRotationEnd = rotationEnd;

            MagicNetworkingCompat.executeOnServer(server, () -> applySettingsToHeldConnector(player, hand, speedKmh, style, shape, tiltStart, tiltMiddle, tiltEnd, finalRotationStart, finalRotationEnd));
        });

        MagicNetworkingCompat.registerServerReceiver(MagicRailConstants.SET_RAIL_TILT_PACKET_ID, (server, player, buf) -> {
            final String railId = buf.readString();
            final int tiltStart = MagicRailConstants.clampTiltDegrees(buf.readVarInt());
            final int tiltMiddle = MagicRailConstants.clampTiltDegrees(buf.readVarInt());
            final int tiltEnd = MagicRailConstants.clampTiltDegrees(buf.readVarInt());

            MagicNetworkingCompat.executeOnServer(server, () -> applyTiltToRail(railId, tiltStart, tiltMiddle, tiltEnd));
        });

        MagicNetworkingCompat.registerServerReceiver(MagicRailConstants.SET_RAIL_ROTATION_PACKET_ID, (server, player, buf) -> {
            final String railId = buf.readString();
            final double rotationStart = buf.readDouble();
            final double rotationEnd = buf.readDouble();

            MagicNetworkingCompat.executeOnServer(server, () -> applyRotationToRail(railId, rotationStart, rotationEnd));
        });

        MagicNetworkingCompat.registerServerReceiver(MagicRailConstants.SET_BRUSH_PROFILE_PACKET_ID, (server, player, buf) -> {
            final Hand hand = decodeHand(buf.readVarInt());
            final BrushRailProfile profile = readBrushProfile(buf);
            if (profile == null) {
                return;
            }

            MagicNetworkingCompat.executeOnServer(server, () -> applyBrushProfileToHeldBrush(player, hand, profile));
        });

        MagicNetworkingCompat.registerServerReceiver(MagicRailConstants.APPLY_BRUSH_PROFILE_PACKET_ID, (server, player, buf) -> {
            final Hand hand = decodeHand(buf.readVarInt());
            final long x1 = buf.readLong();
            final long y1 = buf.readLong();
            final long z1 = buf.readLong();
            final long x2 = buf.readLong();
            final long y2 = buf.readLong();
            final long z2 = buf.readLong();
            final BrushRailProfile profile = readBrushProfile(buf);
            if (profile == null) {
                return;
            }

            MagicNetworkingCompat.executeOnServer(server, () -> {
                applyBrushProfileToHeldBrush(player, hand, profile);
                applyBrushProfileToRail(player, x1, y1, z1, x2, y2, z2, profile);
            });
        });

        MagicNetworkingCompat.registerServerReceiver(MagicRailConstants.SET_ALTERNATIVE_PLATFORM_PACKET_ID, (server, player, buf) -> {
            final long routeId = buf.readLong();
            final long primaryPlatformId = buf.readLong();
            final long alternativePlatformId = buf.readLong();
            final boolean enabled = buf.readBoolean();
            if (!AlternativePlatformRegistry.isEnabled()) {
                return;
            }
            MagicNetworkingCompat.executeOnServer(server, () -> {
                AlternativePlatformRegistry.setAlternative(routeId, primaryPlatformId, alternativePlatformId, enabled);
                // Players on a remote server see the server's alternatives (ignored by the singleplayer client).
                MagicRouteStateSync.broadcast(server);
            });
        });

        MagicNetworkingCompat.registerServerReceiver(MagicRailConstants.SET_DEPOT_CANCELLATION_PACKET_ID, (server, player, buf) -> {
            final long depotId = buf.readLong();
            final boolean enabled = buf.readBoolean();
            final int thresholdMinutes = buf.readVarInt();
            if (buf.readableBytes() > 0) {
                buf.readString();
            }
            MagicNetworkingCompat.executeOnServer(server, () -> {
                DepotCancellationRegistry.set(depotId, new DepotCancellationRegistry.Settings(enabled, thresholdMinutes, DepotCancellationRegistry.Action.DESPAWN));
                MagicRouteStateSync.broadcast(server);
            });
        });

        MagicNetworkingCompat.registerServerReceiver(MagicRailConstants.SET_CRON_TIMETABLE_PACKET_ID, (server, player, buf) -> {
            final long depotId = buf.readLong();
            final boolean remove = buf.readBoolean();
            final String expression = buf.readString();
            final String zoneId = buf.readString();
            final boolean enabled = buf.readBoolean();
            final boolean realTime = buf.readBoolean();
            MagicNetworkingCompat.executeOnServer(server, () -> {
                final String error;
                if (remove) {
                    CronTimetableRegistry.remove(depotId);
                    error = null;
                } else {
                    error = CronTimetableRegistry.set(depotId, expression, zoneId, enabled);
                }

                if (error == null) {
                    // Rebuild the depot's departures right away, as MTR's own "Refresh" button does.
                    MagicSimulatorAccess.regenerateDepot(depotId, remove ? null : realTime);
                    sendFeedback(player, remove ? "§aCron timetable removed; the depot uses its MTR schedule again." : "§aCron timetable saved: " + expression.trim());
                } else {
                    sendFeedback(player, "§cCron timetable not saved: " + error);
                }
                MagicRouteStateSync.broadcast(server);
            });
        });

        MagicNetworkingCompat.registerServerReceiver(MagicRailConstants.SET_DEPOT_RECALL_PACKET_ID, (server, player, buf) -> {
            final long depotId = buf.readLong();
            final boolean remove = buf.readBoolean();
            final DepotRecallRegistry.Settings settings = MagicRouteStateSync.readServiceHours(buf);
            MagicNetworkingCompat.executeOnServer(server, () -> {
                final String error;
                if (remove) {
                    DepotRecallRegistry.remove(depotId);
                    error = null;
                } else {
                    error = DepotRecallRegistry.set(depotId, settings);
                }

                if (error == null) {
                    sendFeedback(player, remove
                            ? "§aService hours removed; trains loop all day."
                            : "§aService hours saved: " + settings.format() + ". Outside them trains finish their lap and return to the depot.");
                } else {
                    sendFeedback(player, "§cService hours not saved: " + error);
                }
                MagicRouteStateSync.broadcast(server);
            });
        });

        MagicNetworkingCompat.registerServerReceiver(MagicRailConstants.SET_ROUTE_TIMETABLE_PACKET_ID, (server, player, buf) -> {
            final long routeId = buf.readLong();
            final boolean remove = buf.readBoolean();
            final long minimumDwellMillis = buf.readVarLong();
            final int headcodeClass = buf.readVarInt();
            final int count = Math.min(1024, buf.readVarInt());
            final long[] platformIds = new long[count];
            final long[] offsets = new long[count];
            for (int i = 0; i < count; i++) {
                platformIds[i] = buf.readLong();
                offsets[i] = buf.readLong();
            }
            MagicNetworkingCompat.executeOnServer(server, () -> {
                final String error;
                if (remove) {
                    RouteTimetableRegistry.remove(routeId);
                    error = null;
                } else {
                    error = RouteTimetableRegistry.set(routeId, new RouteTimetableRegistry.Entry(minimumDwellMillis, headcodeClass, platformIds, offsets));
                }

                if (error == null) {
                    // The dwell times are worked out when a depot builds its timetable.
                    MagicSimulatorAccess.regenerateDepotsWithRoute(routeId);
                    sendFeedback(player, remove ? "\u00a7aRoute settings removed; the route uses its platforms' dwell times again." : "\u00a7aRoute settings saved; its depots were refreshed.");
                } else {
                    sendFeedback(player, "\u00a7cRoute settings not saved: " + error);
                }
                MagicRouteStateSync.broadcast(server);
            });
        });

        MagicNetworkingCompat.registerServerReceiver(MagicRailConstants.SET_TRAIN_DETECTOR_RANGE_PACKET_ID, (server, player, buf) -> {
            final BlockPos blockPos = buf.readBlockPos();
            final int nodeRange = buf.readVarInt();
            boolean useSecondsOffset = false;
            int secondsOffset = 0;
            if (buf.readableBytes() > 0) {
                useSecondsOffset = buf.readBoolean();
            }
            if (buf.readableBytes() > 0) {
                secondsOffset = buf.readVarInt();
            }
            final boolean finalUseSecondsOffset = useSecondsOffset;
            final int finalSecondsOffset = secondsOffset;
            MagicNetworkingCompat.executeOnServer(server, () -> applyTrainDetectorConfig(player, blockPos, nodeRange, finalUseSecondsOffset, finalSecondsOffset));
        });

        MagicNetworkingCompat.registerServerReceiver(MagicRailConstants.SET_ROUTE_TYPE_OVERRIDE_PACKET_ID, (server, player, buf) -> {
            final String routeId = buf.readString();
            final String routeType = buf.readString();
            MagicNetworkingCompat.executeOnServer(server, () -> {
                RouteTypeOverrideConfig.setRouteType(routeId, routeType);
                MagicRouteStateSync.broadcast(server);
            });
        });

        MagicNetworkingCompat.registerServerReceiver(MagicRailConstants.SET_PLATFORM_STOP_POSITION_PACKET_ID, (server, player, buf) -> {
            final long platformId = buf.readLong();
            final String value = buf.readString();
            MagicNetworkingCompat.executeOnServer(server, () -> {
                // "end" / "middle" / "start", or a number from 0 to 1: the stop line of the platform screen.
                double fraction = Double.NaN;
                try {
                    fraction = Double.parseDouble(value.trim());
                } catch (NumberFormatException ignored) {
                }
                if (Double.isFinite(fraction)) {
                    PlatformStopPositionRegistry.setCustom(platformId, fraction);
                } else {
                    PlatformStopPositionRegistry.set(platformId, PlatformStopPositionRegistry.StopPosition.fromString(value));
                }
                MagicRouteStateSync.broadcast(server);
            });
        });

        MagicNetworkingCompat.registerServerReceiver(MagicRailConstants.SET_STATION_CODE_PACKET_ID, (server, player, buf) -> {
            final long stationId = buf.readLong();
            final String code = buf.readString(64);
            MagicNetworkingCompat.executeOnServer(server, () -> {
                final String error = StationCodeRegistry.set(stationId, code);
                if (error != null) {
                    sendFeedback(player, "§cStation code not saved: " + error);
                }
                MagicRouteStateSync.broadcast(server);
            });
        });

        MagicNetworkingCompat.registerServerReceiver(MagicRailConstants.SET_ROUTE_WAYPOINTS_PACKET_ID, (server, player, buf) -> {
            final long routeId = buf.readLong();
            final List<RouteWaypointRegistry.Waypoint> waypoints = MagicRouteStateSync.readWaypoints(buf);
            MagicNetworkingCompat.executeOnServer(server, () -> {
                final List<RouteWaypointRegistry.Waypoint> previous = RouteWaypointRegistry.get(routeId);
                final String error = RouteWaypointRegistry.set(routeId, waypoints);
                if (error != null) {
                    sendFeedback(player, "§cRoute waypoints not saved: " + error);
                } else if (!previous.isEmpty() || !waypoints.isEmpty()) {
                    // The trains' paths go through the waypoints from the next time their depots are generated.
                    MagicSimulatorAccess.regenerateDepotsWithRoute(routeId);
                }
                MagicRouteStateSync.broadcast(server);
            });
        });

        // A car stop marker's rule ("4", "4-8", "S", or empty to clear it): link it to the closest platform and save it.
        // Dutch markers also send the route types they apply to and their reference car length (0: count cars).
        MagicNetworkingCompat.registerServerReceiver(MagicRailConstants.SET_CAR_STOP_MARKER_PACKET_ID, (server, player, buf) -> {
            final BlockPos pos = buf.readBlockPos();
            final String text = buf.readString(32);
            final java.util.Set<String> routeTypes = new java.util.TreeSet<>();
            double readCarLength = 0;
            if (buf.readableBytes() > 0) {
                final int routeTypeCount = Math.min(64, buf.readVarInt());
                for (int i = 0; i < routeTypeCount; i++) {
                    routeTypes.add(buf.readString(64));
                }
                readCarLength = buf.readDouble();
            }
            final double carLength = Double.isFinite(readCarLength) ? Math.max(0, Math.min(1000, readCarLength)) : 0;
            MagicNetworkingCompat.executeOnServer(server, () -> {
                final net.minecraft.world.World vanillaWorld = player.getEntityWorld();
                if (player.isSpectator() || player.getBlockPos().getSquaredDistance(pos) > 16 * 16 || !vanillaWorld.isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4)
                        || !(vanillaWorld.getBlockState(pos).getBlock() instanceof org.justnoone.jme.block.BlockCarStopMarker)) {
                    return;
                }
                final CarStopMarkerRegistry.Style style = ((org.justnoone.jme.block.BlockCarStopMarker) vanillaWorld.getBlockState(pos).getBlock()).style;
                final org.mtr.mapping.holder.World world = new org.mtr.mapping.holder.World(vanillaWorld);
                final String dimension = org.mtr.mod.Init.getWorldId(world);
                if (text.trim().isEmpty()) {
                    CarStopMarkerRegistry.remove(dimension, pos.getX(), pos.getY(), pos.getZ());
                    org.justnoone.jme.block.BlockCarStopMarkerGerman.setPlate(vanillaWorld, pos, false);
                    sendFeedback(player, "§eCar stop marker cleared; it no longer applies to any train.");
                    MagicRouteStateSync.broadcast(server);
                    return;
                }
                final String[] error = new String[1];
                final CarStopMarkerRegistry.Rule rule = CarStopMarkerRegistry.Rule.parse(text, error);
                if (rule == null) {
                    sendFeedback(player, "§cCar stop marker not saved: " + error[0]);
                    return;
                }
                final String styleError = style.checkRule(rule);
                if (styleError != null) {
                    sendFeedback(player, "§cCar stop marker not saved: " + styleError);
                    return;
                }
                final org.mtr.core.data.Data data = org.justnoone.jme.rail.WaypointNodeCreator.resolveSimulator(world);
                final CarStopMarkerRegistry.Marker linked = CarStopMarkerLinker.link(data, dimension, pos.getX(), pos.getY(), pos.getZ(), rule, style, error);
                final CarStopMarkerRegistry.Marker marker = linked == null || !style.isDutch() ? linked : linked.withOptions(routeTypes, carLength);
                if (marker != null && style.isDutch() && marker.routeTypes.isEmpty()) {
                    sendFeedback(player, "§cCar stop marker not saved: choose at least one route type");
                    return;
                }
                final String saveError = marker == null ? error[0] : CarStopMarkerRegistry.set(marker);
                if (saveError != null) {
                    sendFeedback(player, "§cCar stop marker not saved: " + saveError);
                } else {
                    // German boards: the plate under the H shows when the board is not for every train.
                    org.justnoone.jme.block.BlockCarStopMarkerGerman.setPlate(vanillaWorld, pos, !marker.rule.isS());
                    sendFeedback(player, "§aSaved " + marker.describe() + ", linked to " + CarStopMarkerLinker.describe(data, marker.platformId) + ".");
                }
                MagicRouteStateSync.broadcast(server);
            });
        });
    }

    private static void sendFeedback(ServerPlayerEntity player, String message) {
        if (player != null) {
            player.sendMessage(org.mtr.mapping.mapper.TextHelper.literal(message).data, false);
        }
    }

    private static void applySettingsToHeldConnector(ServerPlayerEntity player, Hand hand, int speedKmh, String style, Rail.Shape shape, int tiltStart, int tiltMiddle, int tiltEnd, double rotationStart, double rotationEnd) {
        final ItemStack stack = new ItemStack(player.getStackInHand(hand));
        if (!MagicRailConstants.isUniversalConnector(stack)) {
            return;
        }

        MagicRailConstants.setSpeedOnStack(stack, speedKmh);
        MagicRailConstants.setStyleOnStack(stack, style);
        MagicRailConstants.setShapeOnStack(stack, shape);
        MagicRailConstants.setStartTiltOnStack(stack, tiltStart);
        MagicRailConstants.setMiddleTiltOnStack(stack, tiltMiddle);
        MagicRailConstants.setEndTiltOnStack(stack, tiltEnd);
        MagicRailConstants.setStartRotationOnStack(stack, rotationStart);
        MagicRailConstants.setEndRotationOnStack(stack, rotationEnd);
        player.currentScreenHandler.sendContentUpdates();
    }

    private static void applyBrushProfileToHeldBrush(ServerPlayerEntity player, Hand hand, BrushRailProfile profile) {
        if (player == null || profile == null) {
            return;
        }

        final net.minecraft.item.ItemStack stackInHand = player.getStackInHand(hand);
        if (stackInHand == null || stackInHand.isEmpty() || stackInHand.getItem() != Items.BRUSH.get().data) {
            return;
        }

        BrushRailProfile.writeToStack(new ItemStack(stackInHand), profile);
        player.currentScreenHandler.sendContentUpdates();
    }

    private static void applyBrushProfileToRail(ServerPlayerEntity player, long x1, long y1, long z1, long x2, long y2, long z2, BrushRailProfile profile) {
        final net.minecraft.world.World playerWorld = jme$getPlayerWorld(player);
        if (player == null || playerWorld == null || profile == null) {
            return;
        }
        if (!(playerWorld instanceof net.minecraft.server.world.ServerWorld)) {
            return;
        }

        final org.mtr.mapping.holder.ServerPlayerEntity wrappedPlayer = new org.mtr.mapping.holder.ServerPlayerEntity(player);
        final org.mtr.mapping.holder.ServerWorld wrappedServerWorld = new org.mtr.mapping.holder.ServerWorld((net.minecraft.server.world.ServerWorld) playerWorld);
        final org.mtr.mapping.holder.World wrappedWorld = new org.mtr.mapping.holder.World(playerWorld);
        final org.mtr.mapping.holder.BlockPos startPos = new org.mtr.mapping.holder.BlockPos(clampToInt(x1), clampToInt(y1), clampToInt(z1));
        final org.mtr.mapping.holder.BlockPos endPos = new org.mtr.mapping.holder.BlockPos(clampToInt(x2), clampToInt(y2), clampToInt(z2));

        ItemNodeModifierBase.getRail(wrappedWorld, startPos, endPos, wrappedPlayer, rail -> {
            final Rail updatedRail = BrushRailProfile.applyToRail(rail, profile);
            if (updatedRail != null) {
                PacketUpdateData.sendDirectlyToServerRail(wrappedServerWorld, updatedRail);
            }
        });
    }

    private static void applyTiltToRail(String railId, int tiltStart, int tiltMiddle, int tiltEnd) {
        if (railId == null || railId.isEmpty()) {
            return;
        }
        MagicRailTiltRegistry.setTiltAbsolute(railId, tiltStart, tiltMiddle, tiltEnd);
    }

    private static void applyRotationToRail(String railId, double rotationStart, double rotationEnd) {
        if (railId == null || railId.isEmpty()) {
            return;
        }
        MagicRailRotationRegistry.setRotation(railId, rotationStart, rotationEnd);
    }

    private static void applyTrainDetectorConfig(ServerPlayerEntity player, BlockPos blockPos, int nodeRange, boolean useSecondsOffset, int secondsOffset) {
        final net.minecraft.world.World playerWorld = jme$getPlayerWorld(player);
        if (player == null || playerWorld == null || blockPos == null) {
            return;
        }

        final net.minecraft.block.entity.BlockEntity blockEntity = playerWorld.getBlockEntity(blockPos);
        if (blockEntity instanceof BlockTrainDetector.BlockEntity) {
            final BlockTrainDetector.BlockEntity detectorBlockEntity = (BlockTrainDetector.BlockEntity) blockEntity;
            detectorBlockEntity.setNodeRange(nodeRange);
            detectorBlockEntity.setUseSecondsOffset(useSecondsOffset);
            detectorBlockEntity.setSecondsOffset(secondsOffset);
        }
    }

    private static net.minecraft.world.World jme$getPlayerWorld(ServerPlayerEntity player) {
        if (player == null) {
            return null;
        }

        // Go through the MTR mapping holder instead of reflecting on "getServerWorld"/"getWorld": those names only
        // exist in dev (Yarn). Production jars use intermediary names, so the lookup returned null and every
        // world-dependent packet (train detector settings, brush apply) was silently dropped.
        try {
            final org.mtr.mapping.holder.World world = new org.mtr.mapping.holder.ServerPlayerEntity(player).getEntityWorld();
            return world == null ? null : world.data;
        } catch (Exception ignored) {
            return null;
        }
    }



    private static BrushRailProfile readBrushProfile(PacketByteBuf packetByteBuf) {
        final int speedKmh = MagicRailConstants.clampToStep(packetByteBuf.readVarInt());
        final String style = packetByteBuf.readString();
        final Rail.Shape shape;
        try {
            shape = Rail.Shape.valueOf(packetByteBuf.readString());
        } catch (Exception ignored) {
            return null;
        }
        final int tiltStart = MagicRailConstants.clampTiltDegrees(packetByteBuf.readVarInt());
        final int tiltMiddle = MagicRailConstants.clampTiltDegrees(packetByteBuf.readVarInt());
        final int tiltEnd = MagicRailConstants.clampTiltDegrees(packetByteBuf.readVarInt());
        double rotationStart = MagicRailConstants.DEFAULT_ROTATION_DEGREES;
        double rotationEnd = MagicRailConstants.DEFAULT_ROTATION_DEGREES;
        if (packetByteBuf.readableBytes() >= 16) {
            rotationStart = packetByteBuf.readDouble();
            rotationEnd = packetByteBuf.readDouble();
        }
        return new BrushRailProfile(speedKmh, style, shape, tiltStart, tiltMiddle, tiltEnd, rotationStart, rotationEnd);
    }

    private static Hand decodeHand(int handOrdinal) {
        final Hand[] values = Hand.values();
        if (handOrdinal < 0 || handOrdinal >= values.length) {
            return Hand.MAIN_HAND;
        }
        return values[handOrdinal];
    }

    private static int clampToInt(long value) {
        if (value > Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        if (value < Integer.MIN_VALUE) {
            return Integer.MIN_VALUE;
        }
        return (int) value;
    }
}
