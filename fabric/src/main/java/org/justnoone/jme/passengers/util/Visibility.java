package org.justnoone.jme.passengers.util;

import org.justnoone.jme.passengers.config.CrowdConfig;
import net.minecraft.world.BlockView;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.MathHelper;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.world.ClientWorld;

public final class Visibility {
   private static final String[] SEE_THROUGH = new String[]{
      "glass",
      "pane",
      "psd",
      "apg",
      "screen_door",
      "platform_gate",
      "bars",
      "fence",
      "wall",
      "door",
      "gate",
      "trapdoor",
      "barrier",
      "turnstile",
      "leaves",
      "ladder",
      "scaffolding",
      "chain",
      "lantern",
      "torch",
      "sign",
      "banner",
      "rail",
      "slab",
      "stairs",
      "carpet",
      "pressure_plate",
      "button",
      "flower",
      "grass",
      "sapling",
      "vine",
      "web",
      "ice"
   };

   private Visibility() {
   }

   public static Visibility.Result check(ClientWorld world, double x, double y, double z) {
      MinecraftClient client = MinecraftClient.getInstance();
      Camera camera = client.gameRenderer.getCamera();
      if (camera != null && client.player != null) {
         Vec3d eye = camera.getPos();
         Vec3d chest = new Vec3d(x, y + 0.9, z);
         double distSq = eye.squaredDistanceTo(chest);
         double far = (double)CrowdConfig.get().farSpawnDistance;
         if (distSq > far * far) {
            return Visibility.Result.FAR;
         } else {
            Vec3d look = Vec3d.fromPolar(camera.getPitch(), camera.getYaw());
            Vec3d dir = chest.subtract(eye);
            double len = dir.length();
            if (len < 0.001) {
               return Visibility.Result.VISIBLE;
            } else {
               double cos = look.dotProduct(dir) / len;
               double verticalHalf = Math.toRadians((double)org.justnoone.jme.compat.PassengerCompat.fovDegrees(client) / 2.0);
               double aspect = client.getWindow().getFramebufferHeight() <= 0
                  ? 1.78
                  : (double)client.getWindow().getFramebufferWidth() / (double)client.getWindow().getFramebufferHeight();
               double horizontalHalf = Math.atan(Math.tan(verticalHalf) * aspect);
               double halfFov = Math.max(verticalHalf, horizontalHalf) + Math.toRadians(10.0);
               if (cos < Math.cos(halfFov)) {
                  return Visibility.Result.HIDDEN;
               } else {
                  Vec3d head = new Vec3d(x, y + 1.6, z);
                  return occluded(world, eye, head) && occluded(world, eye, chest) ? Visibility.Result.HIDDEN : Visibility.Result.VISIBLE;
               }
            }
         }
      } else {
         return Visibility.Result.HIDDEN;
      }
   }

   public static boolean lineBlocked(ClientWorld world, double x0, double y0, double z0, double x1, double y1, double z1) {
      MinecraftClient client = MinecraftClient.getInstance();
      return client.player == null ? false : occluded(world, new Vec3d(x0, y0, z0), new Vec3d(x1, y1, z1));
   }

   private static boolean occluded(ClientWorld world, Vec3d from, Vec3d to) {
      // Walks the blocks the segment passes through (Amanatides and Woo); BlockView.raycast's signature differs
      // between the Minecraft versions MAGIC supports.
      double dx = to.x - from.x;
      double dy = to.y - from.y;
      double dz = to.z - from.z;
      int x = MathHelper.floor(from.x);
      int y = MathHelper.floor(from.y);
      int z = MathHelper.floor(from.z);
      int endX = MathHelper.floor(to.x);
      int endY = MathHelper.floor(to.y);
      int endZ = MathHelper.floor(to.z);
      int stepX = dx > 0 ? 1 : (dx < 0 ? -1 : 0);
      int stepY = dy > 0 ? 1 : (dy < 0 ? -1 : 0);
      int stepZ = dz > 0 ? 1 : (dz < 0 ? -1 : 0);
      double tDeltaX = stepX == 0 ? Double.MAX_VALUE : Math.abs(1.0 / dx);
      double tDeltaY = stepY == 0 ? Double.MAX_VALUE : Math.abs(1.0 / dy);
      double tDeltaZ = stepZ == 0 ? Double.MAX_VALUE : Math.abs(1.0 / dz);
      double tMaxX = stepX == 0 ? Double.MAX_VALUE : tDeltaX * (stepX > 0 ? x + 1 - from.x : from.x - x);
      double tMaxY = stepY == 0 ? Double.MAX_VALUE : tDeltaY * (stepY > 0 ? y + 1 - from.y : from.y - y);
      double tMaxZ = stepZ == 0 ? Double.MAX_VALUE : tDeltaZ * (stepZ > 0 ? z + 1 - from.z : from.z - z);
      BlockPos.Mutable pos = new BlockPos.Mutable();
      for (int guard = 0; guard < 1024; guard++) {
         if (blocksView(world, pos.set(x, y, z))) {
            return true;
         }
         if (x == endX && y == endY && z == endZ) {
            return false;
         }
         if (tMaxX < tMaxY && tMaxX < tMaxZ) {
            if (tMaxX > 1.0) {
               return false;
            }
            x += stepX;
            tMaxX += tDeltaX;
         } else if (tMaxY < tMaxZ) {
            if (tMaxY > 1.0) {
               return false;
            }
            y += stepY;
            tMaxY += tDeltaY;
         } else {
            if (tMaxZ > 1.0) {
               return false;
            }
            z += stepZ;
            tMaxZ += tDeltaZ;
         }
      }
      return false;
   }

   public static boolean blocksView(BlockView world, BlockPos pos) {
      BlockState state = world.getBlockState(pos);
      if (state.isAir()) {
         return false;
      } else if (state.isOpaqueFullCube(world, pos)) {
         return true;
      } else {
         String path = org.justnoone.jme.compat.PassengerCompat.blockId(state.getBlock()).getPath();

         for (String s : SEE_THROUGH) {
            if (path.contains(s)) {
               return false;
            }
         }

         return state.isOpaque() && state.getOpacity(world, pos) >= 15 && !state.getCollisionShape(world, pos).isEmpty();
      }
   }

   public static boolean fartherThan(double x, double y, double z, double distance) {
      MinecraftClient client = MinecraftClient.getInstance();
      Camera camera = client.gameRenderer.getCamera();
      return camera == null ? true : camera.getPos().squaredDistanceTo(x, y + 0.9, z) > distance * distance;
   }

   public static boolean canAppear(ClientWorld world, double x, double y, double z, boolean freeWindow) {
      return freeWindow || check(world, x, y, z) != Visibility.Result.VISIBLE;
   }

   public static enum Result {
      HIDDEN,
      FAR,
      VISIBLE;
   }
}
