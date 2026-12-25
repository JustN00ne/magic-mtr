package org.justnoone.jme.client.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Item;
import org.justnoone.jme.block.BlockStationEntrance;
import org.justnoone.jme.block.ModBlocks;
import org.mtr.mapping.holder.BlockPos;
import org.mtr.mapping.holder.Vector3d;
import org.mtr.mapping.mapper.BlockEntityRenderer;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mod.render.StoredMatrixTransformations;

/**
 * Draws Station Entrance blocks to a player holding one, and nothing to anybody else.
 */
public class RenderStationEntrance extends BlockEntityRenderer<BlockStationEntrance.BlockEntity> {

    public RenderStationEntrance(Argument argument) {
        super(argument);
    }

    @Override
    public void render(BlockStationEntrance.BlockEntity entrance, float tickDelta, GraphicsHolder graphicsHolder, int light, int overlay) {
        final MinecraftClient client = MinecraftClient.getInstance();
        final Item item = ModBlocks.STATION_ENTRANCE_BLOCK.get().data.asItem();
        if (client.player == null || client.player.getMainHandStack().getItem() != item && client.player.getOffHandStack().getItem() != item) {
            return;
        }
        final BlockPos pos = entrance.getPos2();
        final StoredMatrixTransformations transformations = new StoredMatrixTransformations(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        // As MTR's eye candy: its OBJ meshes are turned upside down (180 degrees about X) to match vehicle space.
        transformations.add(holder -> holder.rotateXDegrees(180));
        ObjBlockModel.STATION_ENTRANCE.render(transformations, GraphicsHolder.getDefaultLight());
    }

    @Override
    public int getRenderDistance2() {
        return MagicBlockEntityRenderDistance.blocks();
    }

    @Override
    public boolean isInRenderDistance(BlockStationEntrance.BlockEntity entrance, Vector3d cameraPos) {
        return MagicBlockEntityRenderDistance.isInRenderDistance(entrance.getPos2(), cameraPos);
    }
}
