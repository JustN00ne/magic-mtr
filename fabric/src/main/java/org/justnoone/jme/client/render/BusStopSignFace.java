package org.justnoone.jme.client.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.Vec3d;
import org.justnoone.jme.block.BlockNlDeco;
import org.justnoone.jme.client.BusStopClient;
import org.justnoone.jme.rail.StationCodeRegistry;
import org.justnoone.jme.util.BusStopLine;
import org.justnoone.jme.util.StationSignText;
import org.mtr.core.data.Station;
import org.mtr.mapping.holder.BlockPos;
import org.mtr.mapping.holder.Identifier;
import org.mtr.mapping.holder.MutableText;
import org.mtr.mapping.holder.Style;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.mapper.TextHelper;
import org.mtr.mod.InitClient;
import org.mtr.mod.render.StoredMatrixTransformations;

import java.util.List;

/**
 * The board of a Dutch bus and tram stop (road sign L3): a bus, a tram or both in the header, for the types of the routes
 * that stop at the platform next to it, the name of the stop, its station code in a red box, and a column for each line
 * with its number and next stops. More than four lines take turns. The board itself is a texture made from the sign's
 * drawing ({@code tools/convert_bus_stop.py}); all positions here are in that drawing's units.
 */
final class BusStopSignFace {

    /**
     * How far from the sign a platform may be, in blocks.
     */
    private static final int PLATFORM_RADIUS = 10;
    private static final double DRAWING_LEFT = 8;
    private static final double DRAWING_TOP = 8;
    private static final double DRAWING_WIDTH = 234;
    private static final double DRAWING_HEIGHT = 284;
    private static final double BOARD_WIDTH = 0.5;
    private static final double BOARD_TOP = 3.15625;
    private static final double BOARD_HEIGHT = 0.625;
    private static final double TEXT_FACE = 0.0105;

    private static final double NAME_Y = 88;
    private static final double NAME_CAP = 14;
    private static final double CODE_LEFT = 168;
    private static final double RIGHT = 242;
    /**
     * The left edges of the columns, and the right edge of the last.
     */
    private static final double[] COLUMNS = {8, 63.5, 123.5, 184, 242};
    private static final double COLUMN_MARGIN = 4;
    private static final double NUMBER_Y = 123;
    private static final double NUMBER_CAP = 22;
    private static final double STOPS_TOP = 146;
    private static final double STOPS_PITCH = 7.2;
    private static final double STOPS_CAP = 4;
    private static final int STOPS_SHOWN = 9;
    private static final long PAGE_MILLIS = 6000;

    private static final int BLACK = 0xFF2A2D2F;
    private static final int WHITE = 0xFFF7FBF5;
    /**
     * Letters are not drawn further away than they can be read.
     */
    private static final double TEXT_DISTANCE = 32;
    private static final double STOPS_DISTANCE = 7;
    /**
     * Nor from so far to the side that the board is only a line (the cosine of the angle to its front).
     */
    private static final double MIN_FRONT = 0.12;
    /**
     * The texts on the boards in view: laying out a text costs more than drawing it, and there are many small ones.
     */
    private static final int MAX_PREPARED = 1024;
    private static final java.util.Map<String, PreparedText> PREPARED = new java.util.HashMap<>();

    private static final Identifier SIGN_FONT = new Identifier("jme", "nl_station");
    private static final double SIGN_FONT_CAP_HEIGHT = 5.35;
    private static final double SIGN_FONT_CAP_MIDDLE = 2.0;
    private static final double DEFAULT_FONT_CAP_HEIGHT = 7;
    private static final double DEFAULT_FONT_CAP_MIDDLE = 3.5;

    private BusStopSignFace() {
    }

    static void render(BlockNlDeco.BlockEntity sign, StoredMatrixTransformations transformations, GraphicsHolder graphicsHolder, float frontYaw, int light) {
        final BlockPos pos = sign.getPos2();
        if (sign.isStopOutdated()) {
            findStop(sign, pos);
        }
        final List<BusStopLine> lines = sign.stopPlatformId == 0 ? java.util.Collections.emptyList() : BusStopClient.getLines(sign.stopPlatformId);
        boolean bus = false;
        boolean tram = false;
        for (final BusStopLine line : lines) {
            bus |= !line.tram;
            tram |= line.tram;
        }
        final String code = sign.stopStationId == 0 ? "" : StationCodeRegistry.get(sign.stopStationId);
        final boolean hasCode = code != null && !code.isEmpty();
        ObjBlockModel.signal("nl_bus_stop_board", "nl_bus_stop_" + (bus ? tram ? "both" : "bus" : tram ? "tram" : "none") + (hasCode ? "_code" : "")).render(transformations, light);

        final Vec3d camera = MinecraftClient.getInstance().gameRenderer.getCamera().getPos();
        final double dx = camera.x - pos.getX() - 0.5;
        final double dz = camera.z - pos.getZ() - 0.5;
        final double distance = Math.sqrt(dx * dx + dz * dz);
        if (distance > TEXT_DISTANCE) {
            return;
        }
        // Only the side that is seen.
        final double front = -Math.sin(Math.toRadians(frontYaw)) * dx + Math.cos(Math.toRadians(frontYaw)) * dz;
        if (Math.abs(front) < distance * MIN_FRONT) {
            return;
        }
        final float rotation = front >= 0 ? -frontYaw : 180 - frontYaw;

        text(graphicsHolder, sign.stopName, rotation, DRAWING_LEFT + 7, NAME_Y, NAME_CAP, (hasCode ? CODE_LEFT : RIGHT) - DRAWING_LEFT - 14, false, BLACK, light);
        if (hasCode) {
            text(graphicsHolder, code, rotation, (CODE_LEFT + RIGHT) / 2, NAME_Y, 20, RIGHT - CODE_LEFT - 6, true, WHITE, light);
        }
        final int columns = COLUMNS.length - 1;
        final int pages = Math.max(1, (lines.size() + columns - 1) / columns);
        final int first = (int) (System.currentTimeMillis() / PAGE_MILLIS % pages) * columns;
        for (int i = 0; i < columns && first + i < lines.size(); i++) {
            final BusStopLine line = lines.get(first + i);
            final double left = COLUMNS[i] + COLUMN_MARGIN;
            final double width = COLUMNS[i + 1] - COLUMNS[i] - COLUMN_MARGIN * 2;
            text(graphicsHolder, line.number, rotation, left, NUMBER_Y, NUMBER_CAP, width, false, BLACK, light);
            if (distance <= STOPS_DISTANCE) {
                final List<String> stops = BusStopLine.shown(line.stops, STOPS_SHOWN);
                for (int j = 0; j < stops.size(); j++) {
                    text(graphicsHolder, stops.get(j), rotation, left, STOPS_TOP + j * STOPS_PITCH, STOPS_CAP, width, false, BLACK, light);
                }
            }
        }
    }

    private static void findStop(BlockNlDeco.BlockEntity sign, BlockPos pos) {
        sign.stopPlatformId = 0;
        final Station[] station = {null};
        InitClient.findClosePlatform(pos, PLATFORM_RADIUS, platform -> {
            sign.stopPlatformId = platform.getId();
            station[0] = platform.area;
        });
        if (station[0] == null) {
            station[0] = InitClient.findStation(pos);
        }
        sign.stopStationId = station[0] == null ? 0 : station[0].getId();
        sign.stopName = station[0] == null ? "" : BusStopLine.first(station[0].getName());
    }

    /**
     * Writes a line on the board, smaller if it is too wide.
     *
     * @param x the left edge of the text, or its middle if {@code centred}
     * @param y the middle of its capitals
     */
    private static void text(GraphicsHolder graphicsHolder, String string, float rotation, double x, double y, double capHeight, double maxWidth, boolean centred, int color, int light) {
        if (string.isEmpty()) {
            return;
        }
        final double unitX = BOARD_WIDTH / DRAWING_WIDTH;
        final double unitY = BOARD_HEIGHT / DRAWING_HEIGHT;
        if (PREPARED.size() > MAX_PREPARED) {
            PREPARED.clear();
        }
        final PreparedText prepared = PREPARED.computeIfAbsent(string, PreparedText::new);
        final boolean signFont = prepared.signFont;
        final int textWidth = prepared.width;
        final float scale = (float) Math.min(capHeight * unitY / (signFont ? SIGN_FONT_CAP_HEIGHT : DEFAULT_FONT_CAP_HEIGHT), maxWidth * unitX / textWidth);
        graphicsHolder.push();
        graphicsHolder.translate(0.5, BOARD_TOP - (y - DRAWING_TOP) * unitY, 0.5);
        graphicsHolder.rotateYDegrees(rotation);
        graphicsHolder.translate((x - DRAWING_LEFT) * unitX - BOARD_WIDTH / 2 - (centred ? textWidth * scale / 2 : 0), 0, TEXT_FACE);
        graphicsHolder.scale(scale, -scale, scale);
        graphicsHolder.translate(0, -(signFont ? SIGN_FONT_CAP_MIDDLE : DEFAULT_FONT_CAP_MIDDLE), 0);
        graphicsHolder.drawText(prepared.text, 0, 0, color, false, light);
        graphicsHolder.pop();
    }

    private static final class PreparedText {
        private final MutableText text;
        private final boolean signFont;
        private final int width;

        private PreparedText(String string) {
            signFont = StationSignText.isInSignFont(string);
            final MutableText literal = TextHelper.literal(string);
            text = signFont ? TextHelper.setStyle(literal, Style.getEmptyMapped().withFont(SIGN_FONT)) : literal;
            width = Math.max(1, GraphicsHolder.getTextWidth(text));
        }
    }
}
