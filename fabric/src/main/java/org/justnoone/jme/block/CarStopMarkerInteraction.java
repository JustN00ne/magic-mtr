package org.justnoone.jme.block;

import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.util.ActionResult;
import org.justnoone.jme.network.MagicRouteStateSync;
import org.justnoone.jme.rail.CarStopMarkerRegistry;
import org.mtr.mod.Init;

import java.util.function.Consumer;

/**
 * Sneak + right-clicking a car stop marker with MTR's brush opens its screen on the client; on both sides that click is
 * used up, so the brush's own action does not run. Any other click on the marker is left alone. Also removes markers whose block is gone without a player breaking
 * it (explosions, commands, ...), checked every few seconds for loaded chunks.
 */
public final class CarStopMarkerInteraction {

    private static final int CLEANUP_INTERVAL_TICKS = 100;

    private static Consumer<net.minecraft.util.math.BlockPos> screenOpener = pos -> {
    };
    private static int tickCounter;

    private CarStopMarkerInteraction() {
    }

    /**
     * Set by the client: opens the marker's screen.
     */
    public static void setScreenOpener(Consumer<net.minecraft.util.math.BlockPos> opener) {
        screenOpener = opener;
    }

    public static void register() {
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            final net.minecraft.util.math.BlockPos pos = hitResult.getBlockPos();
            if (!player.isSneaking() || !(player.getStackInHand(hand).getItem() instanceof org.mtr.mod.item.ItemBrush)
                    || !(world.getBlockState(pos).getBlock() instanceof BlockCarStopMarker)) {
                return ActionResult.PASS;
            }
            if (world.isClient && hand == net.minecraft.util.Hand.MAIN_HAND) {
                screenOpener.accept(pos);
            }
            return ActionResult.SUCCESS;
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (++tickCounter < CLEANUP_INTERVAL_TICKS) {
                return;
            }
            tickCounter = 0;
            boolean removed = false;
            for (final net.minecraft.server.world.ServerWorld world : server.getWorlds()) {
                final String dimension = Init.getWorldId(new org.mtr.mapping.holder.World(world));
                for (final CarStopMarkerRegistry.Marker marker : CarStopMarkerRegistry.getSnapshot()) {
                    if (!marker.dimension.equals(dimension)) {
                        continue;
                    }
                    final net.minecraft.util.math.BlockPos pos = new net.minecraft.util.math.BlockPos((int) marker.x, (int) marker.y, (int) marker.z);
                    // Gone, or replaced by a marker of another style (its rule may not suit the other trains).
                    final net.minecraft.block.Block block = world.isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4) ? world.getBlockState(pos).getBlock() : null;
                    if (block != null && (!(block instanceof BlockCarStopMarker) || ((BlockCarStopMarker) block).style != marker.style)) {
                        CarStopMarkerRegistry.remove(marker.dimension, marker.x, marker.y, marker.z);
                        removed = true;
                    }
                }
            }
            if (removed) {
                MagicRouteStateSync.broadcast(server);
            }
        });
    }
}
