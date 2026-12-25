package org.justnoone.jme.client.screen;

import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.mapper.GuiDrawing;
import org.mtr.mapping.mapper.TextHelper;

/**
 * The one look of every MAGIC screen: a dark panel with a title bar and an accent line under it, text in a few fixed
 * colours, sections with a thin rule, and the buttons in a footer row (secondary actions on the left, Cancel / Save on
 * the right). Screens lay themselves out with the constants here so spacing is the same everywhere.
 */
public final class MagicUiStyle {

    public static final int PADDING = 10;
    public static final int HEADER_HEIGHT = 24;
    public static final int ROW_HEIGHT = 20;
    public static final int ROW_GAP = 4;
    public static final int LINE_HEIGHT = 11;
    public static final int FOOTER_BUTTON_WIDTH = 72;

    public static final int COLOR_BACKDROP = 0x90000000;
    /**
     * The panel's background: a gradient from #3B1918 at the top through #251130 to #050C38 at the bottom; a texture
     * stretched over the panel.
     */
    private static final org.mtr.mapping.holder.Identifier PANEL_TEXTURE = new org.mtr.mapping.holder.Identifier("jme", "textures/gui/magic_panel.png");
    /**
     * Plain panel colours, for parts drawn without the gradient (tabs).
     */
    public static final int COLOR_PANEL = 0xFF1F1A1E;
    public static final int COLOR_PANEL_BOTTOM = 0xFF131114;
    /**
     * The title bar darkens the gradient under it, from {@link #COLOR_HEADER} at the top to {@link #COLOR_HEADER_BOTTOM}.
     */
    public static final int COLOR_HEADER = 0x80000000;
    public static final int COLOR_HEADER_BOTTOM = 0x59000000;
    public static final int COLOR_BORDER = 0xFF5A4255;
    /**
     * MAGIC's colour (#E02F75): the line under the title bar, selected tabs and options, accent text.
     */
    public static final int ACCENT_RGB = 0xE02F75;
    public static final int COLOR_ACCENT = 0xFF000000 | ACCENT_RGB;
    /**
     * A lighter shade of the accent, for hovered scrollbars and highlights.
     */
    public static final int COLOR_ACCENT_LIGHT = 0xFFEF6E9F;
    public static final int COLOR_SCROLL_THUMB = 0xFF5B5157;
    public static final int COLOR_INSET = 0xFF0F0D0F;
    /**
     * Buttons: {fill top, fill bottom, border}. The fill is #3A164F (flat); hovered it is a little lighter with an accent
     * border, disabled it is greyed.
     */
    private static final int[] BUTTON = {0xFF3A164F, 0xFF3A164F, 0xFF5B2F75};
    private static final int[] BUTTON_HOVERED = {0xFF4A1E64, 0xFF4A1E64, COLOR_ACCENT};
    private static final int[] BUTTON_DISABLED = {0xFF2A2330, 0xFF2A2330, 0xFF3C3342};

    public static final int TEXT = 0xFFFFFF;
    public static final int TEXT_SECONDARY = 0xE4D9E1;
    public static final int TEXT_MUTED = 0xB3A4B4;
    public static final int TEXT_OK = 0x5BDB7A;
    public static final int TEXT_ERROR = 0xFF6B6B;
    public static final int TEXT_WARNING = 0xFFB547;
    /**
     * Accent text (section headings): a light pink, so it shows on every part of the gradient.
     */
    public static final int TEXT_ACCENT = 0xFFC2D7;
    public static final int TEXT_DISABLED = 0x8F8496;

    private MagicUiStyle() {
    }

    /**
     * The label of a selected tab or option: underlined, in light pink (it is drawn on a purple button).
     */
    public static org.mtr.mapping.holder.MutableText selectedLabel(String label) {
        return TextHelper.setStyle(TextHelper.literal("§n" + label), org.mtr.mapping.holder.Style.getEmptyMapped().withColor(org.mtr.mapping.holder.TextColor.fromRgb(TEXT_ACCENT)));
    }

    /**
     * The face of a {@link MagicButton}: rounded, with its border, in the colours of its state.
     */
    public static void drawButton(GraphicsHolder graphicsHolder, int x, int y, int width, int height, boolean active, boolean hovered) {
        final int[] colors = !active ? BUTTON_DISABLED : hovered ? BUTTON_HOVERED : BUTTON;
        final GuiDrawing guiDrawing = new GuiDrawing(graphicsHolder);
        guiDrawing.beginDrawingRectangle();
        fillRounded(guiDrawing, x, y, x + width, y + height, colors[2], colors[2], BUTTON_OUTER_CORNER, true, true, NO_CLIP);
        fillRounded(guiDrawing, x + 1, y + 1, x + width - 1, y + height - 1, colors[0], colors[1], BUTTON_INNER_CORNER, true, true, NO_CLIP);
        guiDrawing.finishDrawingRectangle();
    }

    /**
     * The panel without a title (the screen draws its own header text at {@link #titleY}).
     */
    public static void drawPanel(GraphicsHolder graphicsHolder, int panelX, int panelY, int panelWidth, int panelHeight) {
        drawPanel(graphicsHolder, panelX, panelY, panelWidth, panelHeight, HEADER_HEIGHT);
    }

    /**
     * The panel with a taller title bar (eg one with tabs in it).
     */
    public static void drawPanel(GraphicsHolder graphicsHolder, int panelX, int panelY, int panelWidth, int panelHeight, int headerHeight) {
        final GuiDrawing guiDrawing = new GuiDrawing(graphicsHolder);
        // Soft drop shadow, then the rounded panel: border, gradient body, darker title bar and the accent line.
        guiDrawing.beginDrawingRectangle();
        fillRounded(guiDrawing, panelX + 3, panelY + 3, panelX + panelWidth + 3, panelY + panelHeight + 3, 0x50000000, 0x50000000, OUTER_CORNER, true, true, NO_CLIP);
        guiDrawing.finishDrawingRectangle();
        fillPanelBody(guiDrawing, panelX, panelY, panelWidth, panelHeight, NO_CLIP);
        guiDrawing.beginDrawingRectangle();
        fillRounded(guiDrawing, panelX + 1, panelY + 1, panelX + panelWidth - 1, panelY + headerHeight, COLOR_HEADER, COLOR_HEADER_BOTTOM, INNER_CORNER, true, false, NO_CLIP);
        guiDrawing.drawRectangle(panelX + 1, panelY + headerHeight - 1, panelX + panelWidth - 1, panelY + headerHeight, COLOR_ACCENT);
        guiDrawing.finishDrawingRectangle();
    }

    /**
     * The rounded panel without a title bar: its 1-pixel border and the body's gradient, only inside the clip rectangle
     * {@code {x1, y1, x2, y2}} ({@link #NO_CLIP} for all of it). Screens that draw over their panel (eg a 3D preview) can
     * draw the parts around it again with a clip. Draws its own batches: call it outside
     * {@code beginDrawingRectangle}/{@code finishDrawingRectangle}.
     */
    public static void fillPanelBody(GuiDrawing guiDrawing, int panelX, int panelY, int panelWidth, int panelHeight, int[] clip) {
        guiDrawing.beginDrawingRectangle();
        fillRounded(guiDrawing, panelX, panelY, panelX + panelWidth, panelY + panelHeight, COLOR_BORDER, COLOR_BORDER, OUTER_CORNER, true, true, clip);
        guiDrawing.finishDrawingRectangle();
        fillGradient(guiDrawing, panelX + 1, panelY + 1, panelX + panelWidth - 1, panelY + panelHeight - 1, INNER_CORNER, true, clip);
    }

    /**
     * The panel gradient texture stretched over {@code x1..x2, y1..y2}, its corners rounded (or not), only inside
     * {@code clip}.
     */
    private static void fillGradient(GuiDrawing guiDrawing, int x1, int y1, int x2, int y2, int[] corner, boolean rounded, int[] clip) {
        final double width = x2 - x1;
        final double height = y2 - y1;
        if (width <= 0 || height <= 0) {
            return;
        }
        guiDrawing.beginDrawingTexture(PANEL_TEXTURE);
        int y = y1;
        while (y < y2) {
            final int row = y - y1;
            final int fromBottom = y2 - 1 - y;
            final int inset;
            final int step;
            if (rounded && row < corner.length) {
                inset = corner[row];
                step = 1;
            } else if (rounded && fromBottom < corner.length) {
                inset = corner[fromBottom];
                step = 1;
            } else {
                inset = 0;
                step = Math.max(1, rounded ? y2 - corner.length - y : y2 - y);
            }
            final int left = Math.max(x1 + inset, clip[0]);
            final int right = Math.min(x2 - inset, clip[2]);
            final int top = Math.max(y, clip[1]);
            final int bottom = Math.min(y + step, clip[3]);
            if (left < right && top < bottom) {
                guiDrawing.drawTexture(left, top, right, bottom, (float) ((left - x1) / width), (float) ((top - y1) / height), (float) ((right - x1) / width), (float) ((bottom - y1) / height));
            }
            y += step;
        }
        guiDrawing.finishDrawingTexture();
    }

    /**
     * An accent line along the top of a rounded panel without a title bar.
     */
    public static void drawTopAccent(GuiDrawing guiDrawing, int panelX, int panelY, int panelWidth, int thickness) {
        fillRounded(guiDrawing, panelX + 1, panelY + 1, panelX + panelWidth - 1, panelY + 1 + thickness, COLOR_ACCENT, COLOR_ACCENT, INNER_CORNER, true, false, NO_CLIP);
    }

    /**
     * Draw everywhere (no clip).
     */
    public static final int[] NO_CLIP = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE};
    /**
     * How far each row of a rounded corner is inset, from the outermost row: the outline (border, shadow), and the
     * shape one pixel inside it (body, title bar), so the border stays one pixel wide around the corners.
     */
    private static final int[] OUTER_CORNER = {4, 2, 1, 1};
    private static final int[] INNER_CORNER = {3, 1, 1};
    private static final int[] BUTTON_OUTER_CORNER = {2, 1, 1};
    private static final int[] BUTTON_INNER_CORNER = {1, 1};
    /**
     * Rows of the same colour in a gradient.
     */
    private static final int GRADIENT_STEP = 2;

    /**
     * Fills {@code x1..x2, y1..y2} with a vertical gradient from {@code topColor} to {@code bottomColor} (ARGB), its
     * top and/or bottom corners rounded by {@code corner}, only inside {@code clip}.
     */
    private static void fillRounded(GuiDrawing guiDrawing, int x1, int y1, int x2, int y2, int topColor, int bottomColor, int[] corner, boolean roundTop, boolean roundBottom, int[] clip) {
        final int height = y2 - y1;
        if (height <= 0 || x2 <= x1) {
            return;
        }
        final int bottomCornerStart = roundBottom ? y2 - corner.length : y2;
        int y = y1;
        while (y < y2) {
            final int row = y - y1;
            final int inset;
            final int step;
            if (roundTop && row < corner.length) {
                inset = corner[row];
                step = 1;
            } else if (y >= bottomCornerStart) {
                inset = corner[y2 - 1 - y];
                step = 1;
            } else {
                inset = 0;
                step = Math.max(1, Math.min(GRADIENT_STEP, bottomCornerStart - y));
            }
            final int color = topColor == bottomColor ? topColor : mix(topColor, bottomColor, (row + step / 2D) / height);
            final int left = Math.max(x1 + inset, clip[0]);
            final int right = Math.min(x2 - inset, clip[2]);
            final int top = Math.max(y, clip[1]);
            final int bottom = Math.min(y + step, clip[3]);
            if (left < right && top < bottom) {
                guiDrawing.drawRectangle(left, top, right, bottom, color);
            }
            y += step;
        }
    }

    /**
     * {@code a} to {@code b} (ARGB) at {@code t} from 0 to 1.
     */
    private static int mix(int a, int b, double t) {
        final double clamped = Math.max(0, Math.min(1, t));
        int result = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            final int from = (a >>> shift) & 0xFF;
            final int to = (b >>> shift) & 0xFF;
            result |= ((int) Math.round(from + (to - from) * clamped) & 0xFF) << shift;
        }
        return result;
    }

    /**
     * A screen that fills the window (eg the crossing editors): the panel gradient everywhere, the title bar across the
     * top with the title on the left and {@code rightText} (may be empty) on the right.
     */
    public static void drawScreen(GraphicsHolder graphicsHolder, int screenWidth, int screenHeight, int headerHeight, String title, String rightText) {
        final GuiDrawing guiDrawing = new GuiDrawing(graphicsHolder);
        fillGradient(guiDrawing, 0, 0, screenWidth, screenHeight, INNER_CORNER, false, NO_CLIP);
        guiDrawing.beginDrawingRectangle();
        fillRounded(guiDrawing, 0, 0, screenWidth, headerHeight, COLOR_HEADER, COLOR_HEADER_BOTTOM, INNER_CORNER, false, false, NO_CLIP);
        guiDrawing.drawRectangle(0, headerHeight - 1, screenWidth, headerHeight, COLOR_ACCENT);
        guiDrawing.finishDrawingRectangle();
        final int textY = (headerHeight - 8) / 2;
        drawText(graphicsHolder, title, PADDING + 6, textY, TEXT);
        if (rightText != null && !rightText.isEmpty()) {
            drawText(graphicsHolder, rightText, screenWidth - PADDING - 6 - GraphicsHolder.getTextWidth(rightText), textY, TEXT_MUTED);
        }
    }

    /**
     * A tab in a title bar: the selected one in the panel colour with an accent line on top.
     */
    public static void drawTab(GuiDrawing guiDrawing, int x, int y, int width, int height, boolean selected, boolean hovered) {
        guiDrawing.drawRectangle(x, y, x + width, y + height, selected ? COLOR_PANEL : hovered ? 0xFF342A31 : 0xFF1C181B);
        guiDrawing.drawRectangle(x, y, x + width, y + 1, selected ? COLOR_ACCENT : COLOR_BORDER);
        guiDrawing.drawRectangle(x, y, x + 1, y + height, COLOR_BORDER);
        guiDrawing.drawRectangle(x + width - 1, y, x + width, y + height, COLOR_BORDER);
    }

    /**
     * A thin horizontal rule.
     */
    public static void drawDivider(GuiDrawing guiDrawing, int x1, int x2, int y) {
        guiDrawing.drawRectangle(x1, y, x2, y + 1, COLOR_BORDER);
    }

    /**
     * A vertical scroll bar; {@code thumbY1..thumbY2} is the visible part.
     */
    public static void drawScrollBar(GuiDrawing guiDrawing, int x1, int x2, int trackY1, int trackY2, int thumbY1, int thumbY2, boolean hovered) {
        guiDrawing.drawRectangle(x1, trackY1, x2, trackY2, 0x60000000);
        guiDrawing.drawRectangle(x1, thumbY1, x2, thumbY2, hovered ? COLOR_ACCENT_LIGHT : COLOR_SCROLL_THUMB);
    }

    /**
     * The panel with its title in the title bar.
     */
    public static void drawPanel(GraphicsHolder graphicsHolder, int panelX, int panelY, int panelWidth, int panelHeight, String title) {
        drawPanel(graphicsHolder, panelX, panelY, panelWidth, panelHeight);
        drawText(graphicsHolder, fit(title, panelWidth - PADDING * 2), panelX + PADDING, titleY(panelY), TEXT);
    }

    /**
     * A centred panel of at most the given size that leaves a margin to the screen's edges; {@code {x, y, width, height}}.
     */
    public static int[] centeredPanel(int screenWidth, int screenHeight, int maxWidth, int maxHeight) {
        final int panelWidth = Math.max(120, Math.min(maxWidth, screenWidth - 16));
        final int panelHeight = Math.max(80, Math.min(maxHeight, screenHeight - 16));
        return new int[]{(screenWidth - panelWidth) / 2, (screenHeight - panelHeight) / 2, panelWidth, panelHeight};
    }

    public static int titleY(int panelY) {
        return panelY + (HEADER_HEIGHT - 8) / 2;
    }

    /**
     * First line of content under the title bar.
     */
    public static int contentY(int panelY) {
        return panelY + HEADER_HEIGHT + PADDING - 2;
    }

    /**
     * Y of the footer's button row.
     */
    public static int footerY(int panelY, int panelHeight) {
        return panelY + panelHeight - PADDING - ROW_HEIGHT + 4;
    }

    /**
     * X of the {@code indexFromRight}-th footer button counted from the right (0 is the last one, usually Save).
     */
    public static int footerButtonX(int panelX, int panelWidth, int indexFromRight) {
        return panelX + panelWidth - PADDING - FOOTER_BUTTON_WIDTH - indexFromRight * (FOOTER_BUTTON_WIDTH + ROW_GAP);
    }

    public static void drawText(GraphicsHolder graphicsHolder, String text, int x, int y, int color) {
        graphicsHolder.drawText(TextHelper.literal(text), x, y, color, true, GraphicsHolder.getDefaultLight());
    }

    public static void drawCenteredText(GraphicsHolder graphicsHolder, String text, int centerX, int y, int color) {
        drawText(graphicsHolder, text, centerX - GraphicsHolder.getTextWidth(text) / 2, y, color);
    }

    /**
     * A section heading in the accent colour with a thin rule after it.
     */
    public static void drawSection(GraphicsHolder graphicsHolder, String label, int x, int y, int width) {
        drawText(graphicsHolder, label, x, y, TEXT_ACCENT);
        final int textWidth = GraphicsHolder.getTextWidth(label);
        if (textWidth + 6 < width) {
            final GuiDrawing guiDrawing = new GuiDrawing(graphicsHolder);
            guiDrawing.beginDrawingRectangle();
            guiDrawing.drawRectangle(x + textWidth + 6, y + 4, x + width, y + 5, COLOR_BORDER);
            guiDrawing.finishDrawingRectangle();
        }
    }

    /**
     * A dark inset area, eg behind a list or a preview.
     */
    public static void drawInset(GraphicsHolder graphicsHolder, int x, int y, int width, int height) {
        final GuiDrawing guiDrawing = new GuiDrawing(graphicsHolder);
        guiDrawing.beginDrawingRectangle();
        fillRounded(guiDrawing, x, y, x + width, y + height, COLOR_BORDER, COLOR_BORDER, OUTER_CORNER, true, true, NO_CLIP);
        fillRounded(guiDrawing, x + 1, y + 1, x + width - 1, y + height - 1, COLOR_INSET, COLOR_INSET, INNER_CORNER, true, true, NO_CLIP);
        guiDrawing.finishDrawingRectangle();
    }

    public static void drawBorder(GuiDrawing guiDrawing, int x, int y, int width, int height, int color) {
        guiDrawing.drawRectangle(x, y, x + width, y + 1, color);
        guiDrawing.drawRectangle(x, y + height - 1, x + width, y + height, color);
        guiDrawing.drawRectangle(x, y, x + 1, y + height, color);
        guiDrawing.drawRectangle(x + width - 1, y, x + width, y + height, color);
    }

    /**
     * The text, cut with "..." to fit the width in pixels.
     */
    public static String fit(String text, int maxWidth) {
        if (text == null) {
            return "";
        }
        if (GraphicsHolder.getTextWidth(text) <= maxWidth) {
            return text;
        }
        String trimmed = text;
        while (!trimmed.isEmpty() && GraphicsHolder.getTextWidth(trimmed + "...") > maxWidth) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed + "...";
    }
}
