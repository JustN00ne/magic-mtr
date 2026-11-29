package org.justnoone.jme.mixin;

import org.justnoone.jme.rail.FangSuRails;
import org.justnoone.jme.rail.MagicRailConstants;
import org.mtr.core.data.Rail;
import org.mtr.mapping.holder.Hand;
import org.mtr.mapping.holder.ItemStack;
import org.mtr.mapping.holder.PlayerEntity;
import org.mtr.mapping.holder.ServerWorld;
import org.mtr.mod.data.RailType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

/**
 * MAGIC connector settings on rails FangSu connects to its multi-direction nodes (see {@link FangSuRails}). Applied only
 * when FangSu is installed ({@code @Pseudo}); every injector is optional, so another FangSu version that changes these
 * methods just turns this off instead of crashing. FangSu's node positions are Minecraft {@code BlockPos} objects,
 * taken as {@code Object} here so no Minecraft name is involved.
 */
@Pseudo
@Mixin(targets = "com.fangsu.util.NodeConnector", remap = false)
public abstract class FangSuNodeConnectorMixin {

    private static final ThreadLocal<ItemStack> JME_CONNECTOR = new ThreadLocal<>();

    /** The connector in the player's hand, if it is a MAGIC connector. */
    @Inject(method = "createAndSendRail", at = @At("HEAD"), remap = false, require = 0)
    private static void jme$captureConnector(ServerWorld world, @Coerce Object posStart, double angleStart, @Coerce Object posEnd, double angleEnd,
                                             RailType railType, boolean oneWay, UUID playerId, CallbackInfoReturnable<Boolean> cir) {
        JME_CONNECTOR.remove();
        try {
            final PlayerEntity player = world == null || playerId == null ? null : world.getPlayerByUuid(playerId);
            if (player != null) {
                final ItemStack stack = player.getStackInHand(Hand.MAIN_HAND);
                if (MagicRailConstants.isUniversalConnector(stack)) {
                    JME_CONNECTOR.set(stack);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** The rail FangSu is about to send, with the connector's speed and style. */
    @ModifyArg(method = "createAndSendRail", remap = false, require = 0, index = 1,
            at = @At(value = "INVOKE", remap = false, target = "Lorg/mtr/mod/packet/PacketUpdateData;sendDirectlyToServerRail(Lorg/mtr/mapping/holder/ServerWorld;Lorg/mtr/core/data/Rail;)V"))
    private static Rail jme$applyConnector(Rail rail) {
        final ItemStack stack = JME_CONNECTOR.get();
        return stack == null ? rail : FangSuRails.apply(rail, stack);
    }

    @Inject(method = "createAndSendRail", at = @At("RETURN"), remap = false, require = 0)
    private static void jme$clearConnector(ServerWorld world, @Coerce Object posStart, double angleStart, @Coerce Object posEnd, double angleEnd,
                                           RailType railType, boolean oneWay, UUID playerId, CallbackInfoReturnable<Boolean> cir) {
        JME_CONNECTOR.remove();
    }
}
