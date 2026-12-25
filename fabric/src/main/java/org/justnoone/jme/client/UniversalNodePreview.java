/*
 * Universal rails. Licence notices: THIRD_PARTY_NOTICES (in the jar).
 */
package org.justnoone.jme.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.justnoone.jme.client.screen.MagicUiStyle;
import org.justnoone.jme.compat.McClientCompat;
import org.justnoone.jme.universal.BlockUniversalNode;
import org.justnoone.jme.universal.NodeConnector;
import org.mtr.core.data.Position;
import org.mtr.core.data.Rail;
import org.mtr.core.tool.Vector;
import org.mtr.mapping.holder.CompoundTag;
import org.mtr.mod.Init;
import org.mtr.mod.client.MinecraftClientData;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * While a universal node's screen is open: the node stands as it is being set up, and lines show where its rails would
 * run. Only on this client, until the settings are saved; {@link #cancel} puts the node back.
 */
public final class UniversalNodePreview {

    private static final double STEP = 0.5;
    private static final int MAX_POINTS = 512;
    /**
     * The lines run a little above the rails, so these do not hide them.
     */
    private static final double HEIGHT = 0.15;

    @Nullable
    private static BlockPos position;
    @Nullable
    private static CompoundTag original;
    private static final List<List<Vec3d>> PATHS = new ArrayList<>();
    private static int impossibleRails;

    private UniversalNodePreview() {
    }

    public static void register() {
        WorldRenderEvents.AFTER_ENTITIES.register(UniversalNodePreview::render);
    }

    public static boolean isPreviewed(BlockPos pos) {
        return position != null && position.equals(pos);
    }

    /**
     * How many of the node's rails cannot be made with the previewed settings (saving keeps those as they are).
     */
    public static int getImpossibleRails() {
        return impossibleRails;
    }

    /**
     * Shows the node with these settings.
     */
    public static void show(BlockPos pos, double direction, double offsetX, double offsetY, double offsetZ, double pitch, double roll, boolean superelevation, double halfGauge) {
        final BlockUniversalNode.BlockEntity node = nodeAt(pos);
        if (node == null) {
            return;
        }
        if (!isPreviewed(pos)) {
            cancel();
            position = pos;
            original = node.snapshot();
        }
        node.preview(direction, offsetX, offsetY, offsetZ, pitch, roll, superelevation, halfGauge);
        updatePaths(pos);
    }

    /**
     * Ends the preview and puts the node back as it was.
     */
    public static void cancel() {
        if (position != null && original != null) {
            final BlockUniversalNode.BlockEntity node = nodeAt(position);
            if (node != null) {
                node.restore(original);
            }
        }
        keep();
    }

    /**
     * Ends the preview after saving: the node stays as shown until the server sends it.
     */
    public static void keep() {
        position = null;
        original = null;
        PATHS.clear();
        impossibleRails = 0;
    }

    @Nullable
    private static BlockUniversalNode.BlockEntity nodeAt(BlockPos pos) {
        final MinecraftClient client = MinecraftClient.getInstance();
        return client.world == null ? null : BlockUniversalNode.at(client.world, pos);
    }

    private static void updatePaths(BlockPos pos) {
        PATHS.clear();
        impossibleRails = 0;
        final MinecraftClient client = MinecraftClient.getInstance();
        final Map<Position, Rail> connections = MinecraftClientData.getInstance().positionsToRail.get(Init.blockPosToPosition(new org.mtr.mapping.holder.BlockPos(pos)));
        if (connections == null || client.world == null) {
            return;
        }
        new ArrayList<>(connections.entrySet()).forEach(entry -> {
            final Rail rail = NodeConnector.previewRail(client.world, pos, entry.getKey(), entry.getValue());
            if (rail == null) {
                impossibleRails++;
            } else {
                PATHS.add(sample(rail));
            }
        });
    }

    private static List<Vec3d> sample(Rail rail) {
        final List<Vec3d> points = new ArrayList<>();
        final double length = rail.railMath.getLength();
        final int steps = (int) Math.max(1, Math.min(MAX_POINTS, Math.ceil(length / STEP)));
        for (int i = 0; i <= steps; i++) {
            final Vector point = rail.railMath.getPosition(length * i / steps, false);
            points.add(new Vec3d(point.x, point.y + HEIGHT, point.z));
        }
        return points;
    }

    private static void render(WorldRenderContext context) {
        final MatrixStack matrices = context.matrixStack();
        if (PATHS.isEmpty() || matrices == null) {
            return;
        }
        final MinecraftClient client = MinecraftClient.getInstance();
        final Vec3d camera = context.camera().getPos();
        final VertexConsumerProvider.Immediate immediate = client.getBufferBuilders().getEntityVertexConsumers();
        final VertexConsumer lines = immediate.getBuffer(RenderLayer.getLines());
        matrices.push();
        matrices.translate(-camera.x, -camera.y, -camera.z);
        for (final List<Vec3d> path : PATHS) {
            for (int i = 1; i < path.size(); i++) {
                // The middle of the track, and both rails.
                line(matrices, lines, path.get(i - 1), path.get(i), 0, MagicUiStyle.ACCENT_RGB);
                line(matrices, lines, path.get(i - 1), path.get(i), BlockUniversalNode.BlockEntity.DEFAULT_HALF_GAUGE, 0xFFFFFF);
                line(matrices, lines, path.get(i - 1), path.get(i), -BlockUniversalNode.BlockEntity.DEFAULT_HALF_GAUGE, 0xFFFFFF);
            }
        }
        matrices.pop();
        immediate.draw(RenderLayer.getLines());
    }

    private static void line(MatrixStack matrices, VertexConsumer lines, Vec3d from, Vec3d to, double sideways, int color) {
        final Vec3d delta = to.subtract(from);
        final double length = delta.length();
        final double horizontal = Math.hypot(delta.x, delta.z);
        if (length < 1E-4) {
            return;
        }
        final double shiftX = horizontal < 1E-4 ? 0 : -delta.z / horizontal * sideways;
        final double shiftZ = horizontal < 1E-4 ? 0 : delta.x / horizontal * sideways;
        final float nx = (float) (delta.x / length), ny = (float) (delta.y / length), nz = (float) (delta.z / length);
        final float red = ((color >> 16) & 0xFF) / 255F, green = ((color >> 8) & 0xFF) / 255F, blue = (color & 0xFF) / 255F;
        final MatrixStack.Entry entry = matrices.peek();
        McClientCompat.lineVertex(lines, entry, (float) (from.x + shiftX), (float) from.y, (float) (from.z + shiftZ), red, green, blue, 1, nx, ny, nz);
        McClientCompat.lineVertex(lines, entry, (float) (to.x + shiftX), (float) to.y, (float) (to.z + shiftZ), red, green, blue, 1, nx, ny, nz);
    }
}
