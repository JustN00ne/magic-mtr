/*
 * Universal rails. Licence notices: THIRD_PARTY_NOTICES (in the jar).
 */
package org.justnoone.jme.universal;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import org.justnoone.jme.Jme;
import org.justnoone.jme.block.BlockAxleCounter;
import org.justnoone.jme.network.MagicNetworkingCompat;
import org.justnoone.jme.rail.universal.RailGeometryCore;
import org.justnoone.jme.rail.universal.RailPose;
import org.justnoone.jme.rail.universal.RailPoseHolder;
import org.justnoone.jme.rail.universal.RailRollProfile;
import org.justnoone.jme.rail.universal.UniversalRailMath;
import org.mtr.core.data.Position;
import org.mtr.core.data.Rail;
import org.mtr.core.data.TwoPositionsBase;
import org.mtr.core.simulation.Simulator;
import org.mtr.core.tool.Angle;
import org.mtr.mapping.holder.ServerWorld;
import org.mtr.mod.Init;
import org.mtr.mod.packet.PacketUpdateData;

/**
 * The universal node's screen: its settings (rebuilding its rails), and the tilt of one of its rails.
 */
public final class UniversalNodePackets {

    public static final org.mtr.mapping.holder.Identifier PACKET_ID = new org.mtr.mapping.holder.Identifier(Jme.MOD_ID, "universal_node");
    private static final int ACTION_SETTINGS = 0;
    private static final int ACTION_RAIL_TILT = 1;
    /**
     * The player must be this close to the node (or one end of the rail) to change it.
     */
    private static final double MAX_DISTANCE = 32;

    private UniversalNodePackets() {
    }

    public static void register() {
        MagicNetworkingCompat.registerServerReceiver(PACKET_ID, (server, player, buf) -> {
            final int action = buf.readByte();
            if (action == ACTION_SETTINGS) {
                final BlockPos pos = buf.readBlockPos();
                final double direction = buf.readDouble();
                final boolean bonded = buf.readBoolean();
                final double offsetX = buf.readDouble(), offsetY = buf.readDouble(), offsetZ = buf.readDouble();
                final double pitch = buf.readDouble(), roll = buf.readDouble();
                final boolean superelevation = buf.readBoolean();
                final double halfGauge = buf.readDouble();
                MagicNetworkingCompat.executeOnServer(server, () -> applySettings(player, pos, direction, bonded, offsetX, offsetY, offsetZ, pitch, roll, superelevation, halfGauge));
            } else if (action == ACTION_RAIL_TILT) {
                final BlockPos pos1 = buf.readBlockPos();
                final BlockPos pos2 = buf.readBlockPos();
                final boolean setTilt = buf.readBoolean();
                final double start = buf.readDouble(), middle = buf.readDouble(), end = buf.readDouble();
                final double halfGauge = buf.readDouble();
                MagicNetworkingCompat.executeOnServer(server, () -> applyRailTilt(player, pos1, pos2, setTilt, start, middle, end, halfGauge));
            }
        });
    }

    public static void sendSettings(BlockPos pos, double direction, boolean bonded, double offsetX, double offsetY, double offsetZ,
                                    double pitch, double roll, boolean superelevation, double halfGauge) {
        final PacketByteBuf buf = PacketByteBufs.create();
        buf.writeByte(ACTION_SETTINGS);
        buf.writeBlockPos(pos);
        buf.writeDouble(direction);
        buf.writeBoolean(bonded);
        buf.writeDouble(offsetX);
        buf.writeDouble(offsetY);
        buf.writeDouble(offsetZ);
        buf.writeDouble(pitch);
        buf.writeDouble(roll);
        buf.writeBoolean(superelevation);
        buf.writeDouble(halfGauge);
        MagicNetworkingCompat.sendToServer(PACKET_ID, buf);
    }

    /**
     * @param setTilt false to remove the rail's tilt (it then follows the nodes' roll again)
     */
    public static void sendRailTilt(BlockPos pos1, BlockPos pos2, boolean setTilt, double start, double middle, double end, double halfGauge) {
        final PacketByteBuf buf = PacketByteBufs.create();
        buf.writeByte(ACTION_RAIL_TILT);
        buf.writeBlockPos(pos1);
        buf.writeBlockPos(pos2);
        buf.writeBoolean(setTilt);
        buf.writeDouble(start);
        buf.writeDouble(middle);
        buf.writeDouble(end);
        buf.writeDouble(halfGauge);
        MagicNetworkingCompat.sendToServer(PACKET_ID, buf);
    }

    private static void applySettings(ServerPlayerEntity player, BlockPos pos, double direction, boolean bonded, double offsetX, double offsetY, double offsetZ,
                                      double pitch, double roll, boolean superelevation, double halfGauge) {
        if (!canReach(player, pos) || !(player.getEntityWorld() instanceof net.minecraft.server.world.ServerWorld)) {
            return;
        }
        final net.minecraft.server.world.ServerWorld world = (net.minecraft.server.world.ServerWorld) player.getEntityWorld();
        final BlockUniversalNode.BlockEntity node = BlockUniversalNode.at(world, pos);
        if (node == null) {
            return;
        }
        node.setNodeOffset(offsetX, offsetY, offsetZ);
        node.setNodeAngles(pitch, roll);
        node.setSuperelevation(superelevation);
        node.setHalfGauge(halfGauge);
        // A node with rails keeps its direction bound to them.
        if (bonded || node.isConnected()) {
            node.setDirectionBonded(direction);
        } else {
            node.setDirectionUnbound(direction);
        }
        if (node.isConnected()) {
            NodeConnector.refreshNodeRails(world, pos);
        }
    }

    private static void applyRailTilt(ServerPlayerEntity player, BlockPos pos1, BlockPos pos2, boolean setTilt, double start, double middle, double end, double halfGauge) {
        if (pos1.equals(pos2) || player.isSpectator() || !(player.getEntityWorld() instanceof net.minecraft.server.world.ServerWorld)) {
            return;
        }
        // Tilting a rail is for operators and builders in creative mode.
        if (!player.hasPermissionLevel(2) && !player.isCreative()) {
            return;
        }
        if (Math.min(horizontalDistance(player, pos1), horizontalDistance(player, pos2)) > MAX_DISTANCE) {
            return;
        }
        final double limit = RailPose.MAX_RAIL_TILT_DEGREES;
        if (setTilt && (!Double.isFinite(start) || !Double.isFinite(middle) || !Double.isFinite(end) || Math.abs(start) > limit || Math.abs(middle) > limit || Math.abs(end) > limit)) {
            return;
        }
        if (!Double.isFinite(halfGauge) || halfGauge < BlockUniversalNode.BlockEntity.MIN_HALF_GAUGE || halfGauge > BlockUniversalNode.BlockEntity.MAX_HALF_GAUGE) {
            return;
        }
        final net.minecraft.server.world.ServerWorld world = (net.minecraft.server.world.ServerWorld) player.getEntityWorld();
        final Simulator simulator = BlockAxleCounter.getSimulator(new org.mtr.mapping.holder.World(world));
        if (simulator == null) {
            return;
        }
        final String hexId = TwoPositionsBase.getHexId(Init.blockPosToPosition(new org.mtr.mapping.holder.BlockPos(pos1)), Init.blockPosToPosition(new org.mtr.mapping.holder.BlockPos(pos2)));
        simulator.run(() -> {
            final Rail rail = simulator.railIdMap.get(hexId);
            if (rail == null) {
                return;
            }
            final RailPose current = RailPoseHolder.peek(rail);
            final double middleFraction = setTilt ? middleBreakpointFraction(rail, current) : 0.5;
            final RailPose updated = setTilt
                    ? current.withRailTilt(start, middle, end, middleFraction, halfGauge)
                    : current.withRailTilt(null, null, null, middleFraction, halfGauge);
            RailPoseHolder.apply(rail, updated);
            world.getServer().execute(() -> PacketUpdateData.sendDirectlyToServerRail(new ServerWorld(world), rail));
        });
    }

    /**
     * Where the middle tilt value sits along the rail: where its two arcs meet.
     */
    private static double middleBreakpointFraction(Rail rail, RailPose current) {
        if (rail.railMath instanceof UniversalRailMath) {
            return UniversalRailMath.middleBreakpointFraction(rail.railMath);
        }
        final RailPoseHolder holder = (RailPoseHolder) (Object) rail;
        final Position position1 = holder.jme$railPosition1();
        final Position position2 = holder.jme$railPosition2();
        if (position1 == null || position2 == null) {
            return 0.5;
        }
        final boolean firstIsPosition1 = position1.compareTo(position2) <= 0;
        final Position firstPosition = firstIsPosition1 ? position1 : position2;
        final Position secondPosition = firstIsPosition1 ? position2 : position1;
        final Angle firstAngle = firstIsPosition1 ? holder.jme$railAngle1() : holder.jme$railAngle2();
        final Angle secondAngle = firstIsPosition1 ? holder.jme$railAngle2() : holder.jme$railAngle1();
        if (firstAngle == null || secondAngle == null) {
            return 0.5;
        }
        final double[] anchor1 = {
                firstPosition.getX() + (firstIsPosition1 ? current.offsetX1 : current.offsetX2),
                firstPosition.getY() + (firstIsPosition1 ? current.offsetY1 : current.offsetY2),
                firstPosition.getZ() + (firstIsPosition1 ? current.offsetZ1 : current.offsetZ2)
        };
        final double[] anchor2 = {
                secondPosition.getX() + (firstIsPosition1 ? current.offsetX2 : current.offsetX1),
                secondPosition.getY() + (firstIsPosition1 ? current.offsetY2 : current.offsetY1),
                secondPosition.getZ() + (firstIsPosition1 ? current.offsetZ2 : current.offsetZ1)
        };
        final RailGeometryCore core = new RailGeometryCore(anchor1, anchor2, firstAngle.angleRadians, secondAngle.angleRadians,
                UniversalRailMath.shapeMode(holder.jme$railShape()), holder.jme$railVerticalRadius(), 0, 0, RailRollProfile.NONE, current.halfGauge);
        return UniversalRailMath.middleBreakpointFraction(core, firstIsPosition1);
    }

    private static boolean canReach(ServerPlayerEntity player, BlockPos pos) {
        final net.minecraft.world.World world = player.getEntityWorld();
        return !player.isSpectator() && player.getBlockPos().getSquaredDistance(pos) <= MAX_DISTANCE * MAX_DISTANCE && world.isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4);
    }

    private static double horizontalDistance(ServerPlayerEntity player, BlockPos pos) {
        final double dx = pos.getX() + 0.5 - player.getX();
        final double dz = pos.getZ() + 0.5 - player.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }
}
