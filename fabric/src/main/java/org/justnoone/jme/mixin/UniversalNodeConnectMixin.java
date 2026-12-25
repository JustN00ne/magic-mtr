/*
 * Universal rails. Licence notices: THIRD_PARTY_NOTICES (in the jar).
 */
package org.justnoone.jme.mixin;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.justnoone.jme.rail.MagicRailConstants;
import org.justnoone.jme.rail.universal.FreeAngle;
import org.justnoone.jme.universal.BlockUniversalNode;
import org.justnoone.jme.universal.NodeConnector;
import org.mtr.core.data.Position;
import org.mtr.core.data.TransportMode;
import org.mtr.core.data.TwoPositionsBase;
import org.mtr.core.tool.Angle;
import org.mtr.mapping.holder.BlockPos;
import org.mtr.mapping.holder.BlockState;
import org.mtr.mapping.holder.CompoundTag;
import org.mtr.mapping.holder.ItemStack;
import org.mtr.mapping.holder.ItemUsageContext;
import org.mtr.mapping.holder.ServerPlayerEntity;
import org.mtr.mapping.holder.ServerWorld;
import org.mtr.mapping.holder.World;
import org.mtr.mod.Init;
import org.mtr.mod.block.BlockNode;
import org.mtr.mod.data.RailType;
import org.mtr.mod.generated.lang.TranslationProvider;
import org.mtr.mod.item.ItemNodeModifierBase;
import org.mtr.mod.item.ItemNodeModifierSelectableBlockBase;
import org.mtr.mod.item.ItemRailModifier;
import org.mtr.mod.item.ItemSignalModifier;
import org.mtr.mod.packet.PacketDeleteData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * MTR's rail connectors (and rail removers, signal and other node tools) on universal nodes. MTR only accepts its own
 * nodes, whose 16 directions it reads from the block state; for a universal node the rail's directions come from the
 * node instead: its bound direction, or for an unbound node straight towards the other end (or the widest arc from a
 * bound end).
 */
@Mixin(value = ItemNodeModifierBase.class, remap = false)
public abstract class UniversalNodeConnectMixin {

    private static final Logger JME_LOGGER = LogManager.getLogger("MAGIC");
    private static final Method JME_ON_CONNECT = jme$findOnConnect();

    @Shadow(remap = false)
    @Final
    protected boolean isConnector;

    @Shadow(remap = false)
    protected abstract void onRemove(World world, BlockPos posStart, BlockPos posEnd, ServerPlayerEntity player);

    @Inject(method = "clickCondition", at = @At("HEAD"), cancellable = true, remap = false)
    private void jme$universalClickCondition(ItemUsageContext context, CallbackInfoReturnable<Boolean> cir) {
        if (BlockUniversalNode.isUniversalNode((net.minecraft.world.World) context.getWorld().data, (net.minecraft.util.math.BlockPos) context.getBlockPos().data)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "onStartClick", at = @At("HEAD"), cancellable = true, remap = false)
    private void jme$universalStartClick(ItemUsageContext context, CompoundTag compoundTag, CallbackInfo ci) {
        if (BlockUniversalNode.isUniversalNode((net.minecraft.world.World) context.getWorld().data, (net.minecraft.util.math.BlockPos) context.getBlockPos().data)) {
            compoundTag.putString("transport_mode", TransportMode.TRAIN.toString());
            ci.cancel();
        }
    }

    @Inject(method = "onEndClick", at = @At("HEAD"), cancellable = true, remap = false)
    private void jme$universalEndClick(ItemUsageContext context, BlockPos posEnd, CompoundTag compoundTag, CallbackInfo ci) {
        final net.minecraft.world.World world = (net.minecraft.world.World) context.getWorld().data;
        if (world == null || world.isClient()) {
            return;
        }
        final org.mtr.mapping.holder.PlayerEntity player = context.getPlayer();
        if (player == null || !ServerPlayerEntity.isInstance(player)) {
            return;
        }
        final ServerPlayerEntity serverPlayer = ServerPlayerEntity.cast(player);
        final net.minecraft.util.math.BlockPos start = (net.minecraft.util.math.BlockPos) context.getBlockPos().data;
        final net.minecraft.util.math.BlockPos end = (net.minecraft.util.math.BlockPos) posEnd.data;
        if (start.equals(end)) {
            return;
        }
        final boolean startIsNode = BlockUniversalNode.isUniversalNode(world, start);
        final boolean endIsNode = BlockUniversalNode.isUniversalNode(world, end);
        if (!startIsNode && !endIsNode) {
            return;
        }
        final Object item = ((net.minecraft.item.ItemStack) context.getStack().data).getItem();
        final ServerWorld serverWorld = new ServerWorld((net.minecraft.server.world.ServerWorld) world);
        if (item instanceof ItemRailModifier) {
            if (isConnector) {
                jme$connect(world, serverWorld, start, end, (ItemRailModifier) item, context.getStack(), serverPlayer);
            } else {
                final Position p1 = Init.blockPosToPosition(new BlockPos(start));
                final Position p2 = Init.blockPosToPosition(new BlockPos(end));
                PacketDeleteData.sendDirectlyToServerRailId(serverWorld, TwoPositionsBase.getHexId(p1, p2));
            }
            ci.cancel();
        } else if (item instanceof ItemSignalModifier || item instanceof ItemNodeModifierSelectableBlockBase) {
            if (isConnector) {
                jme$invokeOnConnect(item, context, serverPlayer, start, end);
            } else {
                onRemove(context.getWorld(), new BlockPos(start), new BlockPos(end), serverPlayer);
            }
            ci.cancel();
        }
    }

    private static void jme$connect(net.minecraft.world.World world, ServerWorld serverWorld, net.minecraft.util.math.BlockPos start, net.minecraft.util.math.BlockPos end,
                                    ItemRailModifier item, ItemStack stack, ServerPlayerEntity player) {
        final boolean startIsNode = BlockUniversalNode.isUniversalNode(world, start);
        final boolean endIsNode = BlockUniversalNode.isUniversalNode(world, end);
        final boolean startBonded = jme$isBonded(world, start);
        final boolean endBonded = jme$isBonded(world, end);
        final double startAngle = NodeConnector.getDirectionDegrees(world, start);
        final double endAngle = NodeConnector.getDirectionDegrees(world, end);
        final double[] startOffset = NodeConnector.readNodeOffset(world, start);
        final double[] endOffset = NodeConnector.readNodeOffset(world, end);
        final double straight = NodeConnector.straightAngle(start, startOffset, end, endOffset);

        // The directions to try, best first.
        final List<double[]> candidates = new ArrayList<>();
        if (!startBonded && !endBonded) {
            candidates.add(new double[]{straight, straight});
        } else if (!startBonded) {
            candidates.add(new double[]{NodeConnector.maxRadiusTangentAngle(end, endOffset, endAngle, start, startOffset), endAngle});
            candidates.add(new double[]{straight, straight});
        } else if (!endBonded) {
            candidates.add(new double[]{startAngle, NodeConnector.maxRadiusTangentAngle(start, startOffset, startAngle, end, endOffset)});
            candidates.add(new double[]{straight, straight});
        } else {
            candidates.add(new double[]{startAngle, endAngle});
            if (!startIsNode) {
                candidates.add(new double[]{NodeConnector.maxRadiusTangentAngle(end, endOffset, endAngle, start, startOffset), endAngle});
            } else if (!endIsNode) {
                candidates.add(new double[]{startAngle, NodeConnector.maxRadiusTangentAngle(start, startOffset, startAngle, end, endOffset)});
            }
            if (!startIsNode || !endIsNode) {
                candidates.add(new double[]{straight, straight});
            }
        }

        // Two unbound nodes make a straight rail, also climbing straight between their heights.
        final boolean straightMode = !startBonded && !endBonded;
        final double straightPitch = straightMode ? NodeConnector.straightPitchDegrees(world, start, end) : 0;
        final double startPitchBefore = straightMode ? NodeConnector.getNodePitchDegrees(world, start) : 0;
        final double endPitchBefore = straightMode ? NodeConnector.getNodePitchDegrees(world, end) : 0;
        if (straightMode) {
            jme$bind(world, start, straight);
            jme$bind(world, end, straight);
            NodeConnector.setNodePitchDegrees(world, start, straightPitch);
            NodeConnector.setNodePitchDegrees(world, end, straightPitch);
        }

        final UniversalRailModifierAccessor accessor = (UniversalRailModifierAccessor) item;
        final RailType railType = accessor.jme$getRailType();
        final boolean isOneWay = accessor.jme$isOneWay();
        final ItemStack connector = MagicRailConstants.isUniversalConnector(stack) ? stack : null;
        for (final double[] candidate : candidates) {
            if (NodeConnector.createAndSendRail(serverWorld, start, candidate[0], end, candidate[1], railType, isOneWay, player.getUuid(), connector)) {
                if (!straightMode) {
                    if (startIsNode && !startBonded) {
                        jme$bind(world, start, candidate[0]);
                    }
                    if (endIsNode && !endBonded) {
                        jme$bind(world, end, candidate[1]);
                    }
                }
                NodeConnector.markConnected(world, start);
                NodeConnector.markConnected(world, end);
                return;
            }
        }

        if (straightMode) {
            NodeConnector.setNodePitchDegrees(world, start, startPitchBefore);
            NodeConnector.setNodePitchDegrees(world, end, endPitchBefore);
            jme$unbind(world, start, startAngle);
            jme$unbind(world, end, endAngle);
        }
        ((net.minecraft.server.network.ServerPlayerEntity) player.data).sendMessage(TranslationProvider.GUI_MTR_INVALID_ORIENTATION.getMutableText().data, true);
    }

    private static void jme$invokeOnConnect(Object item, ItemUsageContext context, ServerPlayerEntity player, net.minecraft.util.math.BlockPos start, net.minecraft.util.math.BlockPos end) {
        if (JME_ON_CONNECT == null) {
            return;
        }
        final net.minecraft.world.World world = (net.minecraft.world.World) context.getWorld().data;
        try {
            final Angle startAngle = FreeAngle.fromDegrees(NodeConnector.getDirectionDegrees(world, start));
            final Angle endAngle = FreeAngle.fromDegrees(NodeConnector.getDirectionDegrees(world, end));
            JME_ON_CONNECT.invoke(item, context.getWorld(), context.getStack(), TransportMode.TRAIN,
                    new BlockState(world.getBlockState(start)), new BlockState(world.getBlockState(end)),
                    new BlockPos(start), new BlockPos(end), startAngle, endAngle, player);
        } catch (ReflectiveOperationException e) {
            JME_LOGGER.error("[MAGIC] Could not use {} on a universal node", item, e);
        }
    }

    private static Method jme$findOnConnect() {
        try {
            // MTR's own method (no Minecraft name involved), protected: called on its node tools.
            final Method method = ItemNodeModifierBase.class.getDeclaredMethod("onConnect", World.class, ItemStack.class, TransportMode.class,
                    BlockState.class, BlockState.class, BlockPos.class, BlockPos.class, Angle.class, Angle.class, ServerPlayerEntity.class);
            method.setAccessible(true);
            return method;
        } catch (NoSuchMethodException e) {
            JME_LOGGER.error("[MAGIC] MTR's node tools cannot be used on universal nodes", e);
            return null;
        }
    }

    private static boolean jme$isBonded(net.minecraft.world.World world, net.minecraft.util.math.BlockPos pos) {
        final BlockUniversalNode.BlockEntity node = BlockUniversalNode.at(world, pos);
        // MTR's nodes always have a direction.
        return node == null || node.isDirectionBonded();
    }

    private static void jme$bind(net.minecraft.world.World world, net.minecraft.util.math.BlockPos pos, double angle) {
        final BlockUniversalNode.BlockEntity node = BlockUniversalNode.at(world, pos);
        if (node != null) {
            node.setDirectionBonded(angle);
        }
    }

    private static void jme$unbind(net.minecraft.world.World world, net.minecraft.util.math.BlockPos pos, double direction) {
        final BlockUniversalNode.BlockEntity node = BlockUniversalNode.at(world, pos);
        if (node != null) {
            node.setDirectionUnbound(direction);
        }
    }
}
