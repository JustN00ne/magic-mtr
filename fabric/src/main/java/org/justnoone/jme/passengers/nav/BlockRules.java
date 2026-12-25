package org.justnoone.jme.passengers.nav;

import org.justnoone.jme.passengers.config.CrowdConfig;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.BlockView;
import net.minecraft.block.Block;
import net.minecraft.block.DoorBlock;
import net.minecraft.util.math.BlockPos;
import net.minecraft.block.FenceGateBlock;
import net.minecraft.util.math.Box;
import net.minecraft.block.StairsBlock;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.block.BlockState;
import net.minecraft.state.property.Property;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Direction.Axis;
import org.mtr.mod.block.BlockLiftDoor;
import org.mtr.mod.block.BlockLiftDoorOdd;
import org.mtr.mod.block.BlockPSDAPGDoorBase;
import org.mtr.mod.block.BlockTicketBarrier;
import org.mtr.mod.block.PlatformHelper;

public final class BlockRules {
   private static final Map<Block, BlockRules.Kind> BY_BLOCK = new IdentityHashMap<>();
   private static final Map<Block, Boolean> PLATFORM_MARKER = new IdentityHashMap<>();
   private static final Map<Block, Boolean> SOFT_GROUND = new IdentityHashMap<>();
   private static final Map<Block, Boolean> BENCH = new IdentityHashMap<>();
   private static final Map<Block, Boolean> SCREEN = new IdentityHashMap<>();
   private static final Map<Block, Boolean> THIN = new IdentityHashMap<>();
   private static final String[] PLATFORM_INTERFACES = new String[]{
      "com.fangsu.blocks.IBlockPlatform", "team.dovecotmc.metropolis.block.interfaces.IBlockPlatform"
   };
   private static final String[] DOOR_INTERFACES = new String[]{"team.dovecotmc.old.metropolis.block.interfaces.IBlockMTRPlatformDoor"};
   private static final Map<BlockState, Boolean> STAIRS_BY_STATE = new IdentityHashMap<>();
   private static final Map<Block, Boolean> STAIRS_BY_ID = new IdentityHashMap<>();

   private BlockRules() {
   }

   public static BlockRules.Kind kind(BlockState state, BlockView world, BlockPos pos) {
      if (state.isAir()) {
         return BlockRules.Kind.AIR;
      } else {
         Block block = state.getBlock();
         if (!(block instanceof DoorBlock) && !(block instanceof FenceGateBlock)) {
            BlockRules.Kind known;
            synchronized (BY_BLOCK) {
               if (BY_BLOCK.containsKey(block)) {
                  known = BY_BLOCK.get(block);
               } else {
                  known = classify(block);
                  BY_BLOCK.put(block, known);
               }
            }

            if (known != null) {
               return known;
            } else {
               VoxelShape shape = state.getCollisionShape(world, pos);
               if (shape.isEmpty()) {
                  return BlockRules.Kind.AIR;
               } else {
                  return CrowdConfig.get().thinObstaclePenalty > 0.0 && isThinObstacle(block) ? BlockRules.Kind.THIN : BlockRules.Kind.SOLID;
               }
            }
         } else {
            return BlockRules.Kind.DOOR;
         }
      }
   }

   private static BlockRules.Kind classify(Block block) {
      Identifier id = org.justnoone.jme.compat.PassengerCompat.blockId(block);
      String path = id.getPath();
      if (block instanceof BlockTicketBarrier) {
         return BlockRules.Kind.GATE;
      } else if (!(block instanceof BlockLiftDoor)
         && !(block instanceof BlockLiftDoorOdd)
         && (!"mtr".equals(id.getNamespace()) || !path.startsWith("lift_door"))) {
         if (block instanceof BlockPSDAPGDoorBase || implementsAny(block, DOOR_INTERFACES)) {
            return BlockRules.Kind.TRAIN_DOOR;
         } else if ("mtr".equals(id.getNamespace()) && path.equals("escalator_step")) {
            return BlockRules.Kind.ESCALATOR;
         } else if ((path.contains("ticket_barrier") || path.contains("turnstile") || path.contains("fare_gate") || path.contains("faregate"))
            && !path.contains("cover")
            && !path.contains("side")) {
            return BlockRules.Kind.GATE;
         } else if (path.contains("psd_door")
            || path.contains("apg_door")
            || path.contains("psd_jr_door")
            || path.contains("screendoor_door")
            || path.contains("platform_door")) {
            return BlockRules.Kind.TRAIN_DOOR;
         } else if (!path.equals("security_door") && !path.contains("metal_detection_door") && !path.contains("security_gate")) {
            return path.contains("elevator_door") ? BlockRules.Kind.LIFT_DOOR : null;
         } else {
            return BlockRules.Kind.DOOR;
         }
      } else {
         return BlockRules.Kind.LIFT_DOOR;
      }
   }

   public static boolean isPlatformMarker(Block block) {
      synchronized (PLATFORM_MARKER) {
         Boolean known = PLATFORM_MARKER.get(block);
         if (known != null) {
            return known;
         } else {
            boolean marker;
            if (!(block instanceof PlatformHelper)
               && !(block instanceof BlockPSDAPGDoorBase)
               && !implementsAny(block, PLATFORM_INTERFACES)
               && !implementsAny(block, DOOR_INTERFACES)) {
               Identifier id = org.justnoone.jme.compat.PassengerCompat.blockId(block);
               String path = id.getPath();
               BlockRules.Kind kind = classify(block);
               marker = kind == BlockRules.Kind.TRAIN_DOOR
                  || path.startsWith("platform") && !path.contains("sign") && !path.contains("door") && !path.contains("screen");
            } else {
               marker = true;
            }

            PLATFORM_MARKER.put(block, marker);
            return marker;
         }
      }
   }

   private static boolean implementsAny(Block block, String[] interfaceNames) {
      for (Class<?> c = block.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
         for (Class<?> i : c.getInterfaces()) {
            if (implementsAny(i, interfaceNames)) {
               return true;
            }
         }
      }

      return false;
   }

   private static boolean implementsAny(Class<?> type, String[] interfaceNames) {
      for (String name : interfaceNames) {
         if (type.getName().equals(name)) {
            return true;
         }
      }

      for (Class<?> i : type.getInterfaces()) {
         if (implementsAny(i, interfaceNames)) {
            return true;
         }
      }

      return false;
   }

   public static boolean isSoftGround(Block block) {
      return matches(block, SOFT_GROUND, CrowdConfig.get().softGroundBlocks, false);
   }

   public static boolean isBench(Block block) {
      return matches(block, BENCH, CrowdConfig.get().benchBlocks, false);
   }

   public static boolean isScreen(Block block) {
      return matches(block, SCREEN, CrowdConfig.get().screenBlocks, true);
   }

   /** Not cached: only a station's block entities are asked about. */
   public static boolean isEntranceSign(Block block, List<String> names) {
      String path = org.justnoone.jme.compat.PassengerCompat.blockId(block).getPath();
      for (String name : names) {
         if (name != null && !name.isEmpty() && path.contains(name)) {
            return true;
         }
      }

      return false;
   }

   public static boolean isThinObstacle(Block block) {
      return matches(block, THIN, CrowdConfig.get().thinObstacleBlocks, false);
   }

   private static boolean matches(Block block, Map<Block, Boolean> cache, List<String> entries, boolean substring) {
      synchronized (cache) {
         Boolean known = cache.get(block);
         if (known != null) {
            return known;
         } else {
            Identifier id = org.justnoone.jme.compat.PassengerCompat.blockId(block);
            String path = id.getPath();
            String full = id.getNamespace() + ":" + path;
            boolean hit = false;

            for (String entry : entries) {
               if (entry != null && !entry.isEmpty()) {
                  String target = entry.contains(":") ? full : path;
                  boolean m;
                  if (substring) {
                     m = target.contains(entry.replace("*", ""));
                  } else if (entry.startsWith("*") && entry.endsWith("*") && entry.length() > 2) {
                     m = target.contains(entry.substring(1, entry.length() - 1));
                  } else if (entry.endsWith("*")) {
                     m = target.startsWith(entry.substring(0, entry.length() - 1));
                  } else if (entry.startsWith("*")) {
                     m = target.endsWith(entry.substring(1));
                  } else {
                     m = target.equals(entry);
                  }

                  if (m) {
                     hit = true;
                     break;
                  }
               }
            }

            cache.put(block, hit);
            return hit;
         }
      }
   }

   public static void clearCache() {
      synchronized (BY_BLOCK) {
         BY_BLOCK.clear();
      }

      synchronized (PLATFORM_MARKER) {
         PLATFORM_MARKER.clear();
      }

      synchronized (SOFT_GROUND) {
         SOFT_GROUND.clear();
      }

      synchronized (BENCH) {
         BENCH.clear();
      }

      synchronized (SCREEN) {
         SCREEN.clear();
      }

      synchronized (THIN) {
         THIN.clear();
      }

      synchronized (STAIRS_BY_STATE) {
         STAIRS_BY_STATE.clear();
      }

      synchronized (STAIRS_BY_ID) {
         STAIRS_BY_ID.clear();
      }
   }

   public static boolean passable(BlockRules.Kind kind) {
      return kind == BlockRules.Kind.AIR || kind == BlockRules.Kind.GATE || kind == BlockRules.Kind.DOOR || kind == BlockRules.Kind.THIN;
   }

   public static double shapeTop(BlockState state, BlockView world, BlockPos pos) {
      VoxelShape shape = state.getCollisionShape(world, pos);
      return shape.isEmpty() ? 0.0 : Math.max(0.0, Math.min(1.0, shape.getMax(Axis.Y)));
   }

   public static boolean isWideFloor(BlockState state, BlockView world, BlockPos pos) {
      VoxelShape shape = state.getCollisionShape(world, pos);
      if (shape.isEmpty()) {
         return false;
      } else {
         double w = shape.getMax(Axis.X) - shape.getMin(Axis.X);
         double d = shape.getMax(Axis.Z) - shape.getMin(Axis.Z);
         return w >= 0.75 && d >= 0.75;
      }
   }

   public static boolean isStairs(BlockState state, BlockView world, BlockPos pos) {
      Block block = state.getBlock();
      if (block instanceof StairsBlock) {
         return true;
      } else if (matches(block, STAIRS_BY_ID, CrowdConfig.get().stairsBlocks, false)) {
         return true;
      } else if (!CrowdConfig.get().detectStairsByShape) {
         return false;
      } else {
         synchronized (STAIRS_BY_STATE) {
            Boolean known = STAIRS_BY_STATE.get(state);
            if (known != null) {
               return known;
            }
         }

         boolean stairs = false;
         VoxelShape shape = state.getCollisionShape(world, pos);
         if (!shape.isEmpty() && isWideFloor(state, world, pos)) {
            double lowest = Double.MAX_VALUE;
            double highest = 0.0;
            int boxes = 0;

            for (Box box : shape.getBoundingBoxes()) {
               lowest = Math.min(lowest, box.maxY);
               highest = Math.max(highest, box.maxY);
               boxes++;
            }

            stairs = boxes >= 2 && lowest <= 0.6 && highest >= 0.9;
         }

         synchronized (STAIRS_BY_STATE) {
            STAIRS_BY_STATE.put(state, stairs);
            return stairs;
         }
      }
   }

   private static <T extends Comparable<T>> String valueName(BlockState state, Property<T> property) {
      return property.name(state.get(property));
   }

   public static String property(BlockState state, String name) {
      for (Property<?> property : state.getProperties()) {
         if (property.getName().equals(name)) {
            return valueName(state, property);
         }
      }

      return null;
   }

   public static int[] facingVector(String facing) {
      if (facing == null) {
         return null;
      } else {
         switch (facing) {
            case "north":
               return new int[]{0, -1};
            case "south":
               return new int[]{0, 1};
            case "west":
               return new int[]{-1, 0};
            case "east":
               return new int[]{1, 0};
            default:
               return null;
         }
      }
   }

   public static boolean isMtrEntranceBarrier(BlockState state) {
      String path = org.justnoone.jme.compat.PassengerCompat.blockId(state.getBlock()).getPath();
      return path.contains("ticket_barrier") && path.contains("entrance");
   }

   public static boolean isMtrExitBarrier(BlockState state) {
      String path = org.justnoone.jme.compat.PassengerCompat.blockId(state.getBlock()).getPath();
      return path.contains("ticket_barrier") && path.contains("exit");
   }

   public static enum Kind {
      AIR,
      SOLID,
      GATE,
      DOOR,
      TRAIN_DOOR,
      LIFT_DOOR,
      ESCALATOR,
      THIN;
   }
}
