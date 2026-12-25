package org.justnoone.jme.client.render;

import org.justnoone.jme.block.BlockMagicSignal;
import org.justnoone.jme.block.BlockMagicSignalPole;
import org.justnoone.jme.mixin.SignalAspectStateAccessor;
import org.mtr.libraries.it.unimi.dsi.fastutil.ints.IntAVLTreeSet;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.mapping.holder.BlockPos;
import org.mtr.mapping.holder.BlockState;
import org.mtr.mapping.mapper.BlockEntityRenderer;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mod.block.BlockSignalBase;
import org.mtr.mod.render.RenderSignalBase;
import org.mtr.mod.render.StoredMatrixTransformations;

/**
 * Draws a MAGIC train signal ({@link BlockMagicSignal}) and works out its aspect exactly like MTR's own signals
 * ({@link RenderSignalBase}): the rail node next to the signal and the state of its signal block come from
 * {@link RenderSignalBase#getAspectState}, only the signal colours picked with MTR's brush count (all of them if none was
 * picked), and {@link BlockSignalBase.BlockEntityBase#getActualAspect} gives MTR's aspect: 1 while the block is
 * occupied, then 2 (2 seconds) and 3 (2 more seconds) while the train runs on, then 0 (clear). Redstone is updated the
 * same way too.
 * <p>
 * MTR's renderer cannot be extended here: it draws nothing for a signal without a rail node, while MTR's signals get
 * their body from a block model. These signals are drawn whole from their OBJ models, dark without a rail node.
 */
public class RenderMagicSignal extends BlockEntityRenderer<BlockMagicSignal.BlockEntity> {

    private static final int FULL_BRIGHT = 0xF000F0;
    private static final int MTR_ASPECTS = 4;
    private static final int UNLINKED = -1;

    private static final String[] PT4_COLOURS = {"yellow", "green", "red", "yellow"};

    public RenderMagicSignal(Argument argument) {
        super(argument);
    }

    @Override
    public void render(BlockMagicSignal.BlockEntity blockEntity, float tickDelta, GraphicsHolder graphicsHolder, int light, int overlay) {
        final net.minecraft.block.BlockState vanillaState = blockEntity.getCachedState();
        if (vanillaState == null || !(vanillaState.getBlock() instanceof BlockMagicSignal)) {
            return;
        }
        final BlockMagicSignal.Type type = ((BlockMagicSignal) vanillaState.getBlock()).type;
        final BlockPos pos = blockEntity.getPos2();
        final float angle = BlockSignalBase.getAngle(new BlockState(vanillaState));

        // The same steps as RenderSignalBase#render, for the signal's one side.
        final int aspect;
        final RenderSignalBase.AspectState aspectState = RenderSignalBase.getAspectState(pos, angle + 90);
        final ObjectArrayList<String> railIds = new ObjectArrayList<>();
        if (aspectState == null) {
            aspect = UNLINKED;
        } else {
            final SignalAspectStateAccessor state = (SignalAspectStateAccessor) aspectState;
            final IntAVLTreeSet signalColors = blockEntity.getSignalColors(false);
            final boolean occupied = signalColors.isEmpty() && state.jme$getNodeBlocked()
                    || state.jme$getOccupiedColors().intStream().anyMatch(colour -> signalColors.isEmpty() || signalColors.contains(colour));
            aspect = blockEntity.getActualAspect(occupied, false);
            railIds.addAll(state.jme$getRailIds());
        }
        blockEntity.checkForRedstoneUpdate(aspect > 0 && aspect < MTR_ASPECTS ? Math.max(0, (MTR_ASPECTS - aspect) * 5) : 0, railIds, new ObjectArrayList<>());

        // The aspect and redstone above are kept up to date even when the signal is not drawn.
        if (MagicBlockEntityRenderDistance.isBehindCamera(pos, 5)) {
            return;
        }
        final StoredMatrixTransformations transformations = new StoredMatrixTransformations(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        transformations.add(holder -> {
            // MTR turns its signals by -angle. The models' lamps (+z) are turned to -z by MTR's OBJ renderer (180 degrees
            // about X, as for MTR's eye candy), which is the back of MTR's signals: a further half turn makes them face
            // the player who placed the signal, like MTR's own signal lights.
            holder.rotateYDegrees(180 - angle);
            holder.rotateXDegrees(180);
        });

        switch (type) {
            case PT4:
            case PT4_HEAD: {
                // With its post, or only the head (moved down to the bottom of the block, for MTR's signal poles).
                final String prefix = type == BlockMagicSignal.Type.PT4 ? "signal_pt4_" : "signal_pt4_head_";
                ObjBlockModel.signal(prefix + "body", "signal_pt4").render(transformations, light);
                final boolean[] lit = new boolean[4];
                if (aspect == 1) {
                    lit[2] = true;
                } else if (aspect == 2) {
                    lit[3] = true;
                } else if (aspect == 3) {
                    lit[0] = true;
                    lit[3] = true;
                } else if (aspect == 0) {
                    lit[1] = true;
                }
                for (int i = 0; i < PT4_COLOURS.length; i++) {
                    renderLamp(prefix + "lamp_" + i, PT4_COLOURS[i], lit[i], transformations, light);
                }
                break;
            }
            case DE_MAIN:
                renderGerman(blockEntity, transformations, light, 0, new String[]{"red", "yellow", "green", "white"},
                        aspect == UNLINKED ? null : aspect == 1 ? "red" : aspect == 2 ? "yellow" : "green");
                break;
            case DE_BLOCK:
                renderGerman(blockEntity, transformations, light, 1, new String[]{"red", "green", "white"},
                        aspect == UNLINKED ? null : aspect == 1 ? "red" : "green");
                break;
            case DE_DISTANT:
            default:
                // A distant signal announces the next main signal: expect stop while the train ahead is close.
                renderGerman(blockEntity, transformations, light, 2, new String[]{"yellow", "green", "white"},
                        aspect == UNLINKED ? null : aspect == 1 || aspect == 2 ? "yellow" : "green");
                break;
        }
    }

    @Override
    public boolean rendersOutsideBoundingBox2(BlockMagicSignal.BlockEntity blockEntity) {
        return true;
    }

    private static void renderGerman(BlockMagicSignal.BlockEntity blockEntity, StoredMatrixTransformations transformations, int light, int head, String[] colours, String litColour) {
        ObjBlockModel.signal("signal_de_" + head + "_body", "signal_de").render(transformations, light);
        // On a German signal pole, the mast's top goes on up into the head's green clamp, as on real Ks signals.
        if (blockEntity.getWorld2() != null && blockEntity.getWorld2().data.getBlockState(blockEntity.getPos2().data.down()).getBlock() instanceof BlockMagicSignalPole) {
            ObjBlockModel.signal("signal_de_" + head + "_mast", "signal_de").render(transformations, light);
        }
        for (final String colour : colours) {
            renderLamp("signal_de_" + head + "_lamp_" + colour, colour, colour.equals(litColour), transformations, light);
        }
    }

    private static void renderLamp(String obj, String colour, boolean lit, StoredMatrixTransformations transformations, int light) {
        if (lit) {
            ObjBlockModel.signal(obj, "signal_lamp_" + colour).render(transformations, FULL_BRIGHT);
        } else {
            ObjBlockModel.signal(obj, "signal_lamp_off").render(transformations, light);
        }
    }

    @Override
    public int getRenderDistance2() {
        return MagicBlockEntityRenderDistance.blocks();
    }
}
