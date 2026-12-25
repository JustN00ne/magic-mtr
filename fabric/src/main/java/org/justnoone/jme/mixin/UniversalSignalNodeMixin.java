package org.justnoone.jme.mixin;

import org.justnoone.jme.universal.BlockUniversalNode;
import org.mtr.mod.block.BlockNode;
import org.mtr.mod.render.RenderSignalBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Signals (MTR's, and MAGIC's which ask MTR) look for the rail node nearest to them. MTR only takes its own nodes, so
 * one next to a universal node stayed dark or followed another track: universal nodes count too.
 */
@Mixin(value = RenderSignalBase.class, remap = false)
public class UniversalSignalNodeMixin {

    @Redirect(method = "getNodePos", at = @At(value = "CONSTANT", args = "classValue=org/mtr/mod/block/BlockNode"), remap = false)
    private static boolean jme$isAnyNode(Object block, Class<?> nodeClass) {
        return block instanceof BlockNode || block instanceof BlockUniversalNode;
    }
}
