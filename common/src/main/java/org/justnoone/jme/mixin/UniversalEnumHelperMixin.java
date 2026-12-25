package org.justnoone.jme.mixin;

import org.justnoone.jme.rail.universal.FreeAngle;

import org.mtr.core.tool.Angle;
import org.mtr.core.tool.EnumHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

@Mixin(
   value = {EnumHelper.class},
   remap = false
)
public interface UniversalEnumHelperMixin {
   @Overwrite
   static <T extends Enum<T>> T valueOf(T defaultValue, String name) {
      try {
         return Enum.valueOf(defaultValue.getDeclaringClass(), name);
      } catch (Exception var9) {
         if (defaultValue != null && defaultValue.getDeclaringClass() == Angle.class && name != null) {
            String trimmed = name.trim();
            if (trimmed.length() > 1) {
               char prefix = trimmed.charAt(0);
               if (prefix == 'D' || prefix == 'R') {
                  try {
                     double value = Double.parseDouble(trimmed.substring(1));
                     T result = (T)(prefix == 'D' ? FreeAngle.fromDegrees(value) : FreeAngle.fromRadians(value));
                     return result;
                  } catch (NumberFormatException var8) {
                  }
               }
            }
         }

         return defaultValue;
      }
   }
}
