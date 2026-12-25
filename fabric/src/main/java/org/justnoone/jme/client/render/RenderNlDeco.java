package org.justnoone.jme.client.render;

import org.justnoone.jme.block.BlockCrossingLights;
import org.justnoone.jme.block.BlockNlDeco;
import org.justnoone.jme.util.StationSignText;
import org.mtr.core.data.Station;
import org.mtr.mapping.holder.BlockPos;
import org.mtr.mapping.holder.Identifier;
import org.mtr.mapping.holder.MutableText;
import org.mtr.mapping.holder.Style;
import org.mtr.mapping.mapper.BlockEntityRenderer;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.mapper.TextHelper;
import org.mtr.mod.InitClient;
import org.mtr.mod.data.IGui;
import org.mtr.mod.render.StoredMatrixTransformations;

import java.util.List;

/**
 * Draws the NL Deco objects ({@link BlockNlDeco}) and writes the name of the MTR station a station sign stands in on both
 * of its faces, like the signs of the Dutch railways: bold letters, starting at the left of the board. A name too long
 * for the board is written smaller. Bus stop signs are drawn by {@link BusStopSignFace}.
 */
public class RenderNlDeco extends BlockEntityRenderer<BlockNlDeco.BlockEntity> {

    /**
     * The board is 3 blocks wide and half a block tall; its faces are this far from the middle of the model.
     */
    private static final double BOARD_FACE = 0.15625;
    private static final double TEXT_OFFSET = 0.004;
    /*
     * As on photos of NS signs: the text starts 5% of the board from its left edge and its capitals are 42% of the
     * board tall. With two languages each has a line.
     */
    private static final double TEXT_LEFT = -1.5 + 0.16;
    private static final double TEXT_MAX_WIDTH = 3 - 2 * 0.16;
    private static final double CAP_HEIGHT = 0.21;
    private static final double TWO_LINES_CAP_HEIGHT = 0.14;
    private static final double TWO_LINES_OFFSET = 0.11;
    /**
     * The capitals' height and how far their middle is below the y the text is drawn at, in font pixels. Measured in game.
     */
    private static final double SIGN_FONT_CAP_HEIGHT = 5.35;
    private static final double SIGN_FONT_CAP_MIDDLE = 2.0;
    private static final double DEFAULT_FONT_CAP_HEIGHT = 7;
    private static final double DEFAULT_FONT_CAP_MIDDLE = 3.5;
    private static final Identifier SIGN_FONT = new Identifier("jme", "nl_station");
    /**
     * A wall sign touches the wall behind it: from the middle of the block back to the wall, less half the sign.
     */
    private static final double WALL_OFFSET = 0.5 - BOARD_FACE - 0.001;

    public RenderNlDeco(Argument argument) {
        super(argument);
    }

    @Override
    public void render(BlockNlDeco.BlockEntity blockEntity, float tickDelta, GraphicsHolder graphicsHolder, int light, int overlay) {
        final net.minecraft.block.BlockState state = blockEntity.getCachedState();
        if (state == null || !(state.getBlock() instanceof BlockNlDeco)) {
            return;
        }
        final BlockPos pos = blockEntity.getPos2();
        if (MagicBlockEntityRenderDistance.isBehindCamera(pos, 4)) {
            return;
        }
        final BlockNlDeco.Type type = ((BlockNlDeco) state.getBlock()).type;
        final float frontYaw = BlockCrossingLights.getFrontYaw(state);
        // Turned to a diagonal, a sign has no wall right behind it, so it stays in the middle of its block.
        final double back = type.mount == BlockNlDeco.Mount.WALL && frontYaw % 90 == 0 ? WALL_OFFSET : 0;

        final StoredMatrixTransformations transformations = new StoredMatrixTransformations(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        transformations.add(holder -> {
            // The models' front is north (yaw 180).
            holder.rotateYDegrees(180 - frontYaw);
            if (back != 0) {
                holder.translate(0, 0, back);
            }
            // Same as MTR's eye candy: its models are turned upside down (180 degrees about X) to match vehicle space.
            holder.rotateXDegrees(180);
        });
        ObjBlockModel.signal(type.model, type.texture).render(transformations, light);

        if (type.isStopSign()) {
            BusStopSignFace.render(blockEntity, transformations, graphicsHolder, frontYaw, light);
        }

        if (type.mount != null) {
            final List<String> lines = blockEntity.getSignLines(() -> readLines(pos));
            for (int i = 0; i < lines.size(); i++) {
                final double centreY = type.mount.boardCentreY + (lines.size() == 1 ? 0 : i == 0 ? TWO_LINES_OFFSET : -TWO_LINES_OFFSET);
                final double capHeight = lines.size() == 1 ? CAP_HEIGHT : TWO_LINES_CAP_HEIGHT;
                drawLine(graphicsHolder, lines.get(i), -frontYaw, BOARD_FACE - back, centreY, capHeight, type.textColor, light);
                if (back == 0) {
                    drawLine(graphicsHolder, lines.get(i), 180 - frontYaw, BOARD_FACE, centreY, capHeight, type.textColor, light);
                }
            }
        }
    }

    /**
     * The name of the station whose area the sign is in, or MTR's "Untitled" outside a station, like MTR's own signs.
     */
    private static List<String> readLines(BlockPos pos) {
        final Station station = InitClient.findStation(pos);
        return StationSignText.lines(IGui.textOrUntitled(station == null ? "" : station.getName()));
    }

    private static void drawLine(GraphicsHolder graphicsHolder, String string, float rotation, double face, double centreY, double maxCapHeight, int color, int light) {
        final boolean signFont = StationSignText.isInSignFont(string);
        final MutableText literal = TextHelper.literal(string);
        final MutableText text = signFont ? TextHelper.setStyle(literal, Style.getEmptyMapped().withFont(SIGN_FONT)) : literal;
        final int textWidth = Math.max(1, GraphicsHolder.getTextWidth(text));
        final float scale = (float) Math.min(maxCapHeight / (signFont ? SIGN_FONT_CAP_HEIGHT : DEFAULT_FONT_CAP_HEIGHT), TEXT_MAX_WIDTH / textWidth);
        graphicsHolder.push();
        graphicsHolder.translate(0.5, centreY, 0.5);
        graphicsHolder.rotateYDegrees(rotation);
        graphicsHolder.translate(TEXT_LEFT, 0, face + TEXT_OFFSET);
        graphicsHolder.scale(scale, -scale, scale);
        graphicsHolder.translate(0, -(signFont ? SIGN_FONT_CAP_MIDDLE : DEFAULT_FONT_CAP_MIDDLE), 0);
        graphicsHolder.drawText(text, 0, 0, color, false, light);
        graphicsHolder.pop();
    }

    @Override
    public boolean rendersOutsideBoundingBox2(BlockNlDeco.BlockEntity blockEntity) {
        return true;
    }

    @Override
    public int getRenderDistance2() {
        return MagicBlockEntityRenderDistance.blocks();
    }
}
