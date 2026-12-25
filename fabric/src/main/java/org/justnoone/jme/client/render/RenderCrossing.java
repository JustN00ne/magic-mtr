package org.justnoone.jme.client.render;

import org.justnoone.jme.block.BlockCrossingGate;
import org.justnoone.jme.block.BlockCrossingLights;
import org.justnoone.jme.block.BlockDutchCrossing;
import org.justnoone.jme.block.BlockDutchCrossingLight;
import org.justnoone.jme.block.BlockDutchCrossingSingleLight;
import org.justnoone.jme.block.CrossingSignal;
import org.mtr.mapping.holder.BlockPos;
import org.mtr.mapping.mapper.BlockEntityExtension;
import org.mtr.mapping.mapper.BlockEntityRenderer;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mod.render.StoredMatrixTransformations;

/**
 * Draws the whole level crossing from its Blockbench model ({@link ObjBlockModel#getCrossing}): the JSON block model
 * format cannot describe its octagonal lamp heads, nor turn a block to all 16 directions. The model is drawn with the texture of the
 * lamp that is lit and turned to the block's front yaw ({@link BlockCrossingLights#getFrontYaw}).
 */
public class RenderCrossing<T extends BlockEntityExtension> extends BlockEntityRenderer<T> {

    /**
     * Turns the model's front (lamps, facing -x in the Blockbench file) to Minecraft yaw 0 (south).
     */
    private static final float MODEL_FRONT_YAW = 90;

    private static final String[] DUTCH_TEXTURES = {"dutch_crossing", "dutch_crossing_o1", "dutch_crossing_o2"};
    /**
     * The raised barriers lean 7.5 degrees outwards, so they turn 82.5 degrees to lie level.
     */
    private static final float DUTCH_ARM_DEGREES = 82.5F;
    private static final double DUTCH_AXLE_Y = 1.625;
    private static final double DUTCH_LEFT_AXLE_Z = 0.1875;
    private static final double DUTCH_RIGHT_AXLE_Z = -0.25;

    private final net.minecraft.state.property.IntProperty lampProperty;

    public RenderCrossing(Argument argument) {
        super(argument);
        lampProperty = CrossingSignal.LAMP.data;
    }

    @Override
    public void render(T blockEntity, float tickDelta, GraphicsHolder graphicsHolder, int light, int overlay) {
        final net.minecraft.block.BlockState state = blockEntity.getCachedState();
        if (state == null) {
            return;
        }
        // Every loaded controller is drawn each frame (it renders outside its bounding box), so this keeps the list of
        // controllers whose connections the MTR brush shows.
        ClientCrossingLinks.onControllerRendered(blockEntity);
        final BlockPos pos = blockEntity.getPos2();
        final float yawDegrees = MODEL_FRONT_YAW - BlockCrossingLights.getFrontYaw(state);
        final int lamp = state.contains(lampProperty) ? state.get(lampProperty) : 0;
        if (MagicBlockEntityRenderDistance.isBehindCamera(pos, state.getBlock() instanceof BlockDutchCrossing ? 9 : 5)) {
            return;
        }
        if (state.getBlock() instanceof BlockDutchCrossingSingleLight) {
            // One lamp: it is lit while the first of a pair would be, so it flashes at the crossing's rate.
            renderDutchPart("dutch_crossing_single_light", lamp == 1 ? "dutch_crossing_single_light_on" : "dutch_crossing_single_light", pos, yawDegrees, 0, 0, light);
            return;
        }
        if (state.getBlock() instanceof BlockDutchCrossingLight) {
            renderDutchPart("dutch_crossing_light", "dutch_crossing_light", pos, yawDegrees, 0, 0, light);
            renderDutchPart("dutch_crossing_lamps", getDutchTexture(lamp), pos, yawDegrees, 0, 0, light);
            return;
        }
        if (state.getBlock() instanceof BlockDutchCrossing) {
            renderDutch(blockEntity, state, pos, yawDegrees, lamp, light);
            return;
        }
        final StoredMatrixTransformations transformations = new StoredMatrixTransformations(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        transformations.add(holder -> {
            if (yawDegrees != 0) {
                holder.rotateYDegrees(yawDegrees);
            }
            // Same as MTR's eye candy: its models are turned upside down (180 degrees about X) to match vehicle space.
            holder.rotateXDegrees(180);
        });
        ObjBlockModel.getCrossing(lamp).render(transformations, light);
    }

    /**
     * The Dutch crossing: the post with its lamps and crosses, and the barriers chosen in its screen, turned about their
     * own axles.
     */
    private void renderDutch(T blockEntity, net.minecraft.block.BlockState state, BlockPos pos, float yawDegrees, int lamp, int light) {
        final String texture = getDutchTexture(lamp);
        final BlockCrossingLights.BlockEntity crossing = blockEntity instanceof BlockCrossingLights.BlockEntity ? (BlockCrossingLights.BlockEntity) blockEntity : null;
        final float lowered = crossing == null ? 0 : crossing.updateArms(BlockCrossingGate.isLowered(state));
        final int barriers = crossing == null ? BlockDutchCrossing.BARRIERS_LEFT : crossing.getBarriers();
        final int length = crossing == null ? BlockCrossingGate.DEFAULT_LENGTH : crossing.getBarrierLength();
        renderDutchPart("dutch_crossing_base", texture, pos, yawDegrees, 0, 0, light);
        if (BlockDutchCrossing.hasLeftBarrier(barriers)) {
            renderDutchPart("dutch_crossing_motor_left", texture, pos, yawDegrees, 0, 0, light);
            renderDutchPart("dutch_crossing_arm_left", texture, pos, yawDegrees, -DUTCH_ARM_DEGREES * lowered, DUTCH_LEFT_AXLE_Z, light);
            renderDutchPart("dutch_crossing_boom_left_" + length, texture, pos, yawDegrees, -DUTCH_ARM_DEGREES * lowered, DUTCH_LEFT_AXLE_Z, light);
        }
        if (BlockDutchCrossing.hasRightBarrier(barriers)) {
            renderDutchPart("dutch_crossing_motor_right", texture, pos, yawDegrees, 0, 0, light);
            renderDutchPart("dutch_crossing_arm_right", texture, pos, yawDegrees, DUTCH_ARM_DEGREES * lowered, DUTCH_RIGHT_AXLE_Z, light);
            renderDutchPart("dutch_crossing_boom_right_" + length, texture, pos, yawDegrees, DUTCH_ARM_DEGREES * lowered, DUTCH_RIGHT_AXLE_Z, light);
        }
    }

    private static String getDutchTexture(int lamp) {
        return DUTCH_TEXTURES[lamp >= 0 && lamp < DUTCH_TEXTURES.length ? lamp : 0];
    }

    private static void renderDutchPart(String model, String texture, BlockPos pos, float yawDegrees, float armDegrees, double axleZ, int light) {
        final StoredMatrixTransformations transformations = new StoredMatrixTransformations(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        transformations.add(holder -> {
            holder.rotateYDegrees(yawDegrees);
            if (armDegrees != 0) {
                holder.translate(0, DUTCH_AXLE_Y, axleZ);
                holder.rotateXDegrees(armDegrees);
                holder.translate(0, -DUTCH_AXLE_Y, -axleZ);
            }
            holder.rotateXDegrees(180);
        });
        ObjBlockModel.signal(model, texture).render(transformations, light);
    }

    @Override
    public boolean rendersOutsideBoundingBox2(T blockEntity) {
        return true;
    }

    @Override
    public int getRenderDistance2() {
        return MagicBlockEntityRenderDistance.blocks();
    }
}
