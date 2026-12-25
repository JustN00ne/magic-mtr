package org.justnoone.jme.mixin;

import org.justnoone.jme.rail.universal.FreeAngle;

import org.mtr.core.tool.Angle;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(
   value = {Angle.class},
   remap = false
)
public abstract class UniversalAngleMixin implements FreeAngle {
   @Shadow(
      remap = false
   )
   @Final
   public float angleDegrees;
   @Shadow(
      remap = false
   )
   @Final
   @Mutable
   public double angleRadians;
   @Shadow(
      remap = false
   )
   @Final
   @Mutable
   public double sin;
   @Shadow(
      remap = false
   )
   @Final
   @Mutable
   public double cos;
   @Shadow(
      remap = false
   )
   @Final
   @Mutable
   public double tan;
   @Shadow(
      remap = false
   )
   @Final
   @Mutable
   public double halfTan;

   @Invoker("<init>")
   private static Angle create(String name, int ordinal, float angleDegrees) {
      throw new IllegalStateException();
   }

   private boolean jme$isPhantom() {
      Object self = this;

      for (Angle a : Angle.values()) {
         if (a == self) {
            return false;
         }
      }

      return true;
   }

   private static float jme$normalizeDegreesTo360(double degrees) {
      double normalized = degrees % 360.0;
      if (normalized < 0.0) {
         normalized += 360.0;
      }

      return (float)normalized;
   }

   private Angle jme$snapToEnumIfExact(float degrees) {
      for (Angle a : Angle.values()) {
         float field = a.angleDegrees;
         if (field < 0.0F) {
            field += 360.0F;
         }

         if (field == degrees) {
            return a;
         }
      }

      return null;
   }

   @Override
   public Angle jme$fromDegrees(double angleDegrees) {
      float degrees = jme$normalizeDegreesTo360(angleDegrees);
      Angle exact = this.jme$snapToEnumIfExact(degrees);
      if (exact != null) {
         return exact;
      } else {
         Angle cached = FreeAngle.PHANTOM_CACHE.get(degrees);
         if (cached != null) {
            return cached;
         } else {
            Angle result = create("D" + Float.toString(degrees), -1, degrees);
            jme$setRadiansInternal(result, Math.toRadians(angleDegrees));
            FreeAngle.PHANTOM_CACHE.put(degrees, result);
            return result;
         }
      }
   }

   @Override
   public Angle jme$fromRadians(double angleRadians) {
      float degrees = jme$normalizeDegreesTo360(Math.toDegrees(angleRadians));
      Angle exact = this.jme$snapToEnumIfExact(degrees);
      if (exact != null) {
         return exact;
      } else {
         Angle cached = FreeAngle.PHANTOM_CACHE.get(degrees);
         if (cached != null) {
            return cached;
         } else {
            Angle result = create("R" + Float.toString(degrees), -1, degrees);
            jme$setRadiansInternal(result, angleRadians);
            FreeAngle.PHANTOM_CACHE.put(degrees, result);
            return result;
         }
      }
   }

   @Override
   public void jme$setRadians(double angleRadians) {
      this.angleRadians = angleRadians;
      this.sin = Math.sin(angleRadians);
      this.cos = Math.cos(angleRadians);
      this.tan = Math.tan(angleRadians);
      this.halfTan = Math.tan(angleRadians / 2.0);
   }

   private static void jme$setRadiansInternal(Angle angle, double angleRadians) {
      ((FreeAngle) (Object) angle).jme$setRadians(angleRadians);
   }

   private float jme$normalize(float v) {
      float n = v % 360.0F;
      if (n < 0.0F) {
         n += 360.0F;
      }

      return n;
   }

   @Inject(
      method = {"getOpposite"},
      at = {@At("HEAD")},
      remap = false,
      cancellable = true
   )
   private void jme$getOpposite(CallbackInfoReturnable<Angle> cir) {
      if (this.jme$isPhantom()) {
         cir.setReturnValue(this.jme$fromDegrees(Math.toDegrees(this.angleRadians) + 180.0));
      }
   }

   @Inject(
      method = {"isParallel"},
      at = {@At("HEAD")},
      remap = false,
      cancellable = true
   )
   private void jme$isParallel(Angle angle, CallbackInfoReturnable<Boolean> cir) {
      if (this.jme$isPhantom() || angle.ordinal() < 0) {
         float diff = Math.abs(this.jme$normalize(this.angleDegrees - angle.angleDegrees));
         cir.setReturnValue(diff < 0.001F || Math.abs(diff - 180.0F) < 0.001F);
      }
   }

   @Inject(
      method = {"add"},
      at = {@At("HEAD")},
      remap = false,
      cancellable = true
   )
   private void jme$add(Angle angle, CallbackInfoReturnable<Angle> cir) {
      if (this.jme$isPhantom() || angle.ordinal() < 0) {
         cir.setReturnValue(this.jme$fromDegrees((double)(this.angleDegrees + angle.angleDegrees)));
      }
   }

   @Inject(
      method = {"sub"},
      at = {@At("HEAD")},
      remap = false,
      cancellable = true
   )
   private void jme$sub(Angle angle, CallbackInfoReturnable<Angle> cir) {
      if (this.jme$isPhantom() || angle.ordinal() < 0) {
         float diff360 = jme$normalizeDegreesTo360((double)(this.angleDegrees - angle.angleDegrees));
         Angle exact = this.jme$snapToEnumIfExact(diff360);
         if (exact != null) {
            cir.setReturnValue(exact);
            return;
         }

         float diff180 = diff360 > 180.0F ? diff360 - 360.0F : diff360;
         Angle result = create("S" + Float.toString(diff360), -1, diff360);
         jme$setRadiansInternal(result, Math.toRadians((double)diff180));
         cir.setReturnValue(result);
      }
   }

   @Inject(
      method = {"getClosest45"},
      at = {@At("HEAD")},
      remap = false,
      cancellable = true
   )
   private void jme$getClosest45(CallbackInfoReturnable<Angle> cir) {
      if (this.jme$isPhantom()) {
         double snapped = (double)Math.round((double)this.angleDegrees / 45.0) * 45.0;
         cir.setReturnValue(this.jme$fromDegrees(normalize(snapped)));
      }
   }

   private static double normalize(double v) {
      v %= 360.0;
      if (v < 0.0) {
         v += 360.0;
      }

      return v;
   }
}
