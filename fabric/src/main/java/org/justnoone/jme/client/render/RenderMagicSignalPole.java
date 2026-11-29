package org.justnoone.jme.client.render;

import org.justnoone.jme.block.BlockMagicSignal;
import org.justnoone.jme.block.BlockMagicSignalPole;
import org.mtr.mapping.holder.BlockPos;
import org.mtr.mapping.holder.BlockState;
import org.mtr.mapping.mapper.BlockEntityRenderer;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mod.block.BlockSignalBase;
import org.mtr.mod.render.StoredMatrixTransformations;

/**
 * Draws one block of the German Ks signal mast ({@link BlockMagicSignalPole}) on the German signals' texture: the mast's
 * top (closed) when there is no pole block or German signal head over it, else three middle cells, so a stack of poles
 * is one mast; under a head, its top goes on up into the head's clamp (see {@link RenderMagicSignal}). The lattice faces sideways (across the track) and the narrow
 * side faces the train. Turned exactly like {@link RenderMagicSignal}, so the mast lines up with the signal head on top of it.
 */
public class RenderMagicSignalPole extends BlockEntityRenderer<BlockMagicSignalPole.BlockEntity> {

    public RenderMagicSignalPole(Argument argument) {
        super(argument);
    }

    @Override
    public void render(BlockMagicSignalPole.BlockEntity blockEntity, float tickDelta, GraphicsHolder graphicsHolder, int light, int overlay) {
        final net.minecraft.block.BlockState vanillaState = blockEntity.getCachedState();
        if (vanillaState == null || !(vanillaState.getBlock() instanceof BlockMagicSignalPole)) {
            return;
        }
        final BlockPos pos = blockEntity.getPos2();
        final float angle = BlockSignalBase.getAngle(new BlockState(vanillaState));

        boolean top = true;
        if (blockEntity.getWorld2() != null) {
            final net.minecraft.block.BlockState above = blockEntity.getWorld2().data.getBlockState(pos.data.up());
            // Under a German signal head the mast's top is drawn by RenderMagicSignal, up into the head's clamp.
            top = !(above.getBlock() instanceof BlockMagicSignalPole) && !isGermanSignal(above);
        }

        final StoredMatrixTransformations transformations = new StoredMatrixTransformations(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        transformations.add(holder -> {
            // The same turn as RenderMagicSignal.
            holder.rotateYDegrees(180 - angle);
            holder.rotateXDegrees(180);
        });
        ObjBlockModel.signal(top ? "signal_de_pole_top" : "signal_de_pole_middle", "signal_de").render(transformations, light);
    }

    private static boolean isGermanSignal(net.minecraft.block.BlockState state) {
        if (!(state.getBlock() instanceof BlockMagicSignal)) {
            return false;
        }
        final BlockMagicSignal.Type type = ((BlockMagicSignal) state.getBlock()).type;
        return type == BlockMagicSignal.Type.DE_MAIN || type == BlockMagicSignal.Type.DE_BLOCK || type == BlockMagicSignal.Type.DE_DISTANT;
    }

    @Override
    public int getRenderDistance2() {
        return MagicBlockEntityRenderDistance.blocks();
    }
}
