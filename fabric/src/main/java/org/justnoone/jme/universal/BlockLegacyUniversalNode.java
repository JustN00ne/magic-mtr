package org.justnoone.jme.universal;

import org.justnoone.jme.block.ModBlocks;
import org.mtr.mapping.holder.BlockPos;
import org.mtr.mapping.holder.BlockState;
import org.mtr.mapping.holder.CompoundTag;
import org.mtr.mapping.mapper.BlockEntityExtension;
import org.mtr.mapping.mapper.BlockExtension;
import org.mtr.mapping.mapper.BlockHelper;
import org.mtr.mapping.mapper.BlockWithEntity;

/**
 * An older kind of node, kept under its own ids only so worlds that have it load without losing their nodes.
 * <p>
 * Each one turns itself into MAGIC's {@link BlockUniversalNode} the first time it is ticked, with the same settings
 * (saved under the same keys). Its rails are not touched: they are kept by position in MTR's data, and MAGIC reads
 * their free angles and pose as they were written.
 */
public class BlockLegacyUniversalNode extends BlockExtension implements BlockWithEntity {

    public BlockLegacyUniversalNode() {
        super(BlockHelper.createBlockSettings(true, true).nonOpaque());
    }

    @Override
    public BlockEntityExtension createBlockEntity(BlockPos pos, BlockState state) {
        return new BlockEntity(pos, state);
    }

    public static class BlockEntity extends BlockEntityExtension {

        private CompoundTag saved;
        private boolean converted;

        public BlockEntity(BlockPos pos, BlockState state) {
            super(ModBlocks.LEGACY_UNIVERSAL_NODE_BLOCK_ENTITY.get(), pos, state);
        }

        @Override
        public void readCompoundTag(CompoundTag compoundTag) {
            super.readCompoundTag(compoundTag);
            saved = new CompoundTag(compoundTag.data.copy());
        }

        @Override
        public void writeCompoundTag(CompoundTag compoundTag) {
            super.writeCompoundTag(compoundTag);
            // Saved again as it was read, in case the world is saved before the node is converted.
            if (saved != null) {
                for (final String key : saved.data.getKeys()) {
                    if (!compoundTag.data.contains(key)) {
                        compoundTag.data.put(key, saved.data.get(key).copy());
                    }
                }
            }
        }

        @Override
        public void blockEntityTick() {
            final net.minecraft.world.World world = getWorld();
            if (converted || world == null || world.isClient()) {
                return;
            }
            converted = true;
            final net.minecraft.util.math.BlockPos pos = getPos();
            final net.minecraft.block.BlockState nodeState = ((net.minecraft.block.Block) ModBlocks.UNIVERSAL_NODE_BLOCK.get().data).getDefaultState();
            world.setBlockState(pos, nodeState, 3);
            final BlockUniversalNode.BlockEntity node = BlockUniversalNode.at(world, pos);
            if (node != null && saved != null) {
                node.readNode(saved);
                node.markDirty2();
            }
            UniversalNodeMigration.onConverted(world, pos);
        }
    }
}
