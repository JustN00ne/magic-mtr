package org.justnoone.jme.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Exempts MAGIC's block entities from Sodium Extras' block entity distance culling
 * ({@code [embeddiumextras.performance.distanceCulling.tileEntities]} in {@code sodiumextras-client.toml}).
 * <p>
 * That option cancels every block entity whose block is more than {@code cullingMaxDistanceY} blocks above or below
 * the camera (32 by default, measured from 4 blocks below the camera, so a block 28 blocks below disappears) or more
 * than {@code sqrt(cullingMaxDistanceX)} blocks away horizontally (64 by default), before the block entity's renderer
 * is even asked. Since the axle counter, crossings, gates and signals became OBJ models drawn by block entity renderers
 * (they used to be baked into the chunk), they vanished around 30 blocks away, whatever MAGIC's own
 * {@code block_entity_render_distance_max} said. MAGIC's block entities are treated as if {@code "jme:*"} were in that
 * option's {@code whitelist}, so MAGIC's own render distance applies to them; the file itself is not changed.
 * <p>
 * Applied only when Sodium Extras is installed ({@code @Pseudo}); the injector is optional, so another Sodium Extras
 * version that changes this method just turns this off. Its arguments (a Minecraft {@code Identifier} and a Forge
 * config value) are taken as {@code Object}, so no Minecraft or Forge name is involved.
 */
@Pseudo
@Mixin(targets = "toni.sodiumextras.EmbyTools", remap = false)
public abstract class SodiumExtrasWhitelistMixin {

    private static final String JME_NAMESPACE_PREFIX = "jme:";
    private static volatile boolean jme$logged;
    private static volatile Object jme$tileEntityWhitelist;
    private static volatile boolean jme$tileEntityWhitelistRead;

    @Inject(method = "isWhitelisted", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void jme$whitelistMagicBlockEntities(@Coerce Object id, @Coerce Object whitelist, CallbackInfoReturnable<Boolean> cir) {
        if (id == null || !String.valueOf(id).startsWith(JME_NAMESPACE_PREFIX) || !jme$isTileEntityWhitelist(whitelist)) {
            return;
        }
        if (!jme$logged) {
            jme$logged = true;
            org.apache.logging.log4j.LogManager.getLogger("MAGIC").info("[MAGIC] Sodium Extras: MAGIC's block entities are exempt from its block entity distance culling; MAGIC's block_entity_render_distance_max applies");
        }
        cir.setReturnValue(true);
    }

    /**
     * Whether this is the block entity whitelist (the same method checks the entity whitelist). If Sodium Extras'
     * config class cannot be read, every {@code jme:} id is exempt.
     */
    private static boolean jme$isTileEntityWhitelist(Object whitelist) {
        if (!jme$tileEntityWhitelistRead) {
            try {
                jme$tileEntityWhitelist = Class.forName("toni.sodiumextras.EmbyConfig").getField("tileEntityWhitelist").get(null);
            } catch (Throwable ignored) {
                jme$tileEntityWhitelist = null;
            }
            jme$tileEntityWhitelistRead = true;
        }
        final Object tileEntityWhitelist = jme$tileEntityWhitelist;
        return tileEntityWhitelist == null || tileEntityWhitelist == whitelist;
    }
}
