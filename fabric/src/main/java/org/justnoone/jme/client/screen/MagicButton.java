package org.justnoone.jme.client.screen;

import org.mtr.mapping.holder.MutableText;
import org.mtr.mapping.mapper.ButtonWidgetExtension;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.mapper.TextHelper;

/**
 * A button of MAGIC's screens: rounded, in MAGIC's purple (#6700A3), lighter while hovered and grey while disabled, its
 * label centred in white (see {@link MagicUiStyle#drawButton}). Behaves like any MTR button.
 * <p>
 * The press action's type is written out in full: a bare {@code PressAction} here would be vanilla
 * {@code ButtonWidget.PressAction}, inherited as a member type.
 */
public class MagicButton extends ButtonWidgetExtension {

    public MagicButton(int x, int y, int width, int height, MutableText message, org.mtr.mapping.holder.PressAction onPress) {
        super(x, y, width, height, message, onPress);
    }

    public MagicButton(int x, int y, int width, int height, String message, org.mtr.mapping.holder.PressAction onPress) {
        this(x, y, width, height, TextHelper.literal(message), onPress);
    }

    @Override
    public void render(GraphicsHolder graphicsHolder, int mouseX, int mouseY, float delta) {
        final int x = getX2();
        final int y = getY2();
        final int width = getWidth2();
        final int height = getHeight2();
        final boolean active = getActiveMapped();
        final boolean hovered = active && (isMouseOver2(mouseX, mouseY) || isFocused2());
        MagicUiStyle.drawButton(graphicsHolder, x, y, width, height, active, hovered);
        final MutableText label = MutableText.cast(getMessage2());
        final int textWidth = GraphicsHolder.getTextWidth(label);
        graphicsHolder.drawText(label, x + (width - textWidth) / 2, y + (height - 8) / 2, active ? MagicUiStyle.TEXT : MagicUiStyle.TEXT_DISABLED, true, GraphicsHolder.getDefaultLight());
    }
}
