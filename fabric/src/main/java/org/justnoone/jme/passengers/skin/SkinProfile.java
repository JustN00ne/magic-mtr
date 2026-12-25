package org.justnoone.jme.passengers.skin;

import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.util.Identifier;

public final class SkinProfile {
   public static final SkinProfile DEFAULT = new SkinProfile("Steve", DefaultSkinHelper.getTexture(), false, false);
   public final String name;
   public final Identifier texture;
   public final boolean slim;
   public final boolean resolved;

   public SkinProfile(String name, Identifier texture, boolean slim, boolean resolved) {
      this.name = name;
      this.texture = texture;
      this.slim = slim;
      this.resolved = resolved;
   }
}
