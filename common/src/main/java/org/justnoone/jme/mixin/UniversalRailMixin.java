package org.justnoone.jme.mixin;

import org.justnoone.jme.rail.universal.RailPose;
import org.justnoone.jme.rail.universal.RailPoseHolder;
import org.justnoone.jme.rail.universal.UniversalRailMath;

import org.mtr.core.data.Position;
import org.mtr.core.data.Rail;
import org.mtr.core.data.RailMath;
import org.mtr.core.data.Rail.Shape;
import org.mtr.core.serializer.ReaderBase;
import org.mtr.core.tool.Angle;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(
   value = {Rail.class},
   remap = false
)
public abstract class UniversalRailMixin {
   @Shadow(
      remap = false
   )
   @Final
   @Mutable
   public RailMath railMath;

   @Redirect(
      method = {"<init>"},
      at = @At(
         value = "NEW",
         target = "(Lorg/mtr/core/data/Position;Lorg/mtr/core/tool/Angle;Lorg/mtr/core/data/Position;Lorg/mtr/core/tool/Angle;Lorg/mtr/core/data/Rail$Shape;D)Lorg/mtr/core/data/RailMath;"
      ),
      require = 0,
      remap = false
   )
   private RailMath jme$redirectNewRailMath(
      Position firstPosition, Angle firstAngle, Position secondPosition, Angle secondAngle, Shape shape, double verticalRadius
   ) {
      RailPoseHolder holder = (RailPoseHolder) (Object) this;
      RailPose pose = holder.jme$getPose();
      if (!pose.affectsGeometry()) {
         return new RailMath(firstPosition, firstAngle, secondPosition, secondAngle, shape, verticalRadius);
      } else {
         boolean firstIsPosition1 = holder.jme$railPosition1().equals(firstPosition);
         return new UniversalRailMath(firstPosition, firstAngle, secondPosition, secondAngle, shape, verticalRadius, pose, firstIsPosition1);
      }
   }

   @Inject(
      method = {"<init>(Lorg/mtr/core/serializer/ReaderBase;)V"},
      at = {@At("RETURN")},
      require = 0,
      remap = false
   )
   private void jme$rebuildAfterDeserialize(ReaderBase readerBase, CallbackInfo ci) {
      this.jme$rebuildIfNeeded();
   }

   @Unique
   private void jme$rebuildIfNeeded() {
      RailPose pose = ((RailPoseHolder) (Object) this).jme$getPose();
      if (pose.affectsGeometry() && !(this.railMath instanceof UniversalRailMath)) {
         this.jme$rebuildRailMath();
      }
   }

   public void jme$rebuildRailMath() {
      RailPoseHolder holder = (RailPoseHolder) (Object) this;
      RailPose pose = holder.jme$getPose();
      Position position1 = holder.jme$railPosition1();
      Position position2 = holder.jme$railPosition2();
      Angle angle1 = holder.jme$railAngle1();
      Angle angle2 = holder.jme$railAngle2();
      Shape shape = holder.jme$railShape();
      double verticalRadius = holder.jme$railVerticalRadius();
      boolean firstIsPosition1 = position1.compareTo(position2) <= 0;
      Position firstPosition = firstIsPosition1 ? position1 : position2;
      Angle firstAngle = firstIsPosition1 ? angle1 : angle2;
      Position secondPosition = firstIsPosition1 ? position2 : position1;
      Angle secondAngle = firstIsPosition1 ? angle2 : angle1;
      if (pose.affectsGeometry()) {
         this.railMath = new UniversalRailMath(firstPosition, firstAngle, secondPosition, secondAngle, shape, verticalRadius, pose, firstIsPosition1);
      } else {
         if (this.railMath == null || this.railMath.getClass() != RailMath.class) {
            this.railMath = new RailMath(firstPosition, firstAngle, secondPosition, secondAngle, shape, verticalRadius);
         }
      }
   }

   @Inject(
      method = {"copy(Lorg/mtr/core/data/Rail;Lorg/mtr/core/data/Rail$Shape;D)Lorg/mtr/core/data/Rail;"},
      at = {@At("RETURN")},
      require = 0,
      remap = false
   )
   private static void jme$copyPoseWithShape(Rail source, Shape newShape, double newVerticalRadius, CallbackInfoReturnable<Rail> cir) {
      jme$copyPose(source, (Rail)cir.getReturnValue());
   }

   @Inject(
      method = {"copy(Lorg/mtr/core/data/Rail;Lorg/mtr/libraries/it/unimi/dsi/fastutil/objects/ObjectArrayList;)Lorg/mtr/core/data/Rail;"},
      at = {@At("RETURN")},
      require = 0,
      remap = false
   )
   private static void jme$copyPoseWithStyles(Rail source, ObjectArrayList<String> styles, CallbackInfoReturnable<Rail> cir) {
      jme$copyPose(source, (Rail)cir.getReturnValue());
   }

   @Unique
   private static void jme$copyPose(Rail source, Rail target) {
      if (source != null && target != null) {
         RailPose pose = ((RailPoseHolder) (Object) source).jme$getPose();
         RailPoseHolder holder = (RailPoseHolder) (Object) target;
         holder.jme$setPose(pose);
         holder.jme$rebuildRailMath();
      }
   }
}
