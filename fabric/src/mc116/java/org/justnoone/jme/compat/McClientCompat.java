package org.justnoone.jme.compat;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendereregistry.v1.EntityRendererRegistry;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3f;
import org.justnoone.jme.client.render.AxleCounterModel;
import org.justnoone.jme.entity.AxleCounterEntity;
import org.justnoone.jme.entity.ModEntities;

import java.util.UUID;

/**
 * Client-side Minecraft API calls that changed between the supported versions (this copy: 1.16.x).
 */
public final class McClientCompat {

    private McClientCompat() {
    }

    public static void registerAxleCounter() {
        EntityRendererRegistry.INSTANCE.register(ModEntities.AXLE_COUNTER, (dispatcher, context) -> new AxleCounterRenderer(dispatcher));
        // Spawns the counters the server announces with AxleCounterEntityBase#createSpawnPacket.
        ClientPlayNetworking.registerGlobalReceiver(AxleCounterEntityBase.SPAWN_PACKET_ID, (client, handler, packetByteBuf, responseSender) -> {
            final int id = packetByteBuf.readVarInt();
            final UUID uuid = packetByteBuf.readUuid();
            final double x = packetByteBuf.readDouble();
            final double y = packetByteBuf.readDouble();
            final double z = packetByteBuf.readDouble();
            final float yaw = packetByteBuf.readFloat();
            final float pitch = packetByteBuf.readFloat();
            client.execute(() -> {
                final ClientWorld world = client.world;
                if (world == null) {
                    return;
                }
                final AxleCounterEntity counter = new AxleCounterEntity(ModEntities.AXLE_COUNTER, world);
                counter.updateTrackedPosition(x, y, z);
                counter.refreshPositionAndAngles(x, y, z, yaw, pitch);
                counter.setEntityId(id);
                counter.setUuid(uuid);
                world.addEntity(id, counter);
            });
        });
    }

    public static void rotateYawPitch(MatrixStack matrices, float yawDegrees, float pitchDegrees) {
        matrices.multiply(Vec3f.POSITIVE_Y.getDegreesQuaternion(yawDegrees));
        matrices.multiply(Vec3f.POSITIVE_X.getDegreesQuaternion(pitchDegrees));
    }

    /** Rotates by {@code degrees} (right-hand rule) around the given axis; the axis does not need to be normalized. */
    public static void rotateAroundAxis(MatrixStack matrices, float axisX, float axisY, float axisZ, float degrees) {
        final Vec3f axis = new Vec3f(axisX, axisY, axisZ);
        if (!axis.normalize()) {
            return;
        }
        matrices.multiply(axis.getDegreesQuaternion(degrees));
    }

    public static void entityVertex(VertexConsumer consumer, MatrixStack.Entry entry, float x, float y, float z, float u, float v, int overlay, int light, float nx, float ny, float nz) {
        consumer.vertex(entry.getModel(), x, y, z).color(255, 255, 255, 255).texture(u, v).overlay(overlay).light(light).normal(entry.getNormal(), nx, ny, nz).next();
    }

    public static void lineVertex(VertexConsumer consumer, MatrixStack.Entry entry, float x, float y, float z, float red, float green, float blue, float alpha, float nx, float ny, float nz) {
        // 1.16 lines have no normals.
        consumer.vertex(entry.getModel(), x, y, z).color(red, green, blue, alpha).next();
    }

    /**
     * Draws the counter with {@link AxleCounterModel}.
     */
    private static final class AxleCounterRenderer extends EntityRenderer<AxleCounterEntity> {

        private AxleCounterRenderer(EntityRenderDispatcher dispatcher) {
            super(dispatcher);
            shadowRadius = 0;
        }

        @Override
        public void render(AxleCounterEntity entity, float yaw, float tickDelta, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light) {
            AxleCounterModel.render(entity, tickDelta, matrices, vertexConsumers, light);
            super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
        }

        @Override
        public Identifier getTexture(AxleCounterEntity entity) {
            return AxleCounterModel.TEXTURE;
        }
    }

    /** Sends a command (without the leading slash) to the server, as if typed in chat. */
    public static void sendServerCommand(String command) {
        final net.minecraft.client.MinecraftClient client = net.minecraft.client.MinecraftClient.getInstance();
        if (client.player != null) {
            client.player.sendChatMessage("/" + command);
        }
    }

    /** The texture that stands for a block in a flat drawing (that of its particles), in the block atlas. */
    public static net.minecraft.client.texture.Sprite getBlockSprite(net.minecraft.block.BlockState state) {
        return net.minecraft.client.MinecraftClient.getInstance().getBlockRenderManager().getModels().getSprite(state);
    }
}
