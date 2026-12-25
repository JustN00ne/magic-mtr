package org.justnoone.jme.passengers.util;

public final class Hash {
   private Hash() {
   }

   public static long of(long... keys) {
      long h = -7046029254386353131L;

      for (long k : keys) {
         h ^= k;
         h = mix(h);
      }

      return h;
   }

   public static long mix(long z) {
      z = (z ^ z >>> 30) * -4658895280553007687L;
      z = (z ^ z >>> 27) * -7723592293110705685L;
      return z ^ z >>> 31;
   }

   public static double unit(long h) {
      return (double)(h >>> 11) * 1.110223E-16F;
   }

   public static double unit(long... keys) {
      return unit(of(keys));
   }

   public static int nextInt(long h, int bound) {
      return bound <= 0 ? 0 : (int)(unit(h) * (double)bound);
   }

   public static double smoothNoise(long key, double t) {
      long bucket = (long)Math.floor(t);
      double f = t - (double)bucket;
      double a = unit(of(key, bucket, 81L));
      double b = unit(of(key, bucket + 1L, 81L));
      double s = f * f * (3.0 - 2.0 * f);
      return a + (b - a) * s;
   }
}
