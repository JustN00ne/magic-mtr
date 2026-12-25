package org.justnoone.jme.block;

import org.mtr.mapping.holder.BlockPos;
import org.mtr.mapping.holder.BlockState;
import org.mtr.mapping.holder.BlockView;
import org.mtr.mapping.holder.ShapeContext;
import org.mtr.mapping.holder.VoxelShape;
import org.mtr.mapping.mapper.BlockEntityExtension;
import org.mtr.mapping.mapper.BlockExtension;
import org.mtr.mapping.mapper.BlockHelper;
import org.mtr.mapping.mapper.BlockWithEntity;

/**
 * Marks a station's entrance: AI passengers come in and go out here. Like Minecraft's barrier it is invisible and only
 * seen (and only broken or clicked) by a player holding one, but everybody walks through it.
 */
public class BlockStationEntrance extends BlockExtension implements BlockWithEntity {

    public BlockStationEntrance() {
        super(BlockHelper.createBlockSettings(true, true).nonOpaque().noCollision());
    }

    @Override
    public VoxelShape getOutlineShape2(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        final boolean holding = ((net.minecraft.block.ShapeContext) context.data).isHolding(ModBlocks.STATION_ENTRANCE_BLOCK.get().data.asItem());
        return new VoxelShape(holding ? net.minecraft.util.shape.VoxelShapes.fullCube() : net.minecraft.util.shape.VoxelShapes.empty());
    }

    @Override
    public BlockEntityExtension createBlockEntity(BlockPos pos, BlockState state) {
        return new BlockEntity(pos, state);
    }

    /**
     * Only there to draw the block and to find it quickly in a chunk.
     */
    public static class BlockEntity extends BlockEntityExtension {

        public BlockEntity(BlockPos pos, BlockState state) {
            super(ModBlocks.STATION_ENTRANCE_BLOCK_ENTITY.get(), pos, state);
        }
    }
}
