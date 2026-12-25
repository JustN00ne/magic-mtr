package org.justnoone.jme.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;
import org.justnoone.jme.compat.ObjMesh;
import org.mtr.mapping.holder.Vector3d;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.mapper.OptimizedRenderer;
import org.mtr.mod.render.StoredMatrixTransformations;

import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Draws MAGIC's OBJ models on Minecraft 1.16.5, where MTR has no OBJ support (its loader returns no parts there, so
 * every block drawn with {@link ObjBlockModel} would be invisible). On later versions MTR draws them and this is unused.
 */
final class ObjMeshRenderer {

    static final boolean NEEDED = !OptimizedRenderer.hasOptimizedRendering();

    /**
     * x, y, z, u, v and the normal of a vertex, as {@link ObjMesh} takes them.
     */
    private static final int VERTEX_SIZE = 8;

    private static final List<Call> CALLS = new ArrayList<>();
    private static final Queue<ObjMesh> UNUSED = new ConcurrentLinkedQueue<>();

    static {
        if (NEEDED) {
            WorldRenderEvents.BEFORE_DEBUG_RENDER.register(ObjMeshRenderer::render);
        }
    }

    private ObjMeshRenderer() {
    }

    /**
     * Draws a model later in this frame, after the block entities.
     */
    static void queue(ObjMesh mesh, StoredMatrixTransformations transformations, int light) {
        CALLS.add(new Call(mesh, transformations, light));
    }

    /**
     * Frees a mesh at the next frame (resource reloads may run on another thread).
     */
    static void discard(ObjMesh mesh) {
        UNUSED.add(mesh);
    }

    private static void render(WorldRenderContext context) {
        final MatrixStack matrices = context.matrixStack();
        if (matrices != null && !CALLS.isEmpty()) {
            final Vec3d camera = context.camera().getPos();
            final Vector3d offset = new Vector3d(camera.x, camera.y, camera.z);
            GraphicsHolder.createInstanceSafe(matrices, MinecraftClient.getInstance().getBufferBuilders().getEntityVertexConsumers(), graphicsHolder -> {
                for (final Call call : CALLS) {
                    call.transformations.transform(graphicsHolder, offset);
                    call.mesh.draw(matrices.peek(), call.light);
                    graphicsHolder.pop();
                }
            });
        }
        CALLS.clear();
        ObjMesh unused;
        while ((unused = UNUSED.poll()) != null) {
            unused.close();
        }
    }

    /**
     * Reads the faces of an OBJ as quads (a triangle repeats its last vertex). As MTR's own loader does, the mesh is
     * turned 180 degrees about X, which the block renderers undo.
     */
    static float[] readQuads(String obj, double offsetX) {
        final List<float[]> positions = new ArrayList<>();
        final List<float[]> textures = new ArrayList<>();
        final List<float[]> normals = new ArrayList<>();
        final List<String[]> faces = new ArrayList<>();
        for (final String line : obj.split("\n")) {
            final String[] parts = line.trim().split("\\s+");
            switch (parts[0]) {
                case "v":
                    positions.add(new float[]{(float) (Float.parseFloat(parts[1]) + offsetX), -Float.parseFloat(parts[2]), -Float.parseFloat(parts[3])});
                    break;
                case "vt":
                    textures.add(new float[]{Float.parseFloat(parts[1]), Float.parseFloat(parts[2])});
                    break;
                case "vn":
                    normals.add(new float[]{Float.parseFloat(parts[1]), -Float.parseFloat(parts[2]), -Float.parseFloat(parts[3])});
                    break;
                case "f":
                    if (parts.length == 4 || parts.length == 5) {
                        faces.add(parts);
                    }
                    break;
                default:
                    break;
            }
        }
        final float[] quads = new float[faces.size() * 4 * VERTEX_SIZE];
        int index = 0;
        for (final String[] face : faces) {
            final float[] faceNormal = normal(get(positions, face[1], 0), get(positions, face[2], 0), get(positions, face[3], 0));
            for (int i = 1; i <= 4; i++) {
                final String vertex = face[Math.min(i, face.length - 1)];
                final float[] position = get(positions, vertex, 0);
                final float[] texture = get(textures, vertex, 1);
                final float[] vertexNormal = get(normals, vertex, 2);
                final float[] normal = vertexNormal == null ? faceNormal : vertexNormal;
                quads[index++] = position[0];
                quads[index++] = position[1];
                quads[index++] = position[2];
                quads[index++] = texture == null ? 0 : texture[0];
                quads[index++] = texture == null ? 0 : texture[1];
                quads[index++] = normal[0];
                quads[index++] = normal[1];
                quads[index++] = normal[2];
            }
        }
        return quads;
    }

    /**
     * @param part 0 for the position, 1 for the texture coordinates, 2 for the normal of {@code v/vt/vn}
     */
    private static float[] get(List<float[]> values, String vertex, int part) {
        final String[] indices = vertex.split("/");
        if (part >= indices.length || indices[part].isEmpty()) {
            return null;
        }
        final int index = Integer.parseInt(indices[part]);
        return values.get(index < 0 ? values.size() + index : index - 1);
    }

    private static float[] normal(float[] a, float[] b, float[] c) {
        final float x1 = b[0] - a[0], y1 = b[1] - a[1], z1 = b[2] - a[2];
        final float x2 = c[0] - a[0], y2 = c[1] - a[1], z2 = c[2] - a[2];
        final float x = y1 * z2 - z1 * y2, y = z1 * x2 - x1 * z2, z = x1 * y2 - y1 * x2;
        final float length = (float) Math.sqrt(x * x + y * y + z * z);
        return length == 0 ? new float[]{0, 1, 0} : new float[]{x / length, y / length, z / length};
    }

    private static final class Call {

        private final ObjMesh mesh;
        private final StoredMatrixTransformations transformations;
        private final int light;

        private Call(ObjMesh mesh, StoredMatrixTransformations transformations, int light) {
            this.mesh = mesh;
            this.transformations = transformations;
            this.light = light;
        }
    }
}
