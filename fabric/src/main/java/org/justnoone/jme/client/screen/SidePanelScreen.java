package org.justnoone.jme.client.screen;

import net.minecraft.client.MinecraftClient;
import org.mtr.mapping.holder.ClickableWidget;
import org.mtr.mapping.holder.Text;
import org.mtr.mapping.mapper.ButtonWidgetExtension;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.mapper.ScreenExtension;
import org.mtr.mapping.mapper.SliderWidgetExtension;
import org.mtr.mapping.mapper.TextFieldWidgetExtension;
import org.mtr.mapping.mapper.TextHelper;
import org.mtr.mapping.tool.TextCase;

import java.util.Locale;
import java.util.function.DoubleConsumer;

/**
 * A screen in a panel at the left, the world in plain view beside it: for settings whose effect is watched while they
 * are changed. Dragging the mouse outside the panel looks around.
 */
public abstract class SidePanelScreen extends ScreenExtension {

    protected static final int PANEL_X = 6;
    protected static final int PANEL_WIDTH = 232;
    protected static final int CONTENT_X = PANEL_X + MagicUiStyle.PADDING;
    protected static final int CONTENT_WIDTH = PANEL_WIDTH - MagicUiStyle.PADDING * 2;
    protected static final int ROW = MagicUiStyle.ROW_HEIGHT + 3;
    private static final int FIELD_WIDTH = 50;

    private final String title;
    private boolean saved;
    private boolean lookingAround;

    protected SidePanelScreen(String title) {
        this.title = title;
    }

    @Override
    protected void init2() {
        super.init2();
        final int y = MagicUiStyle.footerY(PANEL_X, panelHeight());
        addButton(MagicUiStyle.footerButtonX(PANEL_X, PANEL_WIDTH, 0), y, MagicUiStyle.FOOTER_BUTTON_WIDTH, "Save", this::saveAndClose);
        addButton(MagicUiStyle.footerButtonX(PANEL_X, PANEL_WIDTH, 1), y, MagicUiStyle.FOOTER_BUTTON_WIDTH, "Cancel", this::onClose2);
        initContent();
    }

    protected abstract void initContent();

    protected abstract void renderContent(GraphicsHolder graphicsHolder, int mouseX, int mouseY);

    /**
     * Sends the settings to the server.
     */
    protected abstract void save();

    /**
     * The screen goes away, also when another one opens.
     */
    protected void closed(boolean wasSaved) {
    }

    protected final void saveAndClose() {
        save();
        saved = true;
        onClose2();
    }

    @Override
    public void removed2() {
        closed(saved);
        super.removed2();
    }

    @Override
    public void render(GraphicsHolder graphicsHolder, int mouseX, int mouseY, float delta) {
        MagicUiStyle.drawPanel(graphicsHolder, PANEL_X, PANEL_X, PANEL_WIDTH, panelHeight(), title);
        renderContent(graphicsHolder, mouseX, mouseY);
        super.render(graphicsHolder, mouseX, mouseY, delta);
    }

    @Override
    public boolean isPauseScreen2() {
        return false;
    }

    @Override
    public boolean mouseClicked2(double mouseX, double mouseY, int button) {
        lookingAround = mouseX > PANEL_X + PANEL_WIDTH;
        return super.mouseClicked2(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged2(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        final MinecraftClient client = MinecraftClient.getInstance();
        if (lookingAround && client.player != null) {
            // The world follows the mouse.
            client.player.changeLookDirection(-deltaX * 2, -deltaY * 2);
            return true;
        }
        return super.mouseDragged2(mouseX, mouseY, button, deltaX, deltaY);
    }

    /**
     * Makes all widgets again.
     */
    protected final void relayout() {
        resize2(org.mtr.mapping.holder.MinecraftClient.getInstance(), width, height);
    }

    protected final int panelHeight() {
        return height - PANEL_X * 2;
    }

    protected final ButtonWidgetExtension addButton(int x, int y, int buttonWidth, String label, Runnable onPress) {
        final ButtonWidgetExtension button = new MagicButton(x, y, buttonWidth, MagicUiStyle.ROW_HEIGHT, TextHelper.literal(label), pressed -> onPress.run());
        addChild(new ClickableWidget(button));
        return button;
    }

    /**
     * A slider in steps, and a field for any exact value in the range.
     */
    protected final void addValue(int y, String label, double min, double max, double step, double value, DoubleConsumer setter) {
        final boolean[] updating = {false};
        final TextFieldWidgetExtension field = new TextFieldWidgetExtension(CONTENT_X + CONTENT_WIDTH - FIELD_WIDTH + 2, y + 1, FIELD_WIDTH - 4, MagicUiStyle.ROW_HEIGHT - 2, 9, TextCase.DEFAULT, "[^0-9.,\\-]", null);
        final SliderWidgetExtension slider = new SliderWidgetExtension(CONTENT_X, y, CONTENT_WIDTH - FIELD_WIDTH - 4, MagicUiStyle.ROW_HEIGHT, "") {
            @Override
            protected void updateMessage2() {
                setMessage2(Text.cast(TextHelper.literal(label)));
            }

            @Override
            protected void applyValue2() {
                final double current = Math.max(min, Math.min(max, Math.round((min + getValueMapped() * (max - min)) / step) * step));
                updating[0] = true;
                field.setText2(format(current));
                updating[0] = false;
                setter.accept(current);
            }
        };
        slider.setValueMapped((Math.max(min, Math.min(max, value)) - min) / (max - min));
        slider.setMessage2(Text.cast(TextHelper.literal(label)));
        field.setText2(format(value));
        field.setChangedListener2(text -> {
            if (updating[0]) {
                return;
            }
            try {
                final double typed = Double.parseDouble(text.replace(',', '.'));
                final double current = Math.max(min, Math.min(max, typed));
                slider.setValueMapped((current - min) / (max - min));
                setter.accept(current);
            } catch (NumberFormatException ignored) {
                // Not a number yet (eg "-"): the last value stays.
            }
        });
        addChild(new ClickableWidget(slider));
        addChild(new ClickableWidget(field));
    }

    protected static void open(ScreenExtension screen) {
        org.mtr.mapping.holder.MinecraftClient.getInstance().openScreen(new org.mtr.mapping.holder.Screen(screen));
    }

    private static String format(double value) {
        final String text = String.format(Locale.ROOT, "%.3f", value);
        final String trimmed = text.replaceAll("0+$", "").replaceAll("\\.$", "");
        return trimmed.equals("-0") ? "0" : trimmed;
    }
}
