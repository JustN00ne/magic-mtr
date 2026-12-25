/*
 * Universal rails. Licence notices: THIRD_PARTY_NOTICES (in the jar).
 */
package org.justnoone.jme.client.render;

import org.justnoone.jme.Jme;
import org.justnoone.jme.client.UniversalNodePreview;
import org.justnoone.jme.compat.McCompat;
import org.justnoone.jme.universal.BlockUniversalNode;
import org.mtr.mapping.holder.BlockPos;
import org.mtr.mapping.holder.Vector3d;
import org.mtr.mapping.mapper.BlockEntityRenderer;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mod.render.StoredMatrixTransformations;

/**
 * Draws a universal node: a sleeper turned to the node's direction (spinning while its direction is free) and tilted
 * with its pitch and roll. A node with rails shows only a small marker, and only to a player holding an item of MTR or MAGIC.
 */
public class RenderUniversalNode extends BlockEntityRenderer<BlockUniversalNode.BlockEntity> {

    public RenderUniversalNode(Argument argument) {
        super(argument);
    }

    @Override
    public void render(BlockUniversalNode.BlockEntity node, float tickDelta, GraphicsHolder graphicsHolder, int light, int overlay) {
        final boolean connected = node.isConnected();
        if (connected && !isHoldingRailwayItem()) {
            return;
        }
        final BlockPos pos = node.getPos2();
        final boolean previewed = UniversalNodePreview.isPreviewed(pos.data);
        final double yawRadians = !connected && !node.isDirectionBonded() && !previewed
                ? -(System.currentTimeMillis() % 2000L) / 2000.0 * Math.PI * 2
                : -Math.toRadians(node.getDirectionDegrees()) + Math.PI / 2;
        final float pitch = (float) node.getPitchDegrees();
        final float roll = (float) node.getRollDegrees();
        final StoredMatrixTransformations transformations = new StoredMatrixTransformations(
                pos.getX() + 0.5 + node.getOffsetX(), pos.getY() + node.getOffsetY(), pos.getZ() + 0.5 + node.getOffsetZ());
        transformations.add(holder -> {
            holder.rotateYDegrees((float) Math.toDegrees(yawRadians));
            if (roll != 0) {
                holder.rotateZDegrees(-roll);
            }
            if (pitch != 0) {
                holder.rotateXDegrees(-pitch);
            }
            // As MTR's eye candy: its OBJ meshes are turned upside down (180 degrees about X) to match vehicle space.
            holder.rotateXDegrees(180);
        });
        if (connected) {
            ObjBlockModel.UNIVERSAL_NODE_CONNECTED.render(transformations, light);
        } else {
            ObjBlockModel.UNIVERSAL_NODE_WOOD.render(transformations, light);
            ObjBlockModel.UNIVERSAL_NODE_METAL.render(transformations, light);
        }
    }

    /**
     * Any item or block of MTR or MAGIC, in either hand.
     */
    private static boolean isHoldingRailwayItem() {
        final net.minecraft.client.MinecraftClient client = net.minecraft.client.MinecraftClient.getInstance();
        return client.player != null && (isRailwayItem(client.player.getMainHandStack()) || isRailwayItem(client.player.getOffHandStack()));
    }

    private static boolean isRailwayItem(net.minecraft.item.ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        final String namespace = McCompat.getItemId(stack.getItem()).getNamespace();
        return namespace.equals("mtr") || namespace.equals(Jme.MOD_ID);
    }

    @Override
    public boolean rendersOutsideBoundingBox2(BlockUniversalNode.BlockEntity node) {
        return node.hasOffset();
    }

    @Override
    public int getRenderDistance2() {
        return MagicBlockEntityRenderDistance.blocks();
    }

    @Override
    public boolean isInRenderDistance(BlockUniversalNode.BlockEntity node, Vector3d cameraPos) {
        return MagicBlockEntityRenderDistance.isInRenderDistance(node.getPos2(), cameraPos);
    }
}
