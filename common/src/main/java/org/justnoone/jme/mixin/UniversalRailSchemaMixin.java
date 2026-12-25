package org.justnoone.jme.mixin;

import org.justnoone.jme.rail.universal.RailPose;
import org.justnoone.jme.rail.universal.RailPoseHolder;

import org.mtr.core.data.Position;
import org.mtr.core.data.Rail.Shape;
import org.mtr.core.generated.data.RailSchema;
import org.mtr.core.serializer.ReaderBase;
import org.mtr.core.serializer.WriterBase;
import org.mtr.core.tool.Angle;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(
   value = {RailSchema.class},
   remap = false
)
public abstract class UniversalRailSchemaMixin implements RailPoseHolder {
   @Shadow(
      remap = false
   )
   @Final
   protected Position position1;
   @Shadow(
      remap = false
   )
   @Final
   protected Position position2;
   @Shadow(
      remap = false
   )
   @Final
   protected Angle angle1;
   @Shadow(
      remap = false
   )
   @Final
   protected Angle angle2;
   @Shadow(
      remap = false
   )
   @Final
   protected Shape shape;
   @Shadow(
      remap = false
   )
   @Final
   protected double verticalRadius;
   @Unique
   private RailPose jme$pose;

   @Inject(
      method = {"<init>(Lorg/mtr/core/serializer/ReaderBase;)V"},
      at = {@At("TAIL")},
      remap = false
   )
   private void jme$readPose(ReaderBase readerBase, CallbackInfo ci) {
      this.jme$pose = RailPose.decode(readerBase.getString("fangsu_rail_extra", ""));
   }

   @Inject(
      method = {"serializeData"},
      at = {@At("TAIL")},
      remap = false
   )
   private void jme$writePose(WriterBase writerBase, CallbackInfo ci) {
      RailPose pose = this.jme$getPose();
      if (pose.shouldPersist()) {
         writerBase.writeString("fangsu_rail_extra", pose.encode());
      }
   }

   @Override
   public RailPose jme$getPose() {
      RailPose pose = this.jme$pose;
      return pose == null ? RailPose.DEFAULT : pose;
   }

   @Override
   public void jme$setPose(RailPose pose) {
      this.jme$pose = pose == null ? RailPose.DEFAULT : pose;
   }

   @Override
   public Position jme$railPosition1() {
      return this.position1;
   }

   @Override
   public Position jme$railPosition2() {
      return this.position2;
   }

   @Override
   public Angle jme$railAngle1() {
      return this.angle1;
   }

   @Override
   public Angle jme$railAngle2() {
      return this.angle2;
   }

   @Override
   public Shape jme$railShape() {
      return this.shape;
   }

   @Override
   public double jme$railVerticalRadius() {
      return this.verticalRadius;
   }
}
