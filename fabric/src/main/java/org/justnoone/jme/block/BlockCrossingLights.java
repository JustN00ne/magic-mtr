package org.justnoone.jme.block;

import org.justnoone.jme.util.CrossingAngle;
import org.mtr.mapping.holder.BlockPos;
import org.mtr.mapping.holder.BlockState;
import org.mtr.mapping.holder.BlockView;
import org.mtr.mapping.holder.BooleanProperty;
import org.mtr.mapping.holder.CompoundTag;
import org.mtr.mapping.holder.Direction;
import org.mtr.mapping.holder.DirectionProperty;
import org.mtr.mapping.holder.IntegerProperty;
import org.mtr.mapping.holder.ItemPlacementContext;
import org.mtr.mapping.holder.Property;
import org.mtr.mapping.holder.World;
import org.mtr.mapping.mapper.BlockEntityExtension;
import org.mtr.mapping.mapper.BlockExtension;
import org.mtr.mapping.mapper.BlockHelper;
import org.mtr.mapping.mapper.BlockWithEntity;
import org.mtr.mapping.tool.HolderBase;

import java.util.List;

/**
 * The level crossing. Any level crossing can be the main one of a crossing: axle counters are linked to it with the
 * Crossing Linker, and the other level crossings and the crossing gates of the same crossing (eg the other side of the
 * road) are linked to it and switch with it, following its timeline. A level crossing also flashes and rings while it
 * receives a redstone signal. Right-click it with MTR's brush for its screen (components, timeline and its own lights).
 */
public class BlockCrossingLights extends BlockExtension implements BlockWithEntity {

    /**
     * Set while a train is in the crossing (from its own axle counters or from the main level crossing it is linked
     * to); the block then emits a redstone signal of 15 for gates, lamps, etc. Which lamp is lit is
     * {@link CrossingSignal#LAMP}.
     */
    public static final BooleanProperty POWERED = BooleanProperty.of("powered");
    public static final DirectionProperty FACING = new DirectionProperty(net.minecraft.state.property.DirectionProperty.of("facing", net.minecraft.util.math.Direction.NORTH, net.minecraft.util.math.Direction.EAST, net.minecraft.util.math.Direction.SOUTH, net.minecraft.util.math.Direction.WEST));
    private static final Property<Boolean> POWERED_PROPERTY = Property.cast(POWERED);
    // Vanilla enum: BlockState#with hands the value to Minecraft unwrapped (see BlockAxleCounter).
    private static final Property<net.minecraft.util.math.Direction> FACING_PROPERTY = Property.cast(FACING);
    /**
     * Set when the level crossing is turned a further 45° clockwise (seen from above) from {@link #FACING}, for
     * crossings on curves or diagonal tracks.
     */
    public static final BooleanProperty DIAGONAL = BooleanProperty.of("diagonal");
    private static final Property<Boolean> DIAGONAL_PROPERTY = Property.cast(DIAGONAL);
    /**
     * 1 when turned a further 22.5° clockwise. An integer, not a boolean: a block saved before this property existed
     * loads with the property's first value, which is true for a boolean and would turn every existing crossing.
     */
    public static final IntegerProperty HALF_DIAGONAL = IntegerProperty.of("half_diagonal", 0, 1);
    private static final Property<Integer> HALF_DIAGONAL_PROPERTY = Property.cast(HALF_DIAGONAL);
    // Only on the crossings with barriers (BlockDutchCrossing).
    private static final Property<Boolean> LOWERED_PROPERTY = Property.cast(BlockCrossingGate.LOWERED);
    private static final int REDSTONE_CHECK_TICKS = 4;
    /**
     * The model is 3.25 blocks tall and its lamp heads reach 0.91 blocks either side of the pole, in any rotation.
     */
    public static final double LINK_OUTLINE_HEIGHT = 3.3;
    public static final double LINK_OUTLINE_HALF_WIDTH = 0.95;

    public BlockCrossingLights() {
        super(BlockHelper.createBlockSettings(true, true).nonOpaque());
    }

    /**
     * The bell a newly placed level crossing of this kind rings.
     */
    protected int getDefaultBell() {
        return 0;
    }

    /**
     * The name shown in the controller's list of components.
     */
    protected String getObjectName() {
        return "Level crossing";
    }

    protected double getModelHeight() {
        return LINK_OUTLINE_HEIGHT;
    }

    @Override
    public BlockState getPlacementState2(ItemPlacementContext context) {
        // The front (lamps) faces the player, snapped to 22.5° steps of the player's yaw (0 = south, clockwise).
        final int step = CrossingAngle.stepFacing(context.getPlayerYaw());
        final net.minecraft.util.math.Direction front = net.minecraft.util.math.Direction.fromRotation(CrossingAngle.quarterTurns(step) * 90);
        // A boolean property defaults to its first value (true), which made freshly placed lights show as lit.
        return CrossingSignal.withLampOff(super.getPlacementState2(context).with(FACING_PROPERTY, front).with(DIAGONAL_PROPERTY, CrossingAngle.isDiagonal(step)).with(HALF_DIAGONAL_PROPERTY, CrossingAngle.halfDiagonal(step)).with(POWERED_PROPERTY, false));
    }

    @Override
    public void addBlockProperties(List<HolderBase<?>> properties) {
        properties.add(POWERED);
        properties.add(FACING);
        properties.add(CrossingSignal.LAMP);
        properties.add(DIAGONAL);
        properties.add(HALF_DIAGONAL);
    }

    /**
     * The direction the front (lamps) of a level crossing faces, as a Minecraft yaw (0 = south, 90 = west, clockwise
     * seen from above), in 22.5° steps.
     */
    public static float getFrontYaw(net.minecraft.block.BlockState state) {
        final net.minecraft.state.property.DirectionProperty facing = (net.minecraft.state.property.DirectionProperty) FACING.data;
        final net.minecraft.state.property.BooleanProperty diagonal = DIAGONAL.data;
        final float yaw = state.contains(facing) ? state.get(facing).asRotation() : 180;
        final net.minecraft.state.property.IntProperty halfDiagonal = HALF_DIAGONAL.data;
        return yaw + (state.contains(diagonal) && state.get(diagonal) ? 45 : 0) + (state.contains(halfDiagonal) ? state.get(halfDiagonal) * CrossingAngle.STEP_DEGREES : 0);
    }

    @Override
    public boolean emitsRedstonePower2(BlockState state) {
        return true;
    }

    @Override
    public int getWeakRedstonePower2(BlockState state, BlockView world, BlockPos pos, Direction direction) {
        return state.get(POWERED_PROPERTY) ? 15 : 0;
    }

    @Override
    public BlockEntityExtension createBlockEntity(BlockPos pos, BlockState state) {
        final BlockEntity blockEntity = new BlockEntity(pos, state);
        // Here, not in the constructor: Minecraft 1.16 gives it no block state.
        blockEntity.bell = getDefaultBell();
        return blockEntity;
    }

    /**
     * A level crossing is both a crossing controller (axle counters and other crossing objects link to it) and a
     * crossing object (it can follow another controller).
     */
    public static class BlockEntity extends BlockEntityExtension implements CrossingTicker.Ticking, CrossingControl.Holder, CrossingObject {

        /**
         * Set by the main level crossing (or legacy controller) this one is linked to.
         */
        private boolean followActive;
        /**
         * Set while the main level crossing this one is linked to has its gates down (for a crossing with barriers).
         */
        private boolean followGatesDown;
        /**
         * Set while the lights receive a vanilla redstone signal (lever, button, detector rail, an axle counter, ...):
         * they then flash and ring. This never switches the redstone output on: the output would power adjacent dust,
         * which powers the lights back and would latch them on.
         */
        private boolean redstoneActive;
        private int redstoneCheckCounter;
        /**
         * Which of the {@link CrossingSignal} bell sounds this level crossing rings, or {@link CrossingSignal#BELL_NONE},
         * chosen in its screen.
         */
        private int bell;
        private int flashRate = CrossingSignal.DEFAULT_FLASH_RATE;
        /**
         * Which barriers a Dutch level crossing has (see {@link BlockDutchCrossing}); unused on the others.
         */
        private int barriers;
        /**
         * How far those barriers reach, in blocks, like a crossing gate's arm.
         */
        private int barrierLength = BlockCrossingGate.DEFAULT_LENGTH;
        private final CrossingControl control = new CrossingControl(this::markDirty2);
        private final CrossingSignal signal = new CrossingSignal();
        /**
         * Client only: where the barriers are, for a crossing that has them.
         */
        private final CrossingArmAnimation arms = new CrossingArmAnimation();

        public BlockEntity(BlockPos pos, BlockState state) {
            super(ModBlocks.CROSSING_LIGHTS_BLOCK_ENTITY.get(), pos, state);
        }

        @Override
        public void readCompoundTag(CompoundTag compoundTag) {
            super.readCompoundTag(compoundTag);
            CrossingTicker.track(this);
            control.read(compoundTag);
            followActive = compoundTag.getBoolean("jme_crossing_follow_active");
            followGatesDown = compoundTag.getBoolean("jme_crossing_follow_gates_down");
            redstoneActive = compoundTag.getBoolean("jme_crossing_redstone_active");
            if (compoundTag.data.contains("jme_crossing_bell")) {
                // Missing in the data a block placed by a command starts with: it keeps its kind's bell.
                bell = CrossingSignal.clampBell(compoundTag.getInt("jme_crossing_bell"));
            }
            barriers = compoundTag.getInt("jme_crossing_barriers") & 3;
            barrierLength = compoundTag.data.contains("jme_crossing_barrier_length") ? BlockCrossingGate.clampLength(compoundTag.getInt("jme_crossing_barrier_length")) : BlockCrossingGate.DEFAULT_LENGTH;
            flashRate = compoundTag.data.contains("jme_crossing_flash_rate") ? CrossingSignal.clampFlashRate(compoundTag.getInt("jme_crossing_flash_rate")) : CrossingSignal.DEFAULT_FLASH_RATE;
        }

        @Override
        public void writeCompoundTag(CompoundTag compoundTag) {
            super.writeCompoundTag(compoundTag);
            control.write(compoundTag);
            compoundTag.putBoolean("jme_crossing_follow_active", followActive);
            compoundTag.putBoolean("jme_crossing_follow_gates_down", followGatesDown);
            compoundTag.putBoolean("jme_crossing_redstone_active", redstoneActive);
            compoundTag.putInt("jme_crossing_bell", bell);
            compoundTag.putInt("jme_crossing_flash_rate", flashRate);
            compoundTag.putInt("jme_crossing_barriers", barriers);
            compoundTag.putInt("jme_crossing_barrier_length", barrierLength);
        }

        @Override
        public void blockEntityTick() {
            CrossingTicker.onTick(this);
        }

        @Override
        public void crossingTick(World world) {

            final boolean trainActive = control.tick(world) || followActive;
            // The lamps and bell follow the timeline, which can switch them on after and off after the train.
            final boolean lightsOn = control.isLightsOn() || followActive;

            if (++redstoneCheckCounter >= REDSTONE_CHECK_TICKS) {
                redstoneCheckCounter = 0;
                final boolean powered = world.data.isReceivingRedstonePower(getPos2().data);
                if (powered != redstoneActive) {
                    redstoneActive = powered;
                    markDirty2();
                }
            }

            BlockState state = getCachedState2();
            if (state.contains(POWERED_PROPERTY) && state.get(POWERED_PROPERTY) != trainActive) {
                // Flag 3 notifies neighbours (redstone output) and syncs the state to clients.
                state = state.with(POWERED_PROPERTY, trainActive);
                world.setBlockState(getPos2(), state, 3);
            }
            final boolean lowered = control.isGatesDown() || followGatesDown || redstoneActive;
            if (state.contains(LOWERED_PROPERTY) && state.get(LOWERED_PROPERTY) != lowered) {
                state = state.with(LOWERED_PROPERTY, lowered);
                world.setBlockState(getPos2(), state, 3);
            }
            signal.tick(world, getPos2(), state, lightsOn || redstoneActive, bell, flashRate);
        }

        /**
         * Applies the settings chosen in the level crossing's screen; a new bell rings once.
         */
        void configure(int newBell, int newFlashRate, int newBarriers, int newBarrierLength) {
            newBell = CrossingSignal.clampBell(newBell);
            final World world = getWorld2();
            if (world != null && newBell != bell) {
                signal.changeBell(world, getPos2(), bell, newBell);
            }
            bell = newBell;
            flashRate = CrossingSignal.clampFlashRate(newFlashRate);
            barriers = newBarriers & 3;
            barrierLength = BlockCrossingGate.clampLength(newBarrierLength);
            markDirty2();
        }

        public int getBell() {
            return bell;
        }

        public int getFlashRate() {
            return flashRate;
        }

        public int getBarriers() {
            return barriers;
        }

        public int getBarrierLength() {
            return barrierLength;
        }

        public void setFollowActive(boolean followActive) {
            if (this.followActive != followActive) {
                this.followActive = followActive;
                markDirty2();
            }
        }

        /**
         * Client only: advances the barriers' animation to now.
         *
         * @return how far the barriers are lowered (0 = up, 1 = down)
         */
        public float updateArms(boolean lowered) {
            return arms.update(lowered);
        }

        private static BlockCrossingLights getKind(BlockState state) {
            final Object block = state == null ? null : state.getBlock().data;
            return block instanceof BlockCrossingLights ? (BlockCrossingLights) block : (BlockCrossingLights) ModBlocks.CROSSING_LIGHTS_BLOCK.get().data;
        }

        @Override
        public CrossingControl getCrossingControl() {
            return control;
        }

        @Override
        public void setCrossingState(boolean lightsOn, boolean gatesDown) {
            setCrossingActive(lightsOn);
            if (followGatesDown != gatesDown) {
                followGatesDown = gatesDown;
                markDirty2();
            }
        }

        @Override
        public void setCrossingActive(boolean active) {
            setFollowActive(active);
        }

        @Override
        public String getCrossingObjectName() {
            return getKind(getCachedState2()).getObjectName();
        }

        @Override
        public double getLinkOutlineHeight() {
            return getKind(getCachedState2()).getModelHeight();
        }

        @Override
        public double getLinkOutlineHalfWidth() {
            return LINK_OUTLINE_HALF_WIDTH;
        }
    }
}
