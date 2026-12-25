package org.justnoone.jme.block;

import org.mtr.mapping.holder.ActionResult;
import org.mtr.mapping.holder.BlockHitResult;
import org.mtr.mapping.holder.BlockPos;
import org.mtr.mapping.holder.BlockState;
import org.mtr.mapping.holder.Hand;
import org.mtr.mapping.holder.ItemPlacementContext;
import org.mtr.mapping.holder.PlayerEntity;
import org.mtr.mapping.holder.World;
import org.mtr.mapping.mapper.BlockEntityExtension;
import org.mtr.mapping.mapper.BlockHelper;
import org.mtr.mapping.mapper.DirectionHelper;
import org.mtr.mod.block.BlockSignalBase;
import org.mtr.mod.block.BlockSignalLightBase;

/**
 * The German Ks signal mast (a green lattice mast, by JN): one block of mast, stacked like MTR's signal poles, with a
 * German signal head ({@link BlockMagicSignal}) on top. The highest pole block of a stack is drawn with the mast's closed
 * top (see {@code RenderMagicSignalPole}).
 * <p>
 * It is placed and turned like the signals (22.5° steps, MTR's {@link BlockSignalBase} properties), since the mast is
 * wider than deep and must face the same way as its signal head. A pole or signal placed on or under another pole or
 * MAGIC signal takes its direction. The MTR brush does nothing on it, and it gives no redstone.
 */
public class BlockMagicSignalPole extends BlockSignalLightBase {

    public BlockMagicSignalPole() {
        // Outline: 3 pixels either side of the middle (the mast is 0.3 blocks wide), one block tall.
        super(BlockHelper.createBlockSettings(true, true).nonOpaque(), 3, 16);
    }

    @Override
    public BlockState getPlacementState2(ItemPlacementContext context) {
        return alignWithNeighbours(context, super.getPlacementState2(context));
    }

    @Override
    public ActionResult onUse2(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
        // Not a signal: no signal colour screen.
        return ActionResult.PASS;
    }

    @Override
    public BlockEntityExtension createBlockEntity(BlockPos pos, BlockState state) {
        return new BlockEntity(pos, state);
    }

    /**
     * Whether a block is a part of a MAGIC signal: a pole or a signal.
     */
    public static boolean isSignalPart(net.minecraft.block.BlockState state) {
        return state != null && (state.getBlock() instanceof BlockMagicSignalPole || state.getBlock() instanceof BlockMagicSignal);
    }

    /**
     * The placed state turned like the pole or MAGIC signal under it (else over it), if there is one; else unchanged.
     */
    public static BlockState alignWithNeighbours(ItemPlacementContext context, BlockState placed) {
        if (placed == null || context.getWorld() == null) {
            return placed;
        }
        final net.minecraft.world.World world = context.getWorld().data;
        final net.minecraft.util.math.BlockPos pos = context.getBlockPos().data;
        for (final net.minecraft.util.math.BlockPos neighbourPos : new net.minecraft.util.math.BlockPos[]{pos.down(), pos.up()}) {
            final net.minecraft.block.BlockState neighbour = world.getBlockState(neighbourPos);
            if (isSignalPart(neighbour)) {
                net.minecraft.block.BlockState state = placed.data;
                state = copy(state, neighbour, (net.minecraft.state.property.Property<?>) DirectionHelper.FACING.data);
                state = copy(state, neighbour, (net.minecraft.state.property.Property<?>) BlockSignalBase.IS_22_5.data);
                state = copy(state, neighbour, (net.minecraft.state.property.Property<?>) BlockSignalBase.IS_45.data);
                return new BlockState(state);
            }
        }
        return placed;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static net.minecraft.block.BlockState copy(net.minecraft.block.BlockState to, net.minecraft.block.BlockState from, net.minecraft.state.property.Property<?> property) {
        if (to.contains(property) && from.contains(property)) {
            return to.with((net.minecraft.state.property.Property) property, (Comparable) from.get(property));
        }
        return to;
    }

    /**
     * Only there to draw the mast.
     */
    public static class BlockEntity extends BlockEntityExtension {

        public BlockEntity(BlockPos pos, BlockState state) {
            super(ModBlocks.MAGIC_SIGNAL_POLE_BLOCK_ENTITY.get(), pos, state);
        }
    }
}
