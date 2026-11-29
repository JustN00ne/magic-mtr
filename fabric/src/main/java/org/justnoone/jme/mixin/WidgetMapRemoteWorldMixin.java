package org.justnoone.jme.mixin;

import org.justnoone.jme.client.DashboardRemoteMap;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.mapper.GuiDrawing;
import org.mtr.mod.screen.WidgetMap;
import org.mtr.mod.screen.WorldMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The world map of the server's web map under the MTR dashboard's own map (which only has the chunks this client has
 * loaded, drawn on top of it). Top view only: the web map's world map is a view from above.
 */
@Mixin(value = WidgetMap.class, remap = false)
public abstract class WidgetMapRemoteWorldMixin {

    @Shadow
    private double scale;
    @Shadow
    private double centerX;
    @Shadow
    private double centerY;

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lorg/mtr/mod/screen/WorldMap;forEachTile(Ljava/util/function/Consumer;)V"), remap = false, require = 0)
    private void jme$drawRemoteWorld(GraphicsHolder graphicsHolder, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        final WidgetMap self = (WidgetMap) (Object) this;
        if (!self.isMapOverlayMode(WorldMap.MapOverlayMode.TOP_VIEW)) {
            return;
        }
        try {
            final double halfWidth = self.getWidth2() / 2D / Math.max(1e-6, scale);
            final double halfHeight = self.getHeight2() / 2D / Math.max(1e-6, scale);
            final GuiDrawing guiDrawing = new GuiDrawing(graphicsHolder);
            final WidgetMapAccessor accessor = (WidgetMapAccessor) (Object) this;
            DashboardRemoteMap.drawWorld(centerX - halfWidth, centerY - halfHeight, centerX + halfWidth, centerY + halfHeight, scale,
                    (textureId, x1, z1, x2, z2) -> accessor.jme$drawTextureFromWorldCoords(guiDrawing, textureId, x1, z1, x2, z2));
        } catch (Throwable ignored) {
            // The dashboard keeps working without the web map's world map.
        }
    }
}
