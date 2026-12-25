/*
 * Universal rails. Licence notices: THIRD_PARTY_NOTICES (in the jar).
 */
package org.justnoone.jme.client.render;

import org.justnoone.jme.rail.universal.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import org.mtr.core.data.Rail;
import org.mtr.core.data.RailMath;
import org.mtr.core.tool.Vector;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectIterator;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectObjectImmutablePair;
import org.mtr.mapping.holder.Direction;
import org.mtr.mapping.holder.Vector3d;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.client.VehicleRidingMovement;
import org.mtr.mod.client.MinecraftClientData.RailWrapper;
import org.mtr.mod.data.VehicleExtension;
import org.mtr.mod.render.PositionAndRotation;
import org.mtr.mod.render.StoredMatrixTransformations;

public final class RailRollRenderHelper {
   public static final String RENDER_RAIL_STANDARD_DESCRIPTOR = "renderRailStandard(Lorg/mtr/mapping/holder/ClientWorld;Lorg/mtr/core/data/Rail;FLorg/mtr/mod/render/RenderRails$RenderState;FLorg/mtr/mapping/holder/Identifier;FFFF)V";
   public static final String RAIL_QUAD_SCHEDULE_TARGET = "lambda$renderRailStandard$19";
   public static final String RAIL_QUAD_DRAW_TARGET = "lambda$renderRailStandard$18";
   public static final String RAIL_MODEL_MATRIX_TARGET = "lambda$renderRailStandard$16";
   public static final String CAR_FRAME_TARGET = "lambda$render$14";
   public static final String GET_RENDER_POSITION_AND_ROTATION_TARGET = "Lorg/mtr/mod/render/RenderVehicles;getRenderPositionAndRotation(Lorg/mtr/mapping/holder/Vector3d;Ljava/lang/Double;Lorg/mtr/mod/render/PositionAndRotation;Lorg/mtr/mod/render/PositionAndRotation;Lorg/mtr/mapping/holder/Vector3d;)Lorg/mtr/mod/render/PositionAndRotation;";
   public static final String BOGIE_FRAME_TARGET = "lambda$render$14";
   public static final int BOGIE_SOURCE_INDEX = 1;
   public static final String CONNECTION_CALLER_TARGET = "lambda$render$12";
   public static final String RENDER_CONNECTION_DESCRIPTOR = "Lorg/mtr/mod/render/RenderVehicles;renderConnection(ZZZLorg/mtr/mod/render/RenderVehicles$PreviousConnectionPositions;Lorg/mtr/mapping/holder/Identifier;Lorg/mtr/mapping/holder/Identifier;Lorg/mtr/mapping/holder/Identifier;Lorg/mtr/mapping/holder/Identifier;Lorg/mtr/mapping/holder/Identifier;Lorg/mtr/mapping/holder/Identifier;Lorg/mtr/mod/render/PositionAndRotation;ZDDDDDDZ)V";
   public static final String RIDING_MOVE_TARGET = "movePlayer(JJILorg/mtr/libraries/it/unimi/dsi/fastutil/objects/ObjectArrayList;Lorg/mtr/mod/client/GangwayMovementPositions;Lorg/mtr/mod/client/GangwayMovementPositions;Lorg/mtr/mod/client/GangwayMovementPositions;Lorg/mtr/mod/render/PositionAndRotation;)V";
   public static final String TRANSFORM_FORWARDS_DESCRIPTOR = "Lorg/mtr/mod/render/PositionAndRotation;transformForwards(Ljava/lang/Object;Lorg/mtr/mod/render/PositionAndRotation$Rotate;Lorg/mtr/mod/render/PositionAndRotation$Rotate;Lorg/mtr/mod/render/PositionAndRotation$Translate;)Ljava/lang/Object;";
   public static final String GAME_RENDERER_RENDER_LEVEL_DESCRIPTOR = "renderLevel(FLcom/mojang/blaze3d/vertex/PoseStack;)V";
   public static final String GAME_RENDERER_RENDER_LEVEL_TARGET = "renderLevel";
   public static final String PREPARE_CULL_FRUSTUM_TARGET = "Lnet/minecraft/client/renderer/LevelRenderer;prepareCullFrustum(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/phys/Vec3;Lorg/joml/Matrix4f;)V";
   public static final double CAMERA_TILT_EPSILON_DEGREES = 0.001;
   /**
    * The camera does not roll with the train in MAGIC (it would need code for each Minecraft version).
    */
   private static final boolean CAMERA_TILT_ENABLED = false;
   private static final ThreadLocal<RailRollRenderHelper.RollFrame> SECTION_FRAME = new ThreadLocal<>();
   private static final ThreadLocal<RailRollRenderHelper.RollFrame> ACTIVE_FRAME = new ThreadLocal<>();
   private static volatile List<RailRollRenderHelper.RolledRail> frameRolledRails = new ArrayList<>();
   private static volatile PositionAndRotation carFramePositionAndRotation = null;
   private static volatile boolean carFrameValid = false;
   private static volatile double carFrameRollDegrees = 0.0;
   private static volatile double ridingCarRollDegrees = 0.0;
   private static volatile boolean ridingCarRollValid = false;
   private static volatile double ridingCarYawRadians = 0.0;
   private static volatile double ridingCarPitchRadians = 0.0;
   private static volatile List<?> pendingBogiePositions = null;
   private static volatile PositionAndRotation pendingBogieCarPositionAndRotation = null;
   private static final double VEHICLE_MATCH_HORIZONTAL = 1.5;
   private static final double VEHICLE_MATCH_VERTICAL = 1.0;
   private static final double VEHICLE_MATCH_PARALLEL = 0.9;
   private static final double TANGENT_SAMPLE = 0.5;
   private static final double DEGENERATE = 1.0E-6;
   private static volatile boolean railSectionHookAlive = false;
   private static volatile boolean endRailSectionHookAlive = false;
   private static volatile boolean scheduleHookAlive = false;
   private static volatile boolean drawQuadHookAlive = false;
   private static volatile boolean modelHookAlive = false;
   private static volatile boolean frameHookAlive = false;
   private static volatile boolean carFrameHookAlive = false;
   private static volatile boolean connectionHookAlive = false;
   private static volatile boolean bogieFrameHookAlive = false;
   private static volatile boolean ridingPositionHookAlive = false;
   private static volatile boolean cameraTiltHookAlive = false;
   private static volatile int cameraTiltAppliedSamples = 0;
   private static volatile int ridingBodyRollSamples = 0;
   private static volatile int railSectionSamples = 0;
   private static volatile int rolledSectionSamples = 0;
   private static volatile int rollFrameCount = 0;
   private static volatile int modelSamples = 0;
   private static volatile int modelRollCount = 0;
   private static volatile int frameSamples = 0;
   private static volatile int carFrameSamples = 0;
   private static volatile int connectionSamples = 0;
   private static volatile int bogieFrameSamples = 0;
   private static volatile int renderFrameSamples = 0;
   private static volatile boolean rolledRailEvidence = false;
   private static final int HOOK_PROBE_SAMPLES = 120;
   private static boolean warnedRailSectionMissing = false;
   private static boolean warnedEndRailSectionMissing = false;
   private static boolean warnedScheduleMissing = false;
   private static boolean warnedDrawQuadMissing = false;
   private static boolean warnedModelMissing = false;
   private static boolean warnedFrameMissing = false;
   private static boolean warnedCarFrameMissing = false;
   private static boolean warnedConnectionMissing = false;
   private static boolean warnedBogieFrameMissing = false;
   private static boolean warnedRidingPositionMissing = false;
   private static boolean warnedCameraTiltMissing = false;
   private static boolean warnedAllHooksMissing = false;

   private RailRollRenderHelper() {
   }

   public static Rail captureSectionRail(Rail rail) {
      railSectionHookAlive = true;
      railSectionSamples++;
      RailRollRenderHelper.RollFrame frame = frameFor(rail);
      if (frame == null) {
         SECTION_FRAME.remove();
      } else {
         SECTION_FRAME.set(frame);
         rolledSectionSamples++;
         rolledRailEvidence = true;
      }

      reportMissingHooks();
      return rail;
   }

   public static void endRailSection() {
      endRailSectionHookAlive = true;
      SECTION_FRAME.remove();
   }

   public static void probeRenderFrame() {
      int samples = ++renderFrameSamples;
      if (samples % 120 == 0 && !rolledRailEvidence && hasRolledRailInClientData()) {
         rolledRailEvidence = true;
      }

      reportMissingHooks();
   }

   private static boolean hasRolledRailInClientData() {
      MinecraftClientData clientData = MinecraftClientData.getInstance();
      if (clientData == null) {
         return false;
      } else {
         ObjectIterator var1 = clientData.railWrapperList.values().iterator();

         while (var1.hasNext()) {
            RailWrapper wrapper = (RailWrapper)var1.next();
            if (wrapper != null) {
               Rail rail = wrapper.getRail();
               if (rail != null) {
                  RailMath railMath = rail.railMath;
                  if (railMath instanceof UniversalRailMath && ((UniversalRailMath)railMath).jme$getPose().hasRoll()) {
                     return true;
                  }
               }
            }
         }

         return false;
      }
   }

   public static BiConsumer<GraphicsHolder, Vector3d> wrapRailQuad(BiConsumer<GraphicsHolder, Vector3d> original) {
      scheduleHookAlive = true;
      RailRollRenderHelper.RollFrame frame = SECTION_FRAME.get();
      if (frame == null) {
         return original;
      } else {
         rollFrameCount++;
         return wrapFrame(frame, original);
      }
   }

   private static BiConsumer<GraphicsHolder, Vector3d> wrapFrame(RailRollRenderHelper.RollFrame frame, BiConsumer<GraphicsHolder, Vector3d> original) {
      return (graphicsHolder, offset) -> {
         RailRollRenderHelper.RollFrame previous = ACTIVE_FRAME.get();
         ACTIVE_FRAME.set(frame);

         try {
            original.accept(graphicsHolder, offset);
         } finally {
            if (previous == null) {
               ACTIVE_FRAME.remove();
            } else {
               ACTIVE_FRAME.set(previous);
            }
         }
      };
   }

   public static void drawRolledQuad(
      GraphicsHolder graphicsHolder,
      double x1,
      double y1,
      double z1,
      double x2,
      double y2,
      double z2,
      double x3,
      double y3,
      double z3,
      double x4,
      double y4,
      double z4,
      Vector3d offset,
      float u1,
      float v1,
      float u2,
      float v2,
      Direction facing,
      int light,
      int color
   ) {
      drawQuadHookAlive = true;
      RailRollRenderHelper.RollFrame frame = ACTIVE_FRAME.get();
      double[] rotated = frame == null ? null : buildRotatedQuad(frame, x1, y1, z1, x2, y2, z2, x3, y3, z3, x4, y4, z4);
      if (rotated == null) {
         IDrawing.drawTexture(graphicsHolder, x1, y1, z1, x2, y2, z2, x3, y3, z3, x4, y4, z4, offset, u1, v1, u2, v2, facing, light, color);
      } else {
         IDrawing.drawTexture(
            graphicsHolder,
            rotated[0],
            rotated[1],
            rotated[2],
            rotated[3],
            rotated[4],
            rotated[5],
            rotated[6],
            rotated[7],
            rotated[8],
            rotated[9],
            rotated[10],
            rotated[11],
            offset,
            u1,
            v1,
            u2,
            v2,
            facing,
            light,
            color
         );
      }
   }

   private static double[] buildRotatedQuad(
      RailRollRenderHelper.RollFrame frame,
      double x1,
      double y1,
      double z1,
      double x2,
      double y2,
      double z2,
      double x3,
      double y3,
      double z3,
      double x4,
      double y4,
      double z4
   ) {
      double centerX = (x1 + x2 + x3 + x4) * 0.25;
      double centerZ = (z1 + z2 + z3 + z4) * 0.25;
      double parameter = frame.core.parameterAt(centerX, centerZ);
      if (!Double.isFinite(parameter)) {
         return null;
      } else {
         double roll = frame.core.getRollRadians(parameter);
         if (Double.isFinite(roll) && roll != 0.0) {
            double axisX = (x3 + x4) * 0.5 - (x1 + x2) * 0.5;
            double axisZ = (z3 + z4) * 0.5 - (z1 + z2) * 0.5;
            double axisLength = Math.sqrt(axisX * axisX + axisZ * axisZ);
            if (!Double.isFinite(axisLength)) {
               return null;
            } else {
               if (axisLength < 1.0E-6) {
                  double lo = Math.max(0.0, parameter - 0.5);
                  double hi = Math.min(frame.core.getLength(), parameter + 0.5);
                  if (!Double.isFinite(hi - lo) || hi - lo < 1.0E-6) {
                     return null;
                  }

                  double[] ahead = frame.core.getPosition(hi, false);
                  double[] behind = frame.core.getPosition(lo, false);
                  axisX = ahead[0] - behind[0];
                  axisZ = ahead[2] - behind[2];
                  axisLength = Math.sqrt(axisX * axisX + axisZ * axisZ);
                  if (!Double.isFinite(axisLength) || axisLength < 1.0E-6) {
                     return null;
                  }
               }

               axisX /= axisLength;
               axisZ /= axisLength;
               double[] centerline = frame.core.getPosition(parameter, false);
               double pivotX = centerline[0];
               double pivotY = centerline[1];
               double pivotZ = centerline[2];
               if (Double.isFinite(pivotX) && Double.isFinite(pivotY) && Double.isFinite(pivotZ)) {
                  double angle = railFrameAngle(frame, parameter);
                  if (!Double.isFinite(angle)) {
                     return null;
                  } else {
                     double cos = Math.cos(angle);
                     double sin = Math.sin(angle);
                     double[] rotated = new double[12];
                     rotateAboutAxis(rotated, 0, x1, y1, z1, pivotX, pivotY, pivotZ, axisX, axisZ, cos, sin);
                     rotateAboutAxis(rotated, 3, x2, y2, z2, pivotX, pivotY, pivotZ, axisX, axisZ, cos, sin);
                     rotateAboutAxis(rotated, 6, x3, y3, z3, pivotX, pivotY, pivotZ, axisX, axisZ, cos, sin);
                     rotateAboutAxis(rotated, 9, x4, y4, z4, pivotX, pivotY, pivotZ, axisX, axisZ, cos, sin);
                     return rotated;
                  }
               } else {
                  return null;
               }
            }
         } else {
            return null;
         }
      }
   }

   private static void rotateAboutAxis(
      double[] out, int index, double px, double py, double pz, double cx, double cy, double cz, double ax, double az, double cos, double sin
   ) {
      double vx = px - cx;
      double vy = py - cy;
      double vz = pz - cz;
      double crossX = -az * vy;
      double crossY = az * vx - ax * vz;
      double crossZ = ax * vy;
      double factor = (ax * vx + az * vz) * (1.0 - cos);
      out[index] = cx + vx * cos + crossX * sin + ax * factor;
      out[index + 1] = cy + vy * cos + crossY * sin;
      out[index + 2] = cz + vz * cos + crossZ * sin + az * factor;
   }

   private static double railFrameAngle(RailRollRenderHelper.RollFrame frame, double parameter) {
      double roll = frame.core.getRollRadians(parameter);
      return -roll * (frame.parameterIsPosition1ToPosition2 ? 1.0 : -1.0);
   }

   private static double[] parameterTangent(RailGeometryCore core, double parameter) {
      double lo = Math.max(0.0, parameter - 0.5);
      double hi = Math.min(core.getLength(), parameter + 0.5);
      if (Double.isFinite(hi - lo) && !(hi - lo < 1.0E-6)) {
         double[] ahead = core.getPosition(hi, false);
         double[] behind = core.getPosition(lo, false);
         double tangentX = ahead[0] - behind[0];
         double tangentZ = ahead[2] - behind[2];
         double length = Math.sqrt(tangentX * tangentX + tangentZ * tangentZ);
         return Double.isFinite(length) && !(length < 1.0E-6) ? new double[]{tangentX / length, tangentZ / length} : new double[]{0.0, 0.0};
      } else {
         return new double[]{0.0, 0.0};
      }
   }

   public static void appendRailModelRoll(StoredMatrixTransformations storedMatrixTransformations, double x, double y, double z) {
      modelHookAlive = true;
      modelSamples++;
      if (storedMatrixTransformations != null) {
         RailRollRenderHelper.RollFrame frame = SECTION_FRAME.get();
         if (frame != null) {
            double parameter = frame.core.parameterAt(x, z);
            if (Double.isFinite(parameter)) {
               double angle = railFrameAngle(frame, parameter);
               if (angle != 0.0 && Double.isFinite(angle)) {
                  double[] tangent = parameterTangent(frame.core, parameter);
                  if (Double.isFinite(tangent[0]) && Double.isFinite(tangent[1]) && (tangent[0] != 0.0 || tangent[1] != 0.0)) {
                     double axis = Math.atan2(tangent[1], tangent[0]);
                     storedMatrixTransformations.add(graphicsHolder -> {
                        graphicsHolder.rotateYRadians((float)(-axis));
                        graphicsHolder.rotateXRadians((float)angle);
                        graphicsHolder.rotateYRadians((float)axis);
                     });
                     modelRollCount++;
                     reportMissingHooks();
                  }
               }
            }
         }
      }
   }

   private static RailRollRenderHelper.RollFrame frameFor(Rail rail) {
      if (rail == null) {
         return null;
      } else if (!(rail.railMath instanceof UniversalRailMath)) {
         return null;
      } else {
         final UniversalRailMath universalRailMath = (UniversalRailMath) rail.railMath;
         return !universalRailMath.jme$getPose().hasRoll()
            ? null
            : new RailRollRenderHelper.RollFrame(universalRailMath.getGeometryCore(), parameterIsPosition1ToPosition2(rail));
      }
   }

   private static boolean parameterIsPosition1ToPosition2(Rail rail) {
      RailPoseHolder holder = (RailPoseHolder) (Object) rail;
      return holder.jme$railPosition1().compareTo(holder.jme$railPosition2()) <= 0;
   }

   public static void beginVehicleFrame() {
      frameHookAlive = true;
      carFramePositionAndRotation = null;
      carFrameValid = false;
      carFrameRollDegrees = 0.0;
      ridingCarRollDegrees = 0.0;
      ridingCarRollValid = false;
      ridingCarYawRadians = 0.0;
      ridingCarPitchRadians = 0.0;
      pendingBogiePositions = null;
      pendingBogieCarPositionAndRotation = null;
      MinecraftClientData clientData = MinecraftClientData.getInstance();
      List<RailRollRenderHelper.RolledRail> collected = new ArrayList<>();
      if (clientData != null) {
         ObjectIterator var2 = clientData.railWrapperList.values().iterator();

         while (var2.hasNext()) {
            RailWrapper wrapper = (RailWrapper)var2.next();
            if (wrapper != null) {
               Rail rail = wrapper.getRail();
               if (rail != null) {
                  RailMath railMath = rail.railMath;
                  if (railMath instanceof UniversalRailMath) {
                     UniversalRailMath universalRailMath = (UniversalRailMath)railMath;
                     if (universalRailMath.jme$getPose().hasRoll()) {
                        collected.add(new RailRollRenderHelper.RolledRail(universalRailMath.getGeometryCore(), parameterIsPosition1ToPosition2(rail)));
                     }
                  }
               }
            }
         }
      }

      frameRolledRails = collected;
      if (!collected.isEmpty()) {
         rolledRailEvidence = true;
      }

      frameSamples++;
      reportMissingHooks();
   }

   private static void reportMissingHooks() {
      // There is no watchdog for hooks that never fire: MAGIC's rail mixins are optional (require = 0).
   }

   private static boolean allRollHooksMissing() {
      return !railSectionHookAlive
         && !endRailSectionHookAlive
         && !scheduleHookAlive
         && !drawQuadHookAlive
         && !modelHookAlive
         && !frameHookAlive
         && !carFrameHookAlive
         && !connectionHookAlive;
   }

   public static void beginCarFrame(PositionAndRotation absoluteVehicleCarPositionAndRotation) {
      beginCarFrame(absoluteVehicleCarPositionAndRotation, false);
   }

   public static void beginCarFrame(PositionAndRotation absoluteVehicleCarPositionAndRotation, boolean isRidingCar) {
      carFrameHookAlive = true;
      carFrameSamples++;
      carFramePositionAndRotation = absoluteVehicleCarPositionAndRotation;
      carFrameValid = false;
      carFrameRollDegrees = 0.0;
      if (absoluteVehicleCarPositionAndRotation == null) {
         reportMissingHooks();
      } else {
         if (pendingBogieCarPositionAndRotation == absoluteVehicleCarPositionAndRotation) {
            List<?> bogiePositions = pendingBogiePositions;
            double sum = 0.0;
            int count = 0;
            if (bogiePositions != null) {
               for (Object element : bogiePositions) {
                  if (element instanceof PositionAndRotation) {
                     sum += rollDegreesAtPoint((PositionAndRotation)element);
                     count++;
                  }
               }
            }

            if (count > 0) {
               double averaged = sum / (double)count;
               if (Double.isFinite(averaged)) {
                  carFrameRollDegrees = averaged;
                  carFrameValid = true;
                  if (isRidingCar) {
                     ridingCarRollDegrees = averaged;
                     ridingCarRollValid = true;
                     jme$cacheRidingCarOrientation(absoluteVehicleCarPositionAndRotation);
                  }

                  reportMissingHooks();
                  return;
               }
            }
         }

         carFrameRollDegrees = rollDegreesAtPoint(absoluteVehicleCarPositionAndRotation);
         carFrameValid = true;
         if (isRidingCar) {
            ridingCarRollDegrees = carFrameRollDegrees;
            ridingCarRollValid = true;
            jme$cacheRidingCarOrientation(absoluteVehicleCarPositionAndRotation);
         }

         reportMissingHooks();
      }
   }

   private static void jme$cacheRidingCarOrientation(PositionAndRotation positionAndRotation) {
      double yaw = positionAndRotation.yaw;
      double pitch = positionAndRotation.pitch;
      ridingCarYawRadians = Double.isFinite(yaw) ? yaw : 0.0;
      ridingCarPitchRadians = Double.isFinite(pitch) ? pitch : 0.0;
   }

   public static void captureBogieSource(ObjectObjectImmutablePair<?, ?> vehicleCarDetails) {
      bogieFrameHookAlive = true;
      bogieFrameSamples++;
      pendingBogiePositions = null;
      pendingBogieCarPositionAndRotation = null;
      if (vehicleCarDetails != null && vehicleCarDetails.right() instanceof ObjectObjectImmutablePair) {
         ObjectObjectImmutablePair<?, ?> carDetails = (ObjectObjectImmutablePair<?, ?>)vehicleCarDetails.right();
         if (carDetails.left() instanceof List) {
            pendingBogiePositions = (List<?>)carDetails.left();
         }

         if (carDetails.right() instanceof PositionAndRotation) {
            pendingBogieCarPositionAndRotation = (PositionAndRotation)carDetails.right();
         }
      }

      reportMissingHooks();
   }

   public static double getConnectionRollDegrees(PositionAndRotation connectionPositionAndRotation, boolean useOffset) {
      connectionHookAlive = true;
      connectionSamples++;
      return useOffset ? carBodyRollDegrees(connectionPositionAndRotation) : currentCarRollDegrees();
   }

   private static double currentCarRollDegrees() {
      return carFrameValid ? carFrameRollDegrees : 0.0;
   }

   public static double getCurrentCarRollDegrees() {
      ridingPositionHookAlive = true;
      return currentCarRollDegrees();
   }

   public static void probeCameraTiltFrame() {
      cameraTiltHookAlive = true;
      reportMissingHooks();
   }

   public static double getCameraRollDegrees() {
      if (!CAMERA_TILT_ENABLED) {
         return 0.0;
      } else if (!ridingCarRollValid) {
         return 0.0;
      } else if (!isPlayerRidingMtrVehicle()) {
         return 0.0;
      } else {
         double baseDegrees = ridingCarRollDegrees;
         if (Double.isFinite(baseDegrees) && baseDegrees != 0.0) {
            double angleDegrees = baseDegrees * 1.0;
            if (Double.isFinite(angleDegrees) && !(Math.abs(angleDegrees) < 0.001)) {
               cameraTiltAppliedSamples++;
               return angleDegrees;
            } else {
               return 0.0;
            }
         } else {
            return 0.0;
         }
      }
   }

   public static double[] getCameraTiltAxis() {
      if (!ridingCarRollValid) {
         return null;
      } else {
         double yaw = ridingCarYawRadians;
         double pitch = ridingCarPitchRadians;
         if (Double.isFinite(yaw) && Double.isFinite(pitch)) {
            double cosPitch = Math.cos(pitch);
            double axisX = cosPitch * Math.sin(yaw);
            double axisY = Math.sin(pitch);
            double axisZ = cosPitch * Math.cos(yaw);
            double length = Math.sqrt(axisX * axisX + axisY * axisY + axisZ * axisZ);
            return length > 1.0E-6 && Double.isFinite(length) ? new double[]{axisX / length, axisY / length, axisZ / length} : null;
         } else {
            return null;
         }
      }
   }

   private static boolean isPlayerRidingMtrVehicle() {
      MinecraftClientData clientData = MinecraftClientData.getInstance();
      if (clientData == null) {
         return false;
      } else {
         ObjectIterator var1 = clientData.vehicles.iterator();

         while (var1.hasNext()) {
            VehicleExtension vehicle = (VehicleExtension)var1.next();
            if (vehicle != null && VehicleRidingMovement.isRiding(vehicle.getId())) {
               return true;
            }
         }

         return false;
      }
   }

   public static void applyTrainRoll(StoredMatrixTransformations storedMatrixTransformations, PositionAndRotation positionAndRotation, boolean useOffset) {
      if (storedMatrixTransformations != null) {
         double rollDegrees;
         if (useOffset) {
            rollDegrees = carBodyRollDegrees(positionAndRotation);
         } else {
            ridingBodyRollSamples++;
            rollDegrees = currentCarRollDegrees();
         }

         if (Double.isFinite(rollDegrees) && rollDegrees != 0.0) {
            storedMatrixTransformations.add(graphicsHolder -> graphicsHolder.rotateZDegrees((float)rollDegrees));
         }
      }
   }

   private static double carBodyRollDegrees(PositionAndRotation positionAndRotation) {
      return positionAndRotation != null && carFrameValid && positionAndRotation == carFramePositionAndRotation
         ? carFrameRollDegrees
         : rollDegreesAtPoint(positionAndRotation);
   }

   private static double rollDegreesAtPoint(PositionAndRotation positionAndRotation) {
      List<RailRollRenderHelper.RolledRail> candidates = frameRolledRails;
      if (!candidates.isEmpty() && positionAndRotation != null) {
         Vector position = positionAndRotation.position;
         if (position == null) {
            return 0.0;
         } else {
            double forwardX = Math.sin(positionAndRotation.yaw);
            double forwardZ = Math.cos(positionAndRotation.yaw);
            RailRollRenderHelper.RolledRail best = null;
            double bestParameter = 0.0;
            double bestHorizontal = Double.MAX_VALUE;
            double bestAlignment = 0.0;

            for (RailRollRenderHelper.RolledRail candidate : candidates) {
               double parameter = candidate.core.parameterAt(position.x, position.z);
               double[] center = candidate.core.getPosition(parameter, false);
               if (Double.isFinite(parameter)
                  && Double.isFinite(center[0])
                  && Double.isFinite(center[1])
                  && Double.isFinite(center[2])
                  && !(Math.abs(center[1] - position.y) > 1.0)) {
                  double dx = center[0] - position.x;
                  double dz = center[2] - position.z;
                  double horizontal = dx * dx + dz * dz;
                  if (!(horizontal > 2.25)) {
                     double[] tangent = candidate.tangent(parameter);
                     double alignment = forwardX * tangent[0] + forwardZ * tangent[1];
                     if (Double.isFinite(alignment) && !(Math.abs(alignment) < 0.9) && horizontal < bestHorizontal) {
                        bestHorizontal = horizontal;
                        best = candidate;
                        bestParameter = parameter;
                        bestAlignment = alignment;
                     }
                  }
               }
            }

            if (best == null) {
               return 0.0;
            } else {
               double roll = best.core.getRollRadians(bestParameter);
               if (Double.isFinite(roll) && roll != 0.0) {
                  boolean forwardIsPosition1ToPosition2 = bestAlignment >= 0.0 == best.parameterIsPosition1ToPosition2;
                  return -Math.toDegrees(roll) * (forwardIsPosition1ToPosition2 ? 1.0 : -1.0);
               } else {
                  return 0.0;
               }
            }
         }
      } else {
         return 0.0;
      }
   }

   private static final class RollFrame {
      private final RailGeometryCore core;
      private final boolean parameterIsPosition1ToPosition2;

      private RollFrame(RailGeometryCore core, boolean parameterIsPosition1ToPosition2) {
         this.core = core;
         this.parameterIsPosition1ToPosition2 = parameterIsPosition1ToPosition2;
      }
   }

   private static final class RolledRail {
      private final RailGeometryCore core;
      private final boolean parameterIsPosition1ToPosition2;

      private RolledRail(RailGeometryCore core, boolean parameterIsPosition1ToPosition2) {
         this.core = core;
         this.parameterIsPosition1ToPosition2 = parameterIsPosition1ToPosition2;
      }

      private double[] tangent(double parameter) {
         return RailRollRenderHelper.parameterTangent(this.core, parameter);
      }
   }
}
