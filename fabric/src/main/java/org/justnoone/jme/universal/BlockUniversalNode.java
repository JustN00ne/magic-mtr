/*
 * Universal rails. Licence notices: THIRD_PARTY_NOTICES (in the jar).
 */
package org.justnoone.jme.universal;

import org.justnoone.jme.block.ModBlocks;
import org.mtr.mapping.holder.BlockPos;
import org.mtr.mapping.holder.BlockState;
import org.mtr.mapping.holder.BlockView;
import org.mtr.mapping.holder.CompoundTag;
import org.mtr.mapping.holder.ServerWorld;
import org.mtr.mapping.holder.ShapeContext;
import org.mtr.mapping.holder.VoxelShape;
import org.mtr.mapping.holder.World;
import org.mtr.mapping.mapper.BlockEntityExtension;
import org.mtr.mapping.mapper.BlockExtension;
import org.mtr.mapping.mapper.BlockHelper;
import org.mtr.mapping.mapper.BlockWithEntity;
import org.mtr.mod.Init;
import org.mtr.mod.packet.PacketDeleteData;

/**
 * The universal rail node: a rail node that can face any direction (not only MTR's 16), be moved up to 2 blocks off its
 * block and pitched or rolled, so rails can be laid at any angle, height and cant. Rails are connected to it with MTR's
 * rail connectors (or MAGIC's universal connector); right-click it with MTR's brush for its settings.
 * <p>
 * Its saved data (block entity keys) is the same as the older nodes', so one converted by
 * {@link BlockLegacyUniversalNode} keeps its direction, offset and pose.
 */
public class BlockUniversalNode extends BlockExtension implements BlockWithEntity {

    public BlockUniversalNode() {
        super(BlockHelper.createBlockSettings(true, true).nonOpaque());
    }

    @Override
    public BlockEntityExtension createBlockEntity(BlockPos pos, BlockState state) {
        return new BlockEntity(pos, state);
    }

    @Override
    public VoxelShape getOutlineShape2(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        final net.minecraft.block.entity.BlockEntity blockEntity = ((net.minecraft.world.BlockView) world.data).getBlockEntity(pos.data);
        if (blockEntity instanceof BlockEntity) {
            return new VoxelShape(((BlockEntity) blockEntity).getShape());
        }
        return new VoxelShape(net.minecraft.util.shape.VoxelShapes.fullCube());
    }

    @Override
    public VoxelShape getCollisionShape2(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return new VoxelShape(net.minecraft.util.shape.VoxelShapes.empty());
    }

    @Override
    public void onStateReplaced2(BlockState state, World world, BlockPos pos, BlockState newState, boolean moved) {
        // Removing the node removes its rails, like MTR's nodes. An older node converted into this one is not removed.
        if (!world.isClient() && !moved && !(newState.getBlock().data instanceof BlockUniversalNode) && !(newState.getBlock().data instanceof BlockLegacyUniversalNode)) {
            PacketDeleteData.sendDirectlyToServerRailNodePosition(new ServerWorld((net.minecraft.server.world.ServerWorld) world.data), Init.blockPosToPosition(pos));
        }
        super.onStateReplaced2(state, world, pos, newState, moved);
    }

    public static boolean isUniversalNode(net.minecraft.world.BlockView world, net.minecraft.util.math.BlockPos pos) {
        return world != null && pos != null && world.getBlockState(pos).getBlock() instanceof BlockUniversalNode;
    }

    public static BlockEntity at(net.minecraft.world.BlockView world, net.minecraft.util.math.BlockPos pos) {
        if (world == null || pos == null) {
            return null;
        }
        final net.minecraft.block.entity.BlockEntity blockEntity = world.getBlockEntity(pos);
        return blockEntity instanceof BlockEntity ? (BlockEntity) blockEntity : null;
    }

    public static class BlockEntity extends BlockEntityExtension {

        public static final double MAX_OFFSET = 2;
        public static final double MAX_PITCH_DEGREES = 60;
        public static final double MAX_ROLL_DEGREES = 45;
        public static final double MIN_HALF_GAUGE = 0.25;
        public static final double MAX_HALF_GAUGE = 2;
        public static final double DEFAULT_HALF_GAUGE = 0.7175;

        // The same keys as the older nodes, so they convert without losing anything.
        static final String KEY_DIRECTION = "direction";
        static final String KEY_CONNECTED = "connected";
        static final String KEY_DIRECTION_BONDED = "directionBonded";
        static final String KEY_OFFSET_X = "offsetX";
        static final String KEY_OFFSET_Y = "offsetY";
        static final String KEY_OFFSET_Z = "offsetZ";
        static final String KEY_PITCH = "pitchDeg";
        static final String KEY_ROLL = "rollDeg";
        static final String KEY_SUPERELEVATION = "superelevation";
        static final String KEY_HALF_GAUGE = "rollOffsetM";

        private double direction;
        private boolean connected;
        private boolean directionBonded;
        private double offsetX;
        private double offsetY;
        private double offsetZ;
        private double pitchDegrees;
        private double rollDegrees;
        private boolean superelevation = true;
        private double halfGauge = DEFAULT_HALF_GAUGE;

        public BlockEntity(BlockPos pos, BlockState state) {
            super(ModBlocks.UNIVERSAL_NODE_BLOCK_ENTITY.get(), pos, state);
        }

        @Override
        public void readCompoundTag(CompoundTag compoundTag) {
            super.readCompoundTag(compoundTag);
            readNode(compoundTag);
        }

        @Override
        public void writeCompoundTag(CompoundTag compoundTag) {
            super.writeCompoundTag(compoundTag);
            writeNode(compoundTag);
        }

        void readNode(CompoundTag tag) {
            direction = wrapDirectionDegrees(tag.getDouble(KEY_DIRECTION));
            connected = tag.getBoolean(KEY_CONNECTED);
            directionBonded = tag.getBoolean(KEY_DIRECTION_BONDED);
            offsetX = clampOffset(tag.getDouble(KEY_OFFSET_X));
            offsetY = clampOffset(tag.getDouble(KEY_OFFSET_Y));
            offsetZ = clampOffset(tag.getDouble(KEY_OFFSET_Z));
            pitchDegrees = clampPitch(tag.getDouble(KEY_PITCH));
            rollDegrees = clampRoll(tag.getDouble(KEY_ROLL));
            superelevation = !tag.data.contains(KEY_SUPERELEVATION) || tag.getBoolean(KEY_SUPERELEVATION);
            halfGauge = tag.data.contains(KEY_HALF_GAUGE) ? clampHalfGauge(tag.getDouble(KEY_HALF_GAUGE)) : DEFAULT_HALF_GAUGE;
        }

        void writeNode(CompoundTag tag) {
            tag.putDouble(KEY_DIRECTION, direction);
            tag.putBoolean(KEY_CONNECTED, connected);
            tag.putBoolean(KEY_DIRECTION_BONDED, directionBonded);
            tag.putDouble(KEY_OFFSET_X, offsetX);
            tag.putDouble(KEY_OFFSET_Y, offsetY);
            tag.putDouble(KEY_OFFSET_Z, offsetZ);
            tag.putDouble(KEY_PITCH, pitchDegrees);
            tag.putDouble(KEY_ROLL, rollDegrees);
            tag.putBoolean(KEY_SUPERELEVATION, superelevation);
            tag.putDouble(KEY_HALF_GAUGE, halfGauge);
        }

        /**
         * The node's settings now, for {@link #restore} when a preview of other settings ends.
         */
        public CompoundTag snapshot() {
            final CompoundTag tag = new CompoundTag();
            writeNode(tag);
            return tag;
        }

        public void restore(CompoundTag snapshot) {
            readNode(snapshot);
        }

        /**
         * Shows other settings on this client only: nothing is saved or sent.
         */
        public void preview(double direction, double offsetX, double offsetY, double offsetZ, double pitch, double roll, boolean superelevation, double halfGauge) {
            this.direction = wrapDirectionDegrees(direction);
            this.offsetX = clampOffset(offsetX);
            this.offsetY = clampOffset(offsetY);
            this.offsetZ = clampOffset(offsetZ);
            pitchDegrees = clampPitch(pitch);
            rollDegrees = clampRoll(roll);
            this.superelevation = superelevation;
            this.halfGauge = clampHalfGauge(halfGauge);
        }

        public double getDirectionDegrees() {
            return direction;
        }

        public boolean isConnected() {
            return connected;
        }

        public boolean isDirectionBonded() {
            return directionBonded;
        }

        public double getOffsetX() {
            return offsetX;
        }

        public double getOffsetY() {
            return offsetY;
        }

        public double getOffsetZ() {
            return offsetZ;
        }

        public boolean hasOffset() {
            return offsetX != 0 || offsetY != 0 || offsetZ != 0;
        }

        public double getPitchDegrees() {
            return pitchDegrees;
        }

        public double getRollDegrees() {
            return rollDegrees;
        }

        public boolean isSuperelevationEnabled() {
            return superelevation;
        }

        public double getHalfGauge() {
            return halfGauge;
        }

        public void setConnected(boolean connected) {
            if (this.connected != connected) {
                this.connected = connected;
                markDirty2();
            }
        }

        /**
         * Sets the direction and binds the node to it: rails then leave the node in that direction.
         */
        public void setDirectionBonded(double degrees) {
            direction = wrapDirectionDegrees(degrees);
            directionBonded = true;
            markDirty2();
        }

        /**
         * Sets the direction without binding: the next rail chooses the direction (straight towards its other end).
         */
        public void setDirectionUnbound(double degrees) {
            direction = wrapDirectionDegrees(degrees);
            directionBonded = false;
            markDirty2();
        }

        public void setNodeOffset(double x, double y, double z) {
            offsetX = clampOffset(x);
            offsetY = clampOffset(y);
            offsetZ = clampOffset(z);
            markDirty2();
        }

        public void setNodeAngles(double pitch, double roll) {
            pitchDegrees = clampPitch(pitch);
            rollDegrees = clampRoll(roll);
            markDirty2();
        }

        public void setSuperelevation(boolean enabled) {
            superelevation = enabled;
            markDirty2();
        }

        public void setHalfGauge(double metres) {
            halfGauge = clampHalfGauge(metres);
            markDirty2();
        }

        /**
         * A connected node is drawn flat, so the rails can be seen; the shape follows the node's offset inside the block.
         */
        net.minecraft.util.shape.VoxelShape getShape() {
            final net.minecraft.util.shape.VoxelShape base = connected
                    ? net.minecraft.util.shape.VoxelShapes.cuboid(0.1, 0, 0.1, 0.9, 0.0625, 0.9)
                    : net.minecraft.util.shape.VoxelShapes.fullCube();
            if (!hasOffset()) {
                return base;
            }
            final net.minecraft.util.math.Box bounds = base.getBoundingBox();
            final double dx = clampShift(offsetX, bounds.minX, bounds.maxX);
            final double dy = clampShift(offsetY, bounds.minY, bounds.maxY);
            final double dz = clampShift(offsetZ, bounds.minZ, bounds.maxZ);
            return dx == 0 && dy == 0 && dz == 0 ? base : base.offset(dx, dy, dz);
        }

        private static double clampShift(double requested, double min, double max) {
            return Math.max(-min, Math.min(1 - max, requested));
        }

        public static double wrapDirectionDegrees(double value) {
            if (Double.isNaN(value) || Double.isInfinite(value)) {
                return 0;
            }
            double degrees = value % 360;
            if (degrees < 0) {
                degrees += 360;
            }
            return degrees == 0 ? 0 : degrees;
        }

        public static double clampOffset(double value) {
            return Double.isNaN(value) ? 0 : Math.max(-MAX_OFFSET, Math.min(MAX_OFFSET, value));
        }

        public static double clampPitch(double value) {
            return clampAngle(value, MAX_PITCH_DEGREES);
        }

        public static double clampRoll(double value) {
            return clampAngle(value, MAX_ROLL_DEGREES);
        }

        public static double clampHalfGauge(double value) {
            if (Double.isNaN(value) || Double.isInfinite(value)) {
                return DEFAULT_HALF_GAUGE;
            }
            return Math.max(MIN_HALF_GAUGE, Math.min(MAX_HALF_GAUGE, value));
        }

        private static double clampAngle(double value, double limit) {
            if (Double.isNaN(value) || Double.isInfinite(value)) {
                return 0;
            }
            return Math.max(-limit, Math.min(limit, value));
        }
    }
}
