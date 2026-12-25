package org.justnoone.jme.passengers.live;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

public final class LiveData {
   public static final int VERSION = 2;
   private static final int VALUES = 6;
   private static volatile Map<Long, LiveData.Entry> current;
   private static Map<Long, LiveData.Entry> incoming;
   private static volatile long receivedAt;

   private LiveData() {
   }

   public static boolean active() {
      Map var0 = current;
      return var0 != null && !var0.isEmpty();
   }

   public static LiveData.Entry get(long var0) {
      Map var2 = current;
      return var2 == null ? null : (LiveData.Entry)var2.get(var0);
   }

   public static int size() {
      Map var0 = current;
      return var0 == null ? 0 : var0.size();
   }

   public static long ageMillis() {
      return receivedAt == 0L ? -1L : System.currentTimeMillis() - receivedAt;
   }

   public static synchronized void clear() {
      current = null;
      incoming = null;
      receivedAt = 0L;
   }

   public static synchronized void receive(byte[] var0) {
      if (var0 != null && var0.length >= 6) {
         try {
            try (DataInputStream var1 = new DataInputStream(new ByteArrayInputStream(var0))) {
               if (var1.readByte() != 2) {
                  return;
               }

               byte var2 = var1.readByte();
               int var3 = var1.readInt();
               if (var3 >= 0 && (long)var0.length >= 6L + (long)var3 * 32L) {
                  if ((var2 & 1) != 0 || incoming == null) {
                     incoming = new HashMap<>();
                  }

                  for (int var4 = 0; var4 < var3; var4++) {
                     long var5 = var1.readLong();
                     float[] var7 = new float[6];

                     for (int var8 = 0; var8 < 6; var8++) {
                        var7[var8] = var1.readFloat();
                     }

                     incoming.put(var5, new LiveData.Entry(var7));
                  }

                  if ((var2 & 2) != 0) {
                     current = incoming;
                     incoming = null;
                     receivedAt = System.currentTimeMillis();
                  }

                  return;
               }
            }
         } catch (IOException var11) {
            incoming = null;
         }
      }
   }

   public static final class Entry {
      public final float level;
      public final float load;
      public final float alight;
      public final float transfer;
      public final float left;
      public final float alightLevel;

      Entry(float[] var1) {
         this.level = clamp(var1[0], 3.0F);
         this.load = clamp(var1[1], 2.0F);
         this.alight = clamp(var1[2], 1.0F);
         this.transfer = clamp(var1[3], 1.0F);
         this.left = clamp(var1[4], 1.0F);
         this.alightLevel = clamp(var1[5], 3.0F);
      }

      private static float clamp(float var0, float var1) {
         return Float.isNaN(var0) ? 0.0F : Math.max(0.0F, Math.min(var1, var0));
      }
   }
}
