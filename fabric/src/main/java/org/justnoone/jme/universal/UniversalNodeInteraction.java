package org.justnoone.jme.universal;

import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;

import java.util.function.Consumer;

/**
 * MTR's brush on a universal node opens the node's screen (handled on both sides, so the brush's own action never runs).
 */
public final class UniversalNodeInteraction {

    private static Consumer<net.minecraft.util.math.BlockPos> screenOpener = pos -> {
    };

    private UniversalNodeInteraction() {
    }

    /**
     * Set by the client: opens the node's screen.
     */
    public static void setScreenOpener(Consumer<net.minecraft.util.math.BlockPos> opener) {
        screenOpener = opener;
    }

    public static void register() {
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            final net.minecraft.util.math.BlockPos pos = hitResult.getBlockPos();
            if (hand != Hand.MAIN_HAND || !(player.getStackInHand(hand).getItem() instanceof org.mtr.mod.item.ItemBrush) || !BlockUniversalNode.isUniversalNode(world, pos)) {
                return ActionResult.PASS;
            }
            if (world.isClient()) {
                screenOpener.accept(pos);
            }
            return ActionResult.success(world.isClient());
        });
    }
}
