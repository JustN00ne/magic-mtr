package org.justnoone.jme.block;

import org.mtr.mapping.holder.BlockPos;
import org.mtr.mapping.holder.BlockState;
import org.mtr.mapping.holder.ItemPlacementContext;
import org.mtr.mapping.mapper.BlockEntityExtension;
import org.mtr.mapping.mapper.BlockHelper;
import org.mtr.mod.block.BlockSignalBase;
import org.mtr.mod.block.BlockSignalLightBase;

/**
 * A light signal for trains, built on MTR's own signals ({@link BlockSignalLightBase}): it is placed, turned (in 22.5°
 * steps) and set up like them. Right-click it with MTR's brush to pick the signal colours it follows; it can take and
 * give redstone like MTR's signals. It links itself to the closest rail node next to it and shows the state of MTR's
 * signal block beyond that node, the way MTR's 4-aspect signal does (see {@code RenderMagicSignal}). Only the model is
 * MAGIC's.
 */
public class BlockMagicSignal extends BlockSignalLightBase {

    public final Type type;

    public BlockMagicSignal(Type type) {
        // Outline: 3 pixels either side of the middle, one block tall (like MTR's signal lights).
        super(BlockHelper.createBlockSettings(true, true).nonOpaque(), 3, 16);
        this.type = type;
    }

    @Override
    public BlockState getPlacementState2(ItemPlacementContext context) {
        // On a German signal pole (or another MAGIC signal), face the same way as it.
        return BlockMagicSignalPole.alignWithNeighbours(context, super.getPlacementState2(context));
    }

    @Override
    public BlockEntityExtension createBlockEntity(BlockPos pos, BlockState state) {
        return new BlockEntity(pos, state);
    }

    /**
     * MTR's signal block entity: it keeps the signal colours chosen with the brush and the redstone settings.
     */
    public static class BlockEntity extends BlockSignalBase.BlockEntityBase {

        public BlockEntity(BlockPos pos, BlockState state) {
            super(ModBlocks.MAGIC_SIGNAL_BLOCK_ENTITY.get(), false, pos, state);
        }
    }

    public enum Type {
        /**
         * Portuguese 4-aspect light signal: red (stop), lower yellow (the next signal is at stop), both yellows (the
         * next signal shows a warning), green (clear).
         */
        PT4("signal_pt4"),
        /**
         * The Portuguese 4-aspect signal without its post (the head and its bracket), to put on MTR's signal poles.
         */
        PT4_HEAD("signal_pt4_head"),
        /**
         * German Ks main signal: red (Hp 0), yellow (Ks 2, expect stop at the next signal), green (Ks 1).
         */
        DE_MAIN("signal_de_main"),
        /**
         * German Ks main signal without the yellow lamp (block signal): red or green.
         */
        DE_BLOCK("signal_de_block"),
        /**
         * German Ks distant signal: yellow (Ks 2, the next main signal is at stop) or green (Ks 1).
         */
        DE_DISTANT("signal_de_distant");

        public final String id;

        Type(String id) {
            this.id = id;
        }
    }
}
