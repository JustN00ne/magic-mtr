package org.justnoone.jme.passengers.nav;

import net.minecraft.world.BlockView;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos.Mutable;

public final class PlatformBlocks {
   private PlatformBlocks() {
   }

   public static boolean isPlatformOrScreenDoor(BlockState state) {
      if (!state.isAir() && BlockRules.isPlatformMarker(state.getBlock())) {
         String unlocked = BlockRules.property(state, "unlocked");
         return unlocked == null || "true".equals(unlocked);
      } else {
         return false;
      }
   }

   public static boolean platformNear(BlockView world, double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
      Mutable pos = new Mutable();
      int x0 = (int)Math.floor(minX - 1.0);
      int x1 = (int)Math.floor(maxX + 1.0);
      int y0 = (int)Math.floor(minY - 2.0);
      int y1 = (int)Math.floor(maxY + 2.0);
      int z0 = (int)Math.floor(minZ - 1.0);
      int z1 = (int)Math.floor(maxZ + 1.0);

      for (int x = x0; x <= x1; x++) {
         for (int y = y0; y <= y1; y++) {
            for (int z = z0; z <= z1; z++) {
               pos.set(x, y, z);
               if (isPlatformOrScreenDoor(world.getBlockState(pos))) {
                  return true;
               }
            }
         }
      }

      return false;
   }
}
