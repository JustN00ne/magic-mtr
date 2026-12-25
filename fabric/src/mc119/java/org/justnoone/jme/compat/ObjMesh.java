package org.justnoone.jme.compat;

import net.minecraft.client.util.math.MatrixStack;

/**
 * Only used on Minecraft 1.16.5 (see its version of this class): here MTR draws OBJ models itself.
 */
public final class ObjMesh {

    public ObjMesh(float[] quads, String texture) {
        throw new UnsupportedOperationException("MTR draws OBJ models on this Minecraft version");
    }

    public void draw(MatrixStack.Entry entry, int light) {
    }

    public void close() {
    }
}
