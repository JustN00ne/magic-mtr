package org.justnoone.jme.mixin;

import org.justnoone.jme.client.screen.MagicGuiScale;
import org.justnoone.jme.client.ui.OverlayClickHandler;
import org.mtr.mapping.holder.ScreenAbstractMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ScreenAbstractMapping.class, remap = false)
public abstract class ScreenAbstractMappingOverlayClickMixin {

    // Screen#init(), which calls init2: under its name in development and its intermediary name in the game (the same in
    // every version). MTR's classes are not remapped by the mixin processor.
    @Inject(method = {"init()V", "method_25426()V"}, at = @At("HEAD"), remap = false, require = 1)
    private void jme$fitGuiScale(CallbackInfo ci) {
        MagicGuiScale.fit((ScreenAbstractMapping) (Object) this);
    }

    @Inject(method = "removed2", at = @At("HEAD"), remap = false)
    private void jme$restoreGuiScale(CallbackInfo ci) {
        MagicGuiScale.restore((ScreenAbstractMapping) (Object) this);
    }

    @Inject(method = "mouseClicked2", at = @At("HEAD"), cancellable = true, remap = false)
    private void jme$dispatchOverlayMouseClicks(double mouseX, double mouseY, int button, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof OverlayClickHandler) {
            if (((OverlayClickHandler) (Object) this).jme$handleOverlayClick(mouseX, mouseY, button)) {
                cir.setReturnValue(true);
            }
        }
    }
}
