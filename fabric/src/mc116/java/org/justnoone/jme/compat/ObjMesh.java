package org.justnoone.jme.compat;

import com.google.common.collect.ImmutableList;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

/**
 * An OBJ model kept on the graphics card, for Minecraft 1.16.5, where MTR cannot draw OBJ models.
 */
public final class ObjMesh {

    private static final int QUADS = 7;
    private static final int OVERLAY_TEXTURE_UNIT = 33985;
    private static final int LIGHT_TEXTURE_UNIT = 33986;

    /**
     * Without light and overlay: these are the same for the whole model, and set when it is drawn.
     */
    private static final VertexFormat FORMAT = new VertexFormat(ImmutableList.of(
            VertexFormats.POSITION_ELEMENT, VertexFormats.TEXTURE_0_ELEMENT, VertexFormats.NORMAL_ELEMENT, VertexFormats.PADDING_ELEMENT));

    private final RenderLayer layer;
    private final VertexBuffer buffer = new VertexBuffer(FORMAT);

    /**
     * @param quads x, y, z, u, v and the normal of every vertex
     */
    public ObjMesh(float[] quads, String texture) {
        layer = RenderLayer.getEntityCutoutNoCull(new Identifier(texture));
        final BufferBuilder builder = new BufferBuilder(Math.max(256, quads.length));
        builder.begin(QUADS, FORMAT);
        for (int i = 0; i < quads.length; i += 8) {
            builder.vertex(quads[i], quads[i + 1], quads[i + 2]).texture(quads[i + 3], quads[i + 4]).normal(quads[i + 5], quads[i + 6], quads[i + 7]).next();
        }
        builder.end();
        buffer.upload(builder);
    }

    public void draw(MatrixStack.Entry entry, int light) {
        layer.startDrawing();
        RenderSystem.color4f(1, 1, 1, 1);
        RenderSystem.glMultiTexCoord2f(OVERLAY_TEXTURE_UNIT, 0, 10);
        RenderSystem.glMultiTexCoord2f(LIGHT_TEXTURE_UNIT, light & 0xFFFF, light >> 16 & 0xFFFF);
        buffer.bind();
        FORMAT.startDrawing(0);
        buffer.draw(entry.getModel(), QUADS);
        VertexBuffer.unbind();
        FORMAT.endDrawing();
        layer.endDrawing();
    }

    public void close() {
        buffer.close();
    }
}
