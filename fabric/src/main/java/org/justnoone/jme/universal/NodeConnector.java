/*
 * Universal rails. Licence notices: THIRD_PARTY_NOTICES (in the jar).
 */
package org.justnoone.jme.universal;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.justnoone.jme.block.BlockAxleCounter;
import org.justnoone.jme.rail.universal.FreeAngle;
import org.justnoone.jme.rail.universal.RailPose;
import org.justnoone.jme.rail.universal.RailPoseHolder;
import org.justnoone.jme.rail.universal.RailTiltCarry;
import org.justnoone.jme.rail.universal.UniversalRails;
import org.mtr.core.data.Position;
import org.mtr.core.data.Rail;
import org.mtr.core.data.TransportMode;
import org.mtr.core.simulation.Simulator;
import org.mtr.core.tool.Angle;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.mapping.holder.ServerWorld;
import org.mtr.mod.Init;
import org.mtr.mod.block.BlockNode;
import org.mtr.mod.data.RailType;
import org.mtr.mod.packet.PacketUpdateData;
import org.mtr.mod.packet.PacketUpdateLastRailStyles;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Connects rails to universal nodes: the angles a rail leaves its nodes with, its pose (offsets, pitch, roll) from the
 * nodes' settings, and rebuilding a node's rails when the node is changed.
 */
public final class NodeConnector {

    private static final Logger LOGGER = LogManager.getLogger("MAGIC");

    private NodeConnector() {
    }

    public static double straightAngle(net.minecraft.util.math.BlockPos a, double[] offsetA, net.minecraft.util.math.BlockPos b, double[] offsetB) {
        final double dx = b.getX() + offsetB[0] - (a.getX() + offsetA[0]);
        final double dz = b.getZ() + offsetB[2] - (a.getZ() + offsetA[2]);
        return normalizeDegrees(Math.toDegrees(Math.atan2(dz, dx)));
    }

    /**
     * The direction at {@code free} of the widest arc that leaves {@code fixed} in {@code fixedAngle} and reaches
     * {@code free}.
     */
    public static double maxRadiusTangentAngle(net.minecraft.util.math.BlockPos fixed, double[] offsetFixed, double fixedAngle, net.minecraft.util.math.BlockPos free, double[] offsetFree) {
        final double fx = fixed.getX() + offsetFixed[0];
        final double fz = fixed.getZ() + offsetFixed[2];
        final double px = free.getX() + offsetFree[0];
        final double pz = free.getZ() + offsetFree[2];
        final double rad = Math.toRadians(fixedAngle);
        final double dirX = Math.cos(rad);
        final double dirZ = Math.sin(rad);
        final double nX = -dirZ;
        final double dX = px - fx;
        final double dZ = pz - fz;
        final double nDotD = nX * dX + dirX * dZ;
        if (Math.abs(nDotD) < 1.0E-6) {
            return straightAngle(fixed, offsetFixed, free, offsetFree);
        }
        final double t = (dX * dX + dZ * dZ) / (2.0 * nDotD);
        final double cx = fx + t * nX;
        final double cz = fz + t * dirX;
        final double rX = px - cx;
        final double rZ = pz - cz;
        double tangX = -rZ;
        double tangZ = rX;
        final double fixRadX = fx - cx;
        final double fixRadZ = fz - cz;
        final double fixTangX = -fixRadZ;
        final double dot = fixTangX * dirX + fixRadX * dirZ;
        if (dot >= 0.0) {
            tangX = -tangX;
            tangZ = -rX;
        }
        return normalizeDegrees(Math.toDegrees(Math.atan2(tangZ, tangX)));
    }

    public static double[] readNodeOffset(net.minecraft.world.BlockView world, net.minecraft.util.math.BlockPos pos) {
        final BlockUniversalNode.BlockEntity node = BlockUniversalNode.at(world, pos);
        return node == null ? new double[]{0, 0, 0} : new double[]{node.getOffsetX(), node.getOffsetY(), node.getOffsetZ()};
    }

    public static double straightPitchDegrees(net.minecraft.world.BlockView world, net.minecraft.util.math.BlockPos posStart, net.minecraft.util.math.BlockPos posEnd) {
        final double[] startOffset = readNodeOffset(world, posStart);
        final double[] endOffset = readNodeOffset(world, posEnd);
        final double dx = posEnd.getX() + endOffset[0] - (posStart.getX() + startOffset[0]);
        final double dz = posEnd.getZ() + endOffset[2] - (posStart.getZ() + startOffset[2]);
        final double dy = posEnd.getY() + endOffset[1] - (posStart.getY() + startOffset[1]);
        final double horizontal = Math.hypot(dx, dz);
        return horizontal > 1.0E-9 && Double.isFinite(dy) && Double.isFinite(horizontal)
                ? BlockUniversalNode.BlockEntity.clampPitch(Math.toDegrees(Math.atan2(dy, horizontal)))
                : 0;
    }

    public static double getNodePitchDegrees(net.minecraft.world.BlockView world, net.minecraft.util.math.BlockPos pos) {
        final BlockUniversalNode.BlockEntity node = BlockUniversalNode.at(world, pos);
        return node == null ? 0 : node.getPitchDegrees();
    }

    public static void setNodePitchDegrees(net.minecraft.world.BlockView world, net.minecraft.util.math.BlockPos pos, double pitchDegrees) {
        final BlockUniversalNode.BlockEntity node = BlockUniversalNode.at(world, pos);
        if (node != null) {
            node.setNodeAngles(pitchDegrees, node.getRollDegrees());
        }
    }

    private static double rollContribution(BlockUniversalNode.BlockEntity node) {
        return node.isSuperelevationEnabled() ? node.getRollDegrees() : 0;
    }

    /**
     * Whether the node's own frame points along the rail (+1) or against it (-1).
     */
    private static double frameSign(double dx, double dz, BlockUniversalNode.BlockEntity node) {
        final double length = Math.hypot(dx, dz);
        if (node == null || length < 1.0E-9) {
            return 1;
        }
        final double nodeRadians = Math.toRadians(node.getDirectionDegrees());
        final double dot = dx / length * Math.cos(nodeRadians) + dz / length * Math.sin(nodeRadians);
        // A node across the rail cannot tell; it is taken as pointing along it.
        return Math.abs(dot) < 0.001 ? 1 : Math.signum(dot);
    }

    private static double pitchFrameAngle(double dx, double dz, BlockUniversalNode.BlockEntity node, double parameterSign) {
        final double pitch = node.getPitchDegrees();
        final double length = Math.hypot(dx, dz);
        if (pitch == 0 || length < 1.0E-9) {
            return 0;
        }
        final double nodeRadians = Math.toRadians(node.getDirectionDegrees());
        final double dot = dx / length * Math.cos(nodeRadians) + dz / length * Math.sin(nodeRadians);
        final double k = parameterSign * dot;
        if (Math.abs(k) >= 0.999999999999) {
            return k > 0 ? pitch : -pitch + 0.0;
        }
        return Math.toDegrees(Math.atan(Math.tan(Math.toRadians(pitch)) * k));
    }

    private static double parameterSign(net.minecraft.util.math.BlockPos pos1, net.minecraft.util.math.BlockPos pos2) {
        return compareXyz(pos1, pos2) <= 0 ? 1 : -1;
    }

    private static int compareXyz(net.minecraft.util.math.BlockPos a, net.minecraft.util.math.BlockPos b) {
        if (a.getX() != b.getX()) {
            return Integer.compare(a.getX(), b.getX());
        }
        return a.getY() != b.getY() ? Integer.compare(a.getY(), b.getY()) : Integer.compare(a.getZ(), b.getZ());
    }

    /**
     * The pose of a rail between two positions from the nodes there (a normal MTR node contributes nothing).
     */
    public static RailPose readRailPose(net.minecraft.world.BlockView world, net.minecraft.util.math.BlockPos pos1, net.minecraft.util.math.BlockPos pos2) {
        final BlockUniversalNode.BlockEntity node1 = BlockUniversalNode.at(world, pos1);
        final BlockUniversalNode.BlockEntity node2 = BlockUniversalNode.at(world, pos2);
        final double[] offset1 = node1 == null ? new double[]{0, 0, 0} : new double[]{node1.getOffsetX(), node1.getOffsetY(), node1.getOffsetZ()};
        final double[] offset2 = node2 == null ? new double[]{0, 0, 0} : new double[]{node2.getOffsetX(), node2.getOffsetY(), node2.getOffsetZ()};
        final double frameDx = pos2.getX() + offset2[0] - (pos1.getX() + offset1[0]);
        final double frameDz = pos2.getZ() + offset2[2] - (pos1.getZ() + offset1[2]);
        final double contribution1 = node1 == null ? 0 : frameSign(frameDx, frameDz, node1) * rollContribution(node1) + 0.0;
        final double contribution2 = node2 == null ? 0 : frameSign(frameDx, frameDz, node2) * rollContribution(node2) + 0.0;
        final double halfGauge;
        if (contribution1 != 0 && contribution2 == 0) {
            halfGauge = node1.getHalfGauge();
        } else if (contribution2 != 0 && contribution1 == 0) {
            halfGauge = node2.getHalfGauge();
        } else if (contribution1 != 0) {
            halfGauge = Math.abs(contribution1) >= Math.abs(contribution2) ? node1.getHalfGauge() : node2.getHalfGauge();
        } else {
            halfGauge = RailPose.DEFAULT_HALF_GAUGE;
        }
        final double parameterSign = parameterSign(pos1, pos2);
        return new RailPose(
                offset1[0], offset1[1], offset1[2],
                offset2[0], offset2[1], offset2[2],
                halfGauge,
                node1 == null ? 0 : pitchFrameAngle(frameDx, frameDz, node1, parameterSign) + 0.0,
                node2 == null ? 0 : pitchFrameAngle(frameDx, frameDz, node2, parameterSign) + 0.0,
                contribution1,
                contribution2
        );
    }

    public static void markConnected(net.minecraft.world.World world, net.minecraft.util.math.BlockPos pos) {
        final BlockUniversalNode.BlockEntity node = BlockUniversalNode.at(world, pos);
        if (node != null) {
            node.setConnected(true);
            return;
        }
        final net.minecraft.block.BlockState state = world.getBlockState(pos);
        if (state.getBlock() instanceof BlockNode) {
            world.setBlockState(pos, state.with(BlockNode.IS_CONNECTED.data, true), 3);
        }
    }

    public static double normalizeDegrees(double degrees) {
        degrees %= 360;
        return degrees < 0 ? degrees + 360 : degrees;
    }

    /**
     * The direction of the node at a position: a universal node's own, or the facing of an MTR node.
     */
    public static double getDirectionDegrees(net.minecraft.world.BlockView world, net.minecraft.util.math.BlockPos pos) {
        final BlockUniversalNode.BlockEntity node = BlockUniversalNode.at(world, pos);
        return node == null ? BlockNode.getAngle(new org.mtr.mapping.holder.BlockState(world.getBlockState(pos))) : node.getDirectionDegrees();
    }

    /**
     * Makes a rail between two node positions with the given directions (degrees) and sends it to the server's MTR data.
     *
     * @param connector the connector used, so a MAGIC universal connector's speed and style are applied; may be null
     * @return false if no rail can be made with these directions
     */
    public static boolean createAndSendRail(ServerWorld serverWorld, net.minecraft.util.math.BlockPos pos1, double angle1, net.minecraft.util.math.BlockPos pos2, double angle2,
                                            RailType railType, boolean isOneWay, @Nullable UUID playerId, @Nullable org.mtr.mapping.holder.ItemStack connector) {
        final net.minecraft.world.World world = (net.minecraft.world.World) serverWorld.data;
        final Position p1 = Init.blockPosToPosition(new org.mtr.mapping.holder.BlockPos(pos1));
        final Position p2 = Init.blockPosToPosition(new org.mtr.mapping.holder.BlockPos(pos2));
        final double[] offset1 = readNodeOffset(world, pos1);
        final double[] offset2 = readNodeOffset(world, pos2);
        final double angleDifference = Math.toDegrees(Math.atan2(p2.getZ() + offset2[2] - (p1.getZ() + offset1[2]), p2.getX() + offset2[0] - (p1.getX() + offset1[0])));
        final double degrees1 = normalizeDegrees(angle1 + (Angle.similarFacing((float) angleDifference, (float) angle1) ? 0 : 180));
        final double degrees2 = normalizeDegrees(angle2 + (Angle.similarFacing((float) angleDifference, (float) angle2) ? 180 : 0));
        final Rail rail = buildRail(p1, FreeAngle.fromDegrees(degrees1), p2, FreeAngle.fromDegrees(degrees2), new ObjectArrayList<>(), railType, isOneWay);
        if (rail == null || !rail.isValid()) {
            return false;
        }
        final RailPose pose = readRailPose(world, pos1, pos2);
        RailPoseHolder.apply(rail, pose);
        Rail styledRail = playerId == null
                ? Rail.copy(rail, ObjectArrayList.of("default"))
                : PacketUpdateLastRailStyles.SERVER_CACHE.getRailWithLastStyles(playerId, rail);
        if (styledRail == null) {
            styledRail = rail;
        }
        RailPoseHolder.apply(styledRail, pose);
        if (connector != null) {
            styledRail = UniversalRails.apply(styledRail, connector);
        }
        PacketUpdateData.sendDirectlyToServerRail(serverWorld, styledRail);
        return true;
    }

    @Nullable
    private static Rail buildRail(Position p1, Angle a1, Position p2, Angle a2, ObjectArrayList<String> styles, RailType railType, boolean isOneWay) {
        final Rail.Shape shape = railType.railShape;
        if (railType == RailType.PLATFORM) {
            return Rail.newPlatformRail(p1, a1, p2, a2, shape, 0, styles, TransportMode.TRAIN);
        } else if (railType == RailType.SIDING) {
            return Rail.newSidingRail(p1, a1, p2, a2, shape, 0, styles, TransportMode.TRAIN);
        } else if (railType == RailType.TURN_BACK) {
            return Rail.newTurnBackRail(p1, a1, p2, a2, shape, 0, styles, TransportMode.TRAIN);
        } else {
            return Rail.newRail(p1, a1, p2, a2, shape, 0, styles, isOneWay ? 0 : railType.speedLimit, railType.speedLimit,
                    false, false, railType.canAccelerate, railType == RailType.RUNWAY, railType.hasSignal, TransportMode.TRAIN);
        }
    }

    /**
     * Rebuilds every rail of a node after its settings changed (direction, offset, pitch, roll), keeping each rail's
     * speeds, type, shape, styles and tilt. The rails are read from the server's MTR data on its own thread; a rail that
     * cannot be made with the new settings is kept as it is.
     */
    public static void refreshNodeRails(net.minecraft.server.world.ServerWorld world, net.minecraft.util.math.BlockPos nodePos) {
        final Simulator simulator = BlockAxleCounter.getSimulator(new org.mtr.mapping.holder.World(world));
        if (simulator == null) {
            return;
        }
        final Position nodePosition = Init.blockPosToPosition(new org.mtr.mapping.holder.BlockPos(nodePos));
        simulator.run(() -> {
            final Map<Position, Rail> connections = simulator.positionsToRail.get(nodePosition);
            if (connections == null || connections.isEmpty()) {
                return;
            }
            final List<RailEntry> entries = new ArrayList<>();
            connections.forEach((otherPosition, rail) -> entries.add(RailEntry.of(rail, nodePosition, otherPosition)));
            world.getServer().execute(() -> {
                for (final RailEntry entry : entries) {
                    if (refreshNodeRail(world, nodePos, entry)) {
                        markConnected(world, nodePos);
                        markConnected(world, entry.otherPos);
                    } else {
                        LOGGER.warn("[MAGIC] Universal node {}: the rail to {} cannot be rebuilt with the new settings and was kept", nodePos.toShortString(), entry.otherPos.toShortString());
                    }
                }
            });
        });
    }

    private static boolean refreshNodeRail(net.minecraft.server.world.ServerWorld world, net.minecraft.util.math.BlockPos nodePos, RailEntry entry) {
        final Rail rebuilt = rebuildRail(world, nodePos, entry);
        if (rebuilt == null) {
            return false;
        }
        PacketUpdateData.sendDirectlyToServerRail(new ServerWorld(world), rebuilt);
        return true;
    }

    /**
     * The rail as saving the node would rebuild it with the settings the node has now (on a client: previewed ones);
     * nothing is changed or sent.
     *
     * @return null if the rail cannot be made with these settings
     */
    @Nullable
    public static Rail previewRail(net.minecraft.world.BlockView world, net.minecraft.util.math.BlockPos nodePos, Position otherPosition, Rail rail) {
        return rebuildRail(world, nodePos, RailEntry.of(rail, Init.blockPosToPosition(new org.mtr.mapping.holder.BlockPos(nodePos)), otherPosition));
    }

    @Nullable
    private static Rail rebuildRail(net.minecraft.world.BlockView world, net.minecraft.util.math.BlockPos nodePos, RailEntry entry) {
        final BlockUniversalNode.BlockEntity node = BlockUniversalNode.at(world, nodePos);
        if (node == null) {
            return null;
        }
        final double newDirection = node.getDirectionDegrees();
        final net.minecraft.util.math.BlockPos otherPos = entry.otherPos;
        final Position p1 = Init.blockPosToPosition(new org.mtr.mapping.holder.BlockPos(nodePos));
        final Position p2 = Init.blockPosToPosition(new org.mtr.mapping.holder.BlockPos(otherPos));
        final double[] nodeOffset = readNodeOffset(world, nodePos);
        final double[] otherOffset = readNodeOffset(world, otherPos);
        final double angleDifference = Math.toDegrees(Math.atan2(p2.getZ() + otherOffset[2] - (p1.getZ() + nodeOffset[2]), p2.getX() + otherOffset[0] - (p1.getX() + nodeOffset[0])));
        final double degrees1 = normalizeDegrees(newDirection + (Angle.similarFacing((float) angleDifference, (float) newDirection) ? 0 : 180));
        final double otherAngle = getDirectionDegrees(world, otherPos);
        final double degrees2 = normalizeDegrees(otherAngle + (Angle.similarFacing((float) angleDifference, (float) otherAngle) ? 180 : 0));
        RailPose pose = readRailPose(world, nodePos, otherPos);
        pose = entry.tilt.mergeInto(pose);
        final ObjectArrayList<String> styles = new ObjectArrayList<>(entry.styles);
        Rail candidate = buildRailForAngles(p1, p2, degrees1, degrees2, entry, styles);
        if (candidate == null && !BlockUniversalNode.isUniversalNode(world, otherPos)) {
            // The other end is an MTR node, which cannot turn: try the widest arc that reaches it.
            final double degraded = maxRadiusTangentAngle(nodePos, nodeOffset, newDirection, otherPos, otherOffset);
            final double degrees2b = normalizeDegrees(degraded + (Angle.similarFacing((float) angleDifference, (float) degraded) ? 180 : 0));
            candidate = buildRailForAngles(p1, p2, degrees1, degrees2b, entry, styles);
        }
        if (candidate == null) {
            return null;
        }
        RailPoseHolder.apply(candidate, pose);
        return candidate.isValid() ? candidate : null;
    }

    @Nullable
    private static Rail buildRailForAngles(Position p1, Position p2, double degrees1, double degrees2, RailEntry entry, ObjectArrayList<String> styles) {
        final Angle a1 = FreeAngle.fromDegrees(degrees1);
        final Angle a2 = FreeAngle.fromDegrees(degrees2);
        final Rail rail;
        if (entry.isPlatform) {
            rail = Rail.newPlatformRail(p1, a1, p2, a2, entry.shape, entry.verticalRadius, styles, TransportMode.TRAIN);
        } else if (entry.isSiding) {
            rail = Rail.newSidingRail(p1, a1, p2, a2, entry.shape, entry.verticalRadius, styles, TransportMode.TRAIN);
        } else if (entry.canTurnBack) {
            rail = Rail.newTurnBackRail(p1, a1, p2, a2, entry.shape, entry.verticalRadius, styles, TransportMode.TRAIN);
        } else {
            rail = Rail.newRail(p1, a1, p2, a2, entry.shape, entry.verticalRadius, styles, entry.speedAtNode, entry.speedAtOther,
                    false, false, entry.canAccelerate, entry.canConnectRemotely, !entry.canConnectRemotely, TransportMode.TRAIN);
        }
        return rail != null && rail.isValid() ? rail : null;
    }

    /**
     * A node's rail as read from the server's MTR data: what is kept when it is rebuilt.
     */
    private static final class RailEntry {

        private final net.minecraft.util.math.BlockPos otherPos;
        private final long speedAtNode;
        private final long speedAtOther;
        private final Rail.Shape shape;
        private final double verticalRadius;
        private final boolean isPlatform;
        private final boolean isSiding;
        private final boolean canTurnBack;
        private final boolean canAccelerate;
        private final boolean canConnectRemotely;
        private final List<String> styles;
        private final RailTiltCarry tilt;

        private RailEntry(Rail rail, Position nodePosition, Position otherPosition) {
            otherPos = new net.minecraft.util.math.BlockPos((int) otherPosition.getX(), (int) otherPosition.getY(), (int) otherPosition.getZ());
            speedAtNode = Math.round(rail.getSpeedLimitMetersPerMillisecond(nodePosition) * 3600);
            speedAtOther = Math.round(rail.getSpeedLimitMetersPerMillisecond(otherPosition) * 3600);
            shape = rail.railMath.getShape();
            verticalRadius = ((RailPoseHolder) (Object) rail).jme$railVerticalRadius();
            isPlatform = rail.isPlatform();
            isSiding = rail.isSiding();
            canTurnBack = rail.canTurnBack();
            canAccelerate = rail.canAccelerate();
            canConnectRemotely = rail.canConnectRemotely();
            styles = new ArrayList<>(rail.getStyles());
            tilt = carryRailTilt(rail, nodePosition, otherPosition);
        }

        static RailEntry of(Rail rail, Position nodePosition, Position otherPosition) {
            return new RailEntry(rail, nodePosition, otherPosition);
        }

        private static RailTiltCarry carryRailTilt(Rail rail, Position nodePosition, Position otherPosition) {
            final RailPose pose = RailPoseHolder.peek(rail);
            if (!pose.hasRailTilt()) {
                return RailTiltCarry.NONE;
            }
            final Position oldFirst = ((RailPoseHolder) (Object) rail).jme$railPosition1();
            return RailTiltCarry.fromPose(pose, !samePosition(oldFirst, nodePosition) && samePosition(oldFirst, otherPosition));
        }

        private static boolean samePosition(Position left, Position right) {
            return left != null && right != null && left.getX() == right.getX() && left.getY() == right.getY() && left.getZ() == right.getZ();
        }
    }
}
