package org.justnoone.jme.compat;

import net.minecraft.block.Block;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.registry.Registries;

/**
 * Minecraft API calls used by MAGIC's AI passengers that changed between the supported versions (this copy: 1.19.4+).
 */
public final class PassengerCompat {

    private PassengerCompat() {
    }

    public static Identifier blockId(Block block) {
        return Registries.BLOCK.getId(block);
    }

    public static int viewDistanceChunks(MinecraftClient client) {
        return client.options.getViewDistance().getValue();
    }

    public static double fovDegrees(MinecraftClient client) {
        return client.options.getFov().getValue();
    }

    public static PlayerEntityModel<AbstractClientPlayerEntity> playerModel(MinecraftClient client, boolean slim) {
        final PlayerEntityModel<AbstractClientPlayerEntity> model = new PlayerEntityModel<>(client.getEntityModelLoader().getModelPart(slim ? EntityModelLayers.PLAYER_SLIM : EntityModelLayers.PLAYER), slim);
        model.child = false;
        return model;
    }

    public static ModelPart hat(PlayerEntityModel<?> model) {
        return model.hat;
    }

    public static ModelPart body(PlayerEntityModel<?> model) {
        return model.body;
    }

    /** Copies the pivot and rotation of {@code from} to {@code to}. */
    public static void copyTransform(ModelPart from, ModelPart to) {
        to.copyTransform(from);
    }

    /** Draws a name tag (a see-through backing first, then the text) at the matrices' origin. */
    public static void drawNameTag(TextRenderer textRenderer, String name, float x, MatrixStack matrices, VertexConsumerProvider consumers, int backgroundColor, int light) {
        final org.joml.Matrix4f matrix = matrices.peek().getPositionMatrix();
        textRenderer.draw(name, x, 0.0F, 553648127, false, matrix, consumers, TextRenderer.TextLayerType.SEE_THROUGH, backgroundColor, light);
        textRenderer.draw(name, x, 0.0F, -1, false, matrix, consumers, TextRenderer.TextLayerType.NORMAL, 0, light);
    }
    public static int entityId(net.minecraft.entity.Entity entity) {
        return entity.getId();
    }

    public static float yaw(net.minecraft.entity.Entity entity) {
        return entity.getYaw();
    }

    public static float pitch(net.minecraft.entity.Entity entity) {
        return entity.getPitch();
    }

    public static int pixelColor(net.minecraft.client.texture.NativeImage image, int x, int y) {
        return image.getColor(x, y);
    }
}
