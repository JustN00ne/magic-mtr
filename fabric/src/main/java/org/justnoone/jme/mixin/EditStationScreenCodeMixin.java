package org.justnoone.jme.mixin;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.PacketByteBuf;
import org.justnoone.jme.network.MagicNetworkingCompat;
import org.justnoone.jme.rail.MagicRailConstants;
import org.justnoone.jme.rail.StationCodeRegistry;
import org.mtr.core.data.NameColorDataBase;
import org.mtr.core.data.Station;
import org.mtr.mapping.holder.ClickableWidget;
import org.mtr.mapping.holder.MutableText;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.mapper.ScreenExtension;
import org.mtr.mapping.mapper.TextFieldWidgetExtension;
import org.mtr.mapping.mapper.TextHelper;
import org.mtr.mapping.tool.TextCase;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.data.IGui;
import org.mtr.mod.screen.EditStationScreen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Method;

/**
 * A "Code" field (up to {@link StationCodeRegistry#MAX_LENGTH} letters or digits) next to the fare zone of MTR's station
 * screen. The zone keeps the left half of its column, the code takes the right half.
 */
@Mixin(value = EditStationScreen.class, remap = false)
public abstract class EditStationScreenCodeMixin implements IGui {

    @Shadow
    @Final
    private TextFieldWidgetExtension textFieldZone;

    @Unique
    private TextFieldWidgetExtension jme$codeField;

    @Unique
    private String jme$initialCode;

    @Inject(method = "init2", at = @At("TAIL"), remap = false)
    private void jme$initCodeField(CallbackInfo ci) {
        final Station station = jme$getStation();
        if (station == null) {
            return;
        }

        final int width = ((ScreenExtension) (Object) this).getWidthMapped();
        final int columnX = width / 4 * 3;
        final int columnWidth = width / 4;
        final int half = columnWidth / 2;

        if (jme$codeField == null) {
            jme$initialCode = StationCodeRegistry.get(station.getId());
            jme$codeField = new TextFieldWidgetExtension(0, 0, 0, SQUARE_SIZE, StationCodeRegistry.MAX_LENGTH, TextCase.UPPER, "[^\\p{L}\\p{N}]", "LIP");
            jme$codeField.setText2(jme$initialCode);
        }

        IDrawing.setPositionAndWidth(textFieldZone, columnX + 2, SQUARE_SIZE + TEXT_FIELD_PADDING / 2, half - 4);
        IDrawing.setPositionAndWidth(jme$codeField, columnX + half + 2, SQUARE_SIZE + TEXT_FIELD_PADDING / 2, columnWidth - half - 4);
        jme$addChild(new ClickableWidget(jme$codeField));
    }

    /**
     * MTR centres the zone's label over the whole column; centre it over the zone's half and add the code's label.
     */
    @Redirect(
            method = "render",
            at = @At(value = "INVOKE", target = "Lorg/mtr/mapping/mapper/GraphicsHolder;drawCenteredText(Lorg/mtr/mapping/holder/MutableText;III)V", ordinal = 0),
            remap = false
    )
    private void jme$drawZoneAndCodeLabels(GraphicsHolder graphicsHolder, MutableText text, int x, int y, int color) {
        if (jme$codeField == null) {
            graphicsHolder.drawCenteredText(text, x, y, color);
            return;
        }
        final int width = ((ScreenExtension) (Object) this).getWidthMapped();
        final int columnX = width / 4 * 3;
        final int columnWidth = width / 4;
        final int half = columnWidth / 2;
        graphicsHolder.drawCenteredText(text, columnX + half / 2, y, color);
        graphicsHolder.drawCenteredText(TextHelper.literal("Code"), columnX + half + (columnWidth - half) / 2, y, color);
    }

    @Inject(method = "saveData", at = @At("HEAD"), remap = false)
    private void jme$saveCode(CallbackInfo ci) {
        final Station station = jme$getStation();
        if (station == null || jme$codeField == null) {
            return;
        }
        final String code = StationCodeRegistry.normalize(jme$codeField.getText2());
        if (code.equals(StationCodeRegistry.normalize(jme$initialCode))) {
            return;
        }
        jme$initialCode = code;
        final PacketByteBuf packet = PacketByteBufs.create();
        packet.writeLong(station.getId());
        packet.writeString(code);
        MagicNetworkingCompat.sendToServer(MagicRailConstants.SET_STATION_CODE_PACKET_ID, packet);
    }

    @Unique
    private Station jme$getStation() {
        final NameColorDataBase data = ((EditNameColorScreenBaseAccessor) this).jme$getData();
        return data instanceof Station ? (Station) data : null;
    }

    @Unique
    private void jme$addChild(ClickableWidget clickableWidget) {
        try {
            Method addChildMethod = null;
            Class<?> targetClass = this.getClass();
            while (targetClass != null && addChildMethod == null) {
                for (final Method method : targetClass.getDeclaredMethods()) {
                    if ("addChild".equals(method.getName()) && method.getParameterCount() == 1 && method.getParameterTypes()[0].isAssignableFrom(clickableWidget.getClass())) {
                        addChildMethod = method;
                        break;
                    }
                }
                targetClass = targetClass.getSuperclass();
            }
            if (addChildMethod != null) {
                addChildMethod.setAccessible(true);
                addChildMethod.invoke(this, clickableWidget);
            }
        } catch (Exception ignored) {
        }
    }
}
