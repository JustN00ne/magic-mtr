/*
 * Universal rails. Licence notices: THIRD_PARTY_NOTICES (in the jar).
 */
package org.justnoone.jme.mixin;

import org.justnoone.jme.client.render.RailRollRenderHelper;
import org.mtr.core.data.Rail;
import org.mtr.mapping.holder.Direction;
import org.mtr.mapping.holder.Identifier;
import org.mtr.mapping.holder.Vector3d;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mod.render.MainRenderer;
import org.mtr.mod.render.QueuedRenderLayer;
import org.mtr.mod.render.RenderRails;
import org.mtr.mod.render.StoredMatrixTransformations;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BiConsumer;

/**
 * Draws rails with roll (superelevation, or a rail's own tilt) rolled about their centre line. The lambdas are MTR
 * 4.0.5's own; where one is not found (1.16.5 lacks two) its part is skipped and the rail is drawn flat.
 */
@Mixin(value = RenderRails.class, remap = false)
public class UniversalRenderRailsMixin {

    private static final String RENDER_RAIL_STANDARD = "renderRailStandard(Lorg/mtr/mapping/holder/ClientWorld;Lorg/mtr/core/data/Rail;FLorg/mtr/mod/render/RenderRails$RenderState;FLorg/mtr/mapping/holder/Identifier;FFFF)V";

    @Inject(method = RENDER_RAIL_STANDARD, at = @At("RETURN"), require = 0, remap = false)
    private static void jme$endRailSection(CallbackInfo ci) {
        RailRollRenderHelper.endRailSection();
    }

    @ModifyVariable(method = RENDER_RAIL_STANDARD, at = @At("HEAD"), argsOnly = true, index = 1, require = 0, remap = false)
    private static Rail jme$captureSectionRail(Rail rail) {
        return RailRollRenderHelper.captureSectionRail(rail);
    }

    @Redirect(method = "lambda$renderRailStandard$19", at = @At(value = "INVOKE", target = "Lorg/mtr/mod/render/MainRenderer;scheduleRender(Lorg/mtr/mapping/holder/Identifier;ZLorg/mtr/mod/render/QueuedRenderLayer;Ljava/util/function/BiConsumer;)V"), require = 0, remap = false)
    private static void jme$scheduleRolledRailQuad(Identifier identifier, boolean flag, QueuedRenderLayer renderLayer, BiConsumer<GraphicsHolder, Vector3d> consumer) {
        MainRenderer.scheduleRender(identifier, flag, renderLayer, RailRollRenderHelper.wrapRailQuad(consumer));
    }

    @Redirect(method = "lambda$renderRailStandard$18", at = @At(value = "INVOKE", target = "Lorg/mtr/mod/client/IDrawing;drawTexture(Lorg/mtr/mapping/mapper/GraphicsHolder;DDDDDDDDDDDDLorg/mtr/mapping/holder/Vector3d;FFFFLorg/mtr/mapping/holder/Direction;II)V"), require = 0, remap = false)
    private static void jme$drawRolledRailQuad(GraphicsHolder graphicsHolder, double x1, double y1, double z1, double x2, double y2, double z2, double x3, double y3, double z3,
                                               double x4, double y4, double z4, Vector3d offset, float u1, float v1, float u2, float v2, Direction facing, int light, int color) {
        RailRollRenderHelper.drawRolledQuad(graphicsHolder, x1, y1, z1, x2, y2, z2, x3, y3, z3, x4, y4, z4, offset, u1, v1, u2, v2, facing, light, color);
    }

    @Redirect(method = "lambda$renderRailStandard$16", at = @At(value = "NEW", target = "(DDD)Lorg/mtr/mod/render/StoredMatrixTransformations;"), require = 0, remap = false)
    private static StoredMatrixTransformations jme$rollRailModel(double x, double y, double z) {
        final StoredMatrixTransformations storedMatrixTransformations = new StoredMatrixTransformations(x, y, z);
        RailRollRenderHelper.appendRailModelRoll(storedMatrixTransformations, x, y, z);
        return storedMatrixTransformations;
    }

    @Inject(method = "render", at = @At("TAIL"), require = 0, remap = false)
    private static void jme$probeRenderFrame(CallbackInfo ci) {
        RailRollRenderHelper.probeRenderFrame();
    }
}
