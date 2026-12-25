package org.justnoone.jme.client.render;

import org.justnoone.jme.block.BlockCarStopMarker;
import org.justnoone.jme.client.DashboardRemoteMap;
import org.justnoone.jme.rail.CarStopMarkerRegistry;
import org.mtr.mapping.holder.BlockPos;
import org.mtr.mapping.holder.Identifier;
import org.mtr.mapping.holder.MutableText;
import org.mtr.mapping.holder.Style;
import org.mtr.mapping.mapper.BlockEntityRenderer;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.mapper.TextHelper;

/**
 * Writes a car stop marker's face on its board, in Gill Sans Bold ({@code jme:car_stop}). British boards (black, as on
 * British Rail): the rule's figures large in white ({@code 4}, {@code 4-12}, {@code S}, or {@code ?} while it has no rule)
 * and "Car stop" along the bottom. Dutch boards (a diamond): the figures in the middle, white on the blue Intercity board
 * and blue on the white Sprinter board; the {@code S} board is left blank, as the Dutch board for every train. The pole
 * and the board are the block's JSON model: MTR's signal pole with the board on its face, so the marker lines up with MTR
 * signal poles above and below it.
 */
public class RenderCarStopMarker extends BlockEntityRenderer<BlockCarStopMarker.BlockEntity> {

    private static final double PIXEL = 1 / 16D;
    /**
     * The board spans x 3..13 and y 3..13 pixels; its face is at z 11, 3 pixels in front of the block's middle.
     */
    private static final double BOARD_TOP = 13 * PIXEL;
    private static final double BOARD_SIZE = 10 * PIXEL;
    private static final double BOARD_FRONT = 3 * PIXEL + 0.002;
    /*
     * As on British Rail's boards: the figures' capital height is 47% of the board, centred 40% down; "Car stop" has a
     * capital height of 12%, centred 80% down. "4-12" nearly fills the board's width.
     */
    private static final double FIGURE_CENTRE_Y = BOARD_TOP - 0.40 * BOARD_SIZE;
    private static final double FIGURE_CAP_HEIGHT = 0.47 * BOARD_SIZE;
    private static final double FIGURE_MAX_WIDTH = 0.90 * BOARD_SIZE;
    private static final double CAPTION_CENTRE_Y = BOARD_TOP - 0.80 * BOARD_SIZE;
    private static final double CAPTION_CAP_HEIGHT = 0.12 * BOARD_SIZE;
    private static final double CAPTION_MAX_WIDTH = 0.80 * BOARD_SIZE;
    /**
     * The Dutch board is the 10 pixel square turned 45 degrees about the block's middle: a diamond 14.1 pixels across.
     * Its figures have a capital height of a third of that, centred on the diamond.
     */
    private static final double NL_CENTRE_Y = 8 * PIXEL;
    private static final double NL_FIGURE_CAP_HEIGHT = 4.7 * PIXEL;
    private static final double NL_FIGURE_MAX_WIDTH = 7.0 * PIXEL;
    private static final int NL_INTERCITY_TEXT_COLOR = 0xFFFFFF;
    private static final int NL_SPRINTER_TEXT_COLOR = 0x004A8D;
    /**
     * French boards are the British board's square (white figures on black); one line of figures (TT, 3V) is about half
     * the board tall.
     */
    private static final double FR_SINGLE_CAP_HEIGHT = 0.50 * BOARD_SIZE;
    /**
     * The German board's plate spans x 4.5..11.5 and y 1..4 pixels, under the H (y 5..15.5); black figures.
     */
    private static final double DE_PLATE_CENTRE_Y = 2.5 * PIXEL;
    private static final double DE_PLATE_CAP_HEIGHT = 1.6 * PIXEL;
    private static final double DE_PLATE_MAX_WIDTH = 6.0 * PIXEL;
    private static final int DE_PLATE_TEXT_COLOR = 0x111111;
    /**
     * Capital (and figure) height of the car stop font, in font pixels, and how far below the y the text is drawn at its
     * middle is. Measured in game: the font's glyphs sit higher than a vanilla line.
     */
    private static final double FONT_CAP_HEIGHT = 6.8;
    private static final double FONT_CAP_MIDDLE = 1.1;
    private static final int TEXT_COLOR = 0xF2F2F2;
    private static final int UNSET_COLOR = 0x808080;
    private static final Identifier CAR_STOP_FONT = new Identifier("jme", "car_stop");

    public RenderCarStopMarker(Argument argument) {
        super(argument);
    }

    @Override
    public void render(BlockCarStopMarker.BlockEntity blockEntity, float tickDelta, GraphicsHolder graphicsHolder, int light, int overlay) {
        final net.minecraft.block.BlockState state = blockEntity.getCachedState();
        final net.minecraft.state.property.DirectionProperty facingProperty = (net.minecraft.state.property.DirectionProperty) BlockCarStopMarker.FACING.data;
        if (state == null || !state.contains(facingProperty)) {
            return;
        }
        final BlockPos pos = blockEntity.getPos2();
        final float facingRotation = state.get(facingProperty).asRotation();
        final CarStopMarkerRegistry.Marker marker = CarStopMarkerRegistry.get(DashboardRemoteMap.getDimension(), pos.getX(), pos.getY(), pos.getZ());
        final String rule = marker == null ? "?" : marker.rule.toString();
        final CarStopMarkerRegistry.Style style = state.getBlock() instanceof BlockCarStopMarker ? ((BlockCarStopMarker) state.getBlock()).style : CarStopMarkerRegistry.Style.UK;
        if (style.isDutch()) {
            if (marker == null || !marker.rule.isS()) {
                final int color = marker == null ? UNSET_COLOR : style == CarStopMarkerRegistry.Style.NL_INTERCITY ? NL_INTERCITY_TEXT_COLOR : NL_SPRINTER_TEXT_COLOR;
                drawCentred(graphicsHolder, facingRotation, rule, NL_CENTRE_Y, NL_FIGURE_MAX_WIDTH, NL_FIGURE_CAP_HEIGHT, color, light);
            }
            return;
        }
        if (style == CarStopMarkerRegistry.Style.FR) {
            renderFrench(graphicsHolder, facingRotation, marker == null ? null : marker.rule, light);
            return;
        }
        if (style == CarStopMarkerRegistry.Style.DE) {
            // The H is the board's texture; the plate under it (shown by the block state) gets the length or car count.
            if (marker != null && !marker.rule.isS()) {
                drawCentred(graphicsHolder, facingRotation, marker.rule.kind == CarStopMarkerRegistry.Rule.Kind.LENGTH ? marker.rule.min + " m" : marker.rule.toString(),
                        DE_PLATE_CENTRE_Y, DE_PLATE_MAX_WIDTH, DE_PLATE_CAP_HEIGHT, DE_PLATE_TEXT_COLOR, light);
            }
            return;
        }
        drawCentred(graphicsHolder, facingRotation, rule, FIGURE_CENTRE_Y, FIGURE_MAX_WIDTH, FIGURE_CAP_HEIGHT, marker == null ? UNSET_COLOR : TEXT_COLOR, light);
        drawCentred(graphicsHolder, facingRotation, "Car stop", CAPTION_CENTRE_Y, CAPTION_MAX_WIDTH, CAPTION_CAP_HEIGHT, TEXT_COLOR, light);
    }

    /**
     * The French board (white on a black square, as {@code Pancarte TT} and {@code 10/12 V}): {@code TT}; one car count
     * with its {@code V} ({@code 3V}); several counts stacked on the left with one large {@code V} on the right; or
     * {@code TGV} over the number of coupled sets.
     */
    private static void renderFrench(GraphicsHolder graphicsHolder, float facingRotation, CarStopMarkerRegistry.Rule rule, int light) {
        final double centreY = BOARD_TOP - 0.5 * BOARD_SIZE;
        if (rule == null) {
            drawCentred(graphicsHolder, facingRotation, "?", centreY, FIGURE_MAX_WIDTH, FR_SINGLE_CAP_HEIGHT, UNSET_COLOR, light);
            return;
        }
        switch (rule.kind) {
            case ALL:
                drawCentred(graphicsHolder, facingRotation, "TT", centreY, FIGURE_MAX_WIDTH, FR_SINGLE_CAP_HEIGHT, TEXT_COLOR, light);
                return;
            case TGV:
                drawCentred(graphicsHolder, facingRotation, "TGV", BOARD_TOP - 0.30 * BOARD_SIZE, FIGURE_MAX_WIDTH, 0.26 * BOARD_SIZE, TEXT_COLOR, light);
                drawCentred(graphicsHolder, facingRotation, Integer.toString(rule.min), BOARD_TOP - 0.70 * BOARD_SIZE, FIGURE_MAX_WIDTH, 0.36 * BOARD_SIZE, TEXT_COLOR, light);
                return;
            default:
                final String[] parts = rule.getParts();
                if (parts.length == 1) {
                    drawCentred(graphicsHolder, facingRotation, parts[0] + "V", centreY, FIGURE_MAX_WIDTH, FR_SINGLE_CAP_HEIGHT, TEXT_COLOR, light);
                    return;
                }
                // Stacked counts in the left 60% of the board, one V in the right 40%.
                final double lineHeight = 0.84 * BOARD_SIZE / parts.length;
                for (int i = 0; i < parts.length; i++) {
                    final double lineCentreY = BOARD_TOP - 0.08 * BOARD_SIZE - lineHeight * (i + 0.5);
                    drawCentred(graphicsHolder, facingRotation, parts[i], -0.18 * BOARD_SIZE, lineCentreY, 0.56 * BOARD_SIZE, 0.78 * lineHeight, TEXT_COLOR, light);
                }
                drawCentred(graphicsHolder, facingRotation, "V", 0.27 * BOARD_SIZE, centreY, 0.34 * BOARD_SIZE, 0.40 * BOARD_SIZE, TEXT_COLOR, light);
                return;
        }
    }

    private static void drawCentred(GraphicsHolder graphicsHolder, float facingRotation, String string, double centreY, double maxWidth, double capHeight, int color, int light) {
        drawCentred(graphicsHolder, facingRotation, string, 0, centreY, maxWidth, capHeight, color, light);
    }

    /**
     * One line of text on the face of the board, its capitals centred at {@code centreX} (from the board's middle, to the
     * right as seen from the front) and {@code centreY} and {@code capHeight} tall, smaller if it would be wider than
     * {@code maxWidth}.
     */
    private static void drawCentred(GraphicsHolder graphicsHolder, float facingRotation, String string, double centreX, double centreY, double maxWidth, double capHeight, int color, int light) {
        final MutableText text = TextHelper.setStyle(TextHelper.literal(string), Style.getEmptyMapped().withFont(CAR_STOP_FONT));
        final int textWidth = Math.max(1, GraphicsHolder.getTextWidth(text));
        final float scale = (float) Math.min(capHeight / FONT_CAP_HEIGHT, maxWidth / textWidth);
        graphicsHolder.push();
        graphicsHolder.translate(0.5, centreY, 0.5);
        // Like a vanilla sign: turn to the facing, step out to the board's face, then a positive x scale (a negative one
        // mirrors the text and turns its faces away, so it is not drawn at all) and y down.
        graphicsHolder.rotateYDegrees(-facingRotation);
        graphicsHolder.translate(centreX, 0, BOARD_FRONT);
        graphicsHolder.scale(scale, -scale, scale);
        graphicsHolder.translate(-textWidth / 2D, -FONT_CAP_MIDDLE, 0);
        graphicsHolder.drawText(text, 0, 0, color, false, light);
        graphicsHolder.pop();
    }

    @Override
    public int getRenderDistance2() {
        return MagicBlockEntityRenderDistance.blocks();
    }
}
