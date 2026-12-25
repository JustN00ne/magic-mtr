package org.justnoone.jme.mixin;

import org.justnoone.jme.rail.universal.RailMathBounds;

import org.mtr.core.data.RailMath;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(
   value = {RailMath.class},
   remap = false
)
public abstract class UniversalRailMathMixin implements RailMathBounds {
   @Shadow(
      remap = false
   )
   @Final
   @Mutable
   public long minX;
   @Shadow(
      remap = false
   )
   @Final
   @Mutable
   public long minY;
   @Shadow(
      remap = false
   )
   @Final
   @Mutable
   public long minZ;
   @Shadow(
      remap = false
   )
   @Final
   @Mutable
   public long maxX;
   @Shadow(
      remap = false
   )
   @Final
   @Mutable
   public long maxY;
   @Shadow(
      remap = false
   )
   @Final
   @Mutable
   public long maxZ;

   @Override
   public void jme$setBounds(long minX, long minY, long minZ, long maxX, long maxY, long maxZ) {
      this.minX = minX;
      this.minY = minY;
      this.minZ = minZ;
      this.maxX = maxX;
      this.maxY = maxY;
      this.maxZ = maxZ;
   }
}
