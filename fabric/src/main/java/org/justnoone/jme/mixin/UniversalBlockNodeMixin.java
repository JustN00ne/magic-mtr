package org.justnoone.jme.mixin;

import org.justnoone.jme.universal.BlockUniversalNode;
import org.mtr.mapping.holder.BlockPos;
import org.mtr.mapping.holder.ServerWorld;
import org.mtr.mod.block.BlockNode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * When MTR removes the rails of a node position, a universal node there is no longer connected.
 */
@Mixin(value = BlockNode.class, remap = false)
public class UniversalBlockNodeMixin {

    @Inject(method = "resetRailNode", at = @At("TAIL"), remap = false)
    private static void jme$resetUniversalNode(ServerWorld serverWorld, BlockPos blockPos, CallbackInfo ci) {
        final BlockUniversalNode.BlockEntity node = BlockUniversalNode.at((net.minecraft.world.World) serverWorld.data, (net.minecraft.util.math.BlockPos) blockPos.data);
        if (node != null) {
            node.setConnected(false);
        }
    }
}
