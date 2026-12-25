package org.justnoone.jme.passengers.render;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.block.DoorBlock;
import net.minecraft.util.math.BlockPos;
import net.minecraft.block.BlockState;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.state.property.Property;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;

public final class GateVisual {
   private static final int HOLD_TICKS = 30;
   private static final double PLAYER_GUARD = 3.0;
   private static final List<GateVisual.Override> ACTIVE = new ArrayList<>();

   private GateVisual() {
   }

   public static void open(ClientWorld world, BlockPos pos) {
      if (world != null && !playerNearby(world, pos)) {
         for (GateVisual.Override o : ACTIVE) {
            if (o.pos.equals(pos)) {
               o.ticksLeft = 30;
               return;
            }
         }

         BlockState state = world.getBlockState(pos);
         BlockState opened = opened(state);
         if (opened != null && opened != state) {
            apply(world, pos, state, opened);
            if (state.getBlock() instanceof DoorBlock && state.contains(DoorBlock.HALF)) {
               BlockPos other = state.get(DoorBlock.HALF) == DoubleBlockHalf.LOWER ? pos.up() : pos.down();
               BlockState otherState = world.getBlockState(other);
               if (otherState.getBlock() == state.getBlock()) {
                  BlockState otherOpened = opened(otherState);
                  if (otherOpened != null && otherOpened != otherState) {
                     apply(world, other, otherState, otherOpened);
                  }
               }
            }
         }
      }
   }

   private static void apply(ClientWorld world, BlockPos pos, BlockState original, BlockState replaced) {
      world.setBlockState(pos, replaced, 2);
      ACTIVE.add(new GateVisual.Override(pos.toImmutable(), original, replaced));
   }

   @SuppressWarnings({"unchecked", "rawtypes"})
   private static BlockState withValue(BlockState state, Property<?> property, Object value) {
      return (BlockState)state.with((Property)property, (Comparable)value);
   }

   private static BlockState opened(BlockState state) {
      for (Property<?> property : state.getProperties()) {
         if (property.getName().equals("open")) {
            if (property.getType() == Boolean.class) {
               return withValue(state, property, Boolean.TRUE);
            }

            Optional<?> value = property.parse("open");
            if (value.isPresent()) {
               return withValue(state, property, value.get());
            }

            return null;
         }
      }

      return null;
   }

   private static boolean playerNearby(ClientWorld world, BlockPos pos) {
      double cx = (double)pos.getX() + 0.5;
      double cy = (double)pos.getY() + 0.5;
      double cz = (double)pos.getZ() + 0.5;

      for (PlayerEntity player : world.getPlayers()) {
         if (player.squaredDistanceTo(cx, cy, cz) < 9.0) {
            return true;
         }
      }

      return false;
   }

   public static void tick() {
      if (!ACTIVE.isEmpty()) {
         ClientWorld world = MinecraftClient.getInstance().world;

         for (int i = ACTIVE.size() - 1; i >= 0; i--) {
            GateVisual.Override o = ACTIVE.get(i);
            if (world == null) {
               ACTIVE.remove(i);
            } else {
               BlockState current = world.getBlockState(o.pos);
               if (current != o.replaced) {
                  ACTIVE.remove(i);
               } else if (--o.ticksLeft <= 0) {
                  world.setBlockState(o.pos, o.original, 2);
                  ACTIVE.remove(i);
               }
            }
         }
      }
   }

   public static void reset() {
      ClientWorld world = MinecraftClient.getInstance().world;
      if (world != null) {
         for (GateVisual.Override o : ACTIVE) {
            if (world.getBlockState(o.pos) == o.replaced) {
               world.setBlockState(o.pos, o.original, 2);
            }
         }
      }

      ACTIVE.clear();
   }

   private static final class Override {
      final BlockPos pos;
      final BlockState original;
      final BlockState replaced;
      int ticksLeft;

      Override(BlockPos pos, BlockState original, BlockState replaced) {
         this.pos = pos;
         this.original = original;
         this.replaced = replaced;
         this.ticksLeft = 30;
      }
   }
}
