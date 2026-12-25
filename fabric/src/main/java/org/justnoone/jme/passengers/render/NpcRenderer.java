package org.justnoone.jme.passengers.render;

import org.justnoone.jme.passengers.config.CrowdConfig;
import org.justnoone.jme.passengers.sim.CrowdManager;
import org.justnoone.jme.passengers.sim.Npc;
import org.justnoone.jme.passengers.sim.TrainCrowd;
import org.justnoone.jme.passengers.skin.SkinProfile;
import java.util.HashSet;
import org.justnoone.jme.compat.McClientCompat;
import org.justnoone.jme.compat.PassengerCompat;
import java.util.Set;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.util.math.MathHelper;
import net.minecraft.client.render.Camera;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.WorldRenderer;
import org.mtr.core.tool.Vector;
import org.mtr.mod.data.VehicleExtension;
import org.mtr.mod.render.PositionAndRotation;

public final class NpcRenderer {
   /** Beyond this distance (squared, 32 blocks) people are drawn without the skin's outer layer and see-through pixels. */
   private static final double SIMPLE_DISTANCE_SQ = 1024.0;
   private static final NpcRenderer INSTANCE = new NpcRenderer();
   private PlayerEntityModel<AbstractClientPlayerEntity> wide;
   private PlayerEntityModel<AbstractClientPlayerEntity> slim;

   private NpcRenderer() {
   }

   public static NpcRenderer get() {
      return INSTANCE;
   }

   private void ensureModels(MinecraftClient client) {
      if (this.wide == null) {
         this.wide = PassengerCompat.playerModel(client, false);
         this.slim = PassengerCompat.playerModel(client, true);
      }
   }

   public void render(WorldRenderContext context) {
      CrowdManager manager = CrowdManager.get();
      if (manager.isEnabled() && !manager.npcs().isEmpty()) {
         MinecraftClient client = MinecraftClient.getInstance();
         ClientWorld world = context.world();
         Camera camera = context.camera();
         if (world != null && camera != null && context.consumers() != null) {
            this.ensureModels(client);
            CrowdConfig cfg = CrowdConfig.get();
            float tickDelta = context.tickDelta();
            Vec3d cam = camera.getPos();
            MatrixStack matrices = context.matrixStack();
            VertexConsumerProvider consumers = context.consumers();
            double maxDistSq = (double)cfg.renderDistance * (double)cfg.renderDistance;
            Frustum frustum = context.frustum();
            double detailSq = (double)cfg.detailRadius * (double)cfg.detailRadius;
            Set<TrainCrowd> refreshed = new HashSet<>();

            for (Npc npc : manager.npcs()) {
               if (!npc.hidden && npc.state != Npc.State.DONE) {
                  float alpha = MathHelper.lerp(tickDelta, npc.prevAlpha, npc.alpha);
                  if (!(alpha <= 0.02F)) {
                     float yaw = npc.yaw;
                     boolean onTrain = npc.isOnTrain() || npc.state == Npc.State.BOARD_STEP;
                     double x;
                     double y;
                     double z;
                     if (onTrain && npc.train != null) {
                        TrainCrowd train = npc.train;
                        if (refreshed.add(train)) {
                           refreshTransforms(manager.vehicle(train.vehicleId), train);
                        }

                        PositionAndRotation t = train.transform(npc.car);
                        if (t == null) {
                           continue;
                        }

                        double lx = MathHelper.lerp((double)tickDelta, npc.prevLx, npc.lx);
                        double ly = MathHelper.lerp((double)tickDelta, npc.prevLy, npc.ly);
                        double lz = MathHelper.lerp((double)tickDelta, npc.prevLz, npc.lz);
                        Vector w = TrainCrowd.toWorld(t, lx, ly, lz);
                        x = w.x;
                        y = w.y;
                        z = w.z;
                        if (npc.state == Npc.State.RIDING) {
                           yaw = npc.prevYaw + Npc.wrap(npc.yaw - npc.prevYaw) * tickDelta;
                        }
                     } else {
                        x = MathHelper.lerp((double)tickDelta, npc.prevX, npc.x);
                        y = MathHelper.lerp((double)tickDelta, npc.prevY, npc.y);
                        z = MathHelper.lerp((double)tickDelta, npc.prevZ, npc.z);
                        yaw = npc.prevYaw + Npc.wrap(npc.yaw - npc.prevYaw) * tickDelta;
                     }

                     double distSq = cam.squaredDistanceTo(x, y, z);
                     if (!(distSq > maxDistSq) && (frustum == null || frustum.isVisible(new Box(x - 0.5, y, z - 0.5, x + 0.5, y + 2.1, z + 0.5)))) {
                        SkinProfile skin = npc.skin();
                        PlayerEntityModel<AbstractClientPlayerEntity> model = skin.slim ? this.slim : this.wide;
                        pose(model, npc, tickDelta, distSq <= detailSq, cam, x, y, z, yaw);
                        int light = WorldRenderer.getLightmapCoordinates(world, new BlockPos(MathHelper.floor(x), MathHelper.floor(y + 1.0), MathHelper.floor(z)));
                        matrices.push();
                        matrices.translate(x - cam.x, y - cam.y - (npc.sitting ? 0.42 : 0.0), z - cam.z);
                        McClientCompat.rotateAroundAxis(matrices, 0.0F, 1.0F, 0.0F, 180.0F - yaw);
                        matrices.scale(-1.0F, -1.0F, 1.0F);
                        matrices.translate(0.0F, -1.501F, 0.0F);
                        boolean simple = distSq > SIMPLE_DISTANCE_SQ;
                        showOuterLayer(model, !simple);
                        VertexConsumer buffer = consumers.getBuffer(
                           simple && alpha >= 0.99F ? RenderLayer.getEntityCutoutNoCull(skin.texture) : RenderLayer.getEntityTranslucent(skin.texture)
                        );
                        model.render(matrices, buffer, light, OverlayTexture.DEFAULT_UV, 1.0F, 1.0F, 1.0F, alpha);
                        matrices.pop();
                        if (cfg.showNameTags && distSq <= detailSq && alpha > 0.5F) {
                           renderName(client, matrices, consumers, camera, npc.name, x - cam.x, y - cam.y + 2.05, z - cam.z, light);
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private static void showOuterLayer(PlayerEntityModel<AbstractClientPlayerEntity> model, boolean visible) {
      PassengerCompat.hat(model).visible = visible;
      model.jacket.visible = visible;
      model.leftSleeve.visible = visible;
      model.rightSleeve.visible = visible;
      model.leftPants.visible = visible;
      model.rightPants.visible = visible;
   }

   private static void refreshTransforms(VehicleExtension vehicle, TrainCrowd train) {
      if (vehicle != null) {
         try {
            train.updateTransforms(vehicle.getSmoothedVehicleCarsAndPositions(0L));
         } catch (RuntimeException ignored) {
            // The train changed while it was read: the next frame tries again.
         }
      }
   }

   private static void pose(PlayerEntityModel<AbstractClientPlayerEntity> model, Npc npc, float tickDelta, boolean detailed, Vec3d cam, double x, double y, double z, float yaw) {
      float limb = MathHelper.lerp(tickDelta, npc.prevLimb, npc.limb);
      float swing = MathHelper.lerp(tickDelta, npc.prevLimbAmp, npc.limbAmp);
      float legAmp = 1.4F * swing;
      float armAmp = 0.9F * swing;
      model.rightLeg.pitch = MathHelper.cos(limb * 0.6662F) * legAmp;
      model.leftLeg.pitch = MathHelper.cos(limb * 0.6662F + (float) Math.PI) * legAmp;
      model.rightLeg.yaw = 0.0F;
      model.leftLeg.yaw = 0.0F;
      model.rightLeg.roll = 0.0F;
      model.leftLeg.roll = 0.0F;
      if (npc.sitting) {
         model.rightLeg.pitch = -1.4137F;
         model.leftLeg.pitch = -1.4137F;
         model.rightLeg.yaw = 0.31F;
         model.leftLeg.yaw = -0.31F;
      }

      model.rightArm.pitch = MathHelper.cos(limb * 0.6662F + (float) Math.PI) * armAmp;
      model.leftArm.pitch = MathHelper.cos(limb * 0.6662F) * armAmp;
      model.rightArm.yaw = 0.0F;
      model.leftArm.yaw = 0.0F;
      float idle = (float)((double)(System.nanoTime() % 4000000000L) / 4.0E9 * Math.PI * 2.0) + npc.idlePhase;
      model.rightArm.roll = 0.06F + MathHelper.cos(idle) * 0.03F;
      model.leftArm.roll = -0.06F - MathHelper.cos(idle) * 0.03F;
      boolean phone = npc.phoneTicks > 0 && swing < 0.25F;
      if (phone) {
         model.rightArm.pitch = -1.05F;
         model.rightArm.yaw = -0.45F;
         model.rightArm.roll = 0.05F;
      }

      if (npc.gestureTicks > 0) {
         model.rightArm.pitch = -1.3F;
         model.rightArm.yaw = 0.0F;
         model.rightArm.roll = 0.15F;
      }

      PassengerCompat.body(model).pitch = 0.0F;
      PassengerCompat.body(model).yaw = 0.0F;
      PassengerCompat.body(model).roll = 0.0F;
      float headYaw = 0.0F;
      float headPitch = 0.08F;
      if (detailed) {
         double dx = cam.x - x;
         double dz = cam.z - z;
         float toCam = (float)Math.toDegrees(Math.atan2(-dx, dz));
         float rel = Npc.wrap(toCam - yaw);
         if (Math.abs(rel) < 60.0F) {
            headYaw = (float)Math.toRadians((double)rel);
            double dy = cam.y - (y + 1.6);
            double horiz = Math.sqrt(dx * dx + dz * dz);
            headPitch = (float)(-Math.atan2(dy, Math.max(0.1, horiz))) * 0.8F;
         }
      }

      if (phone && headYaw == 0.0F) {
         headPitch = 0.6F;
      }

      if (npc.lookTicks > 0 && headYaw == 0.0F && !phone) {
         headPitch = npc.lookPitch;
      }

      model.head.yaw = headYaw;
      model.head.pitch = headPitch;
      model.head.roll = 0.0F;
      PassengerCompat.copyTransform(model.head, PassengerCompat.hat(model));
      PassengerCompat.copyTransform(PassengerCompat.body(model), model.jacket);
      PassengerCompat.copyTransform(model.leftArm, model.leftSleeve);
      PassengerCompat.copyTransform(model.rightArm, model.rightSleeve);
      PassengerCompat.copyTransform(model.leftLeg, model.leftPants);
      PassengerCompat.copyTransform(model.rightLeg, model.rightPants);
   }

   private static void renderName(
      MinecraftClient client, MatrixStack matrices, VertexConsumerProvider consumers, Camera camera, String name, double dx, double dy, double dz, int light
   ) {
      TextRenderer textRenderer = client.textRenderer;
      matrices.push();
      matrices.translate(dx, dy, dz);
      matrices.multiply(camera.getRotation());
      matrices.scale(-0.025F, -0.025F, 0.025F);
      float background = client.options.getTextBackgroundOpacity(0.25F);
      int backgroundColor = (int)(background * 255.0F) << 24;
      float xOffset = (float)(-textRenderer.getWidth(name)) / 2.0F;
      PassengerCompat.drawNameTag(textRenderer, name, xOffset, matrices, consumers, backgroundColor, light);
      matrices.pop();
   }

   public static void tickAnimation(Npc npc) {
      double full = CrowdConfig.get().walkSpeed / 20.0;
      float targetAmp = npc.walking ? (float)Math.min(1.0, Math.max(0.35, npc.moveSpeed / full)) : 0.0F;
      npc.limbAmp = npc.limbAmp + (targetAmp - npc.limbAmp) * 0.35F;
      if (npc.walking && npc.moveSpeed > 0.0) {
         npc.limb = npc.limb + (float)(npc.moveSpeed * 4.0);
         float period = 943.138F;
         if (npc.limb > period) {
            npc.limb -= period;
            npc.prevLimb -= period;
         }
      }
   }
}
