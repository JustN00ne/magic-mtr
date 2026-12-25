/*
 * Universal rails. Licence notices: THIRD_PARTY_NOTICES (in the jar).
 */
package org.justnoone.jme.client.screen;

import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;
import org.justnoone.jme.client.UniversalNodePreview;
import org.justnoone.jme.rail.universal.RailPose;
import org.justnoone.jme.rail.universal.RailPoseHolder;
import org.justnoone.jme.universal.BlockUniversalNode;
import org.justnoone.jme.universal.UniversalNodePackets;
import org.mtr.core.data.Position;
import org.mtr.core.data.Rail;
import org.mtr.mapping.holder.Text;
import org.mtr.mapping.mapper.ButtonWidgetExtension;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.mapper.TextHelper;
import org.mtr.mod.Init;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.packet.ClientPacketHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleConsumer;

/**
 * A universal node's screen, opened by right-clicking it with MTR's brush: its direction (bound to its rails, or free),
 * offset inside the block, pitch and roll, superelevation and half gauge. The node and lines along its rails follow the
 * settings while they are changed ({@link UniversalNodePreview}). Its rails are listed with buttons to change their shape
 * (MTR's screen) or tilt. Saving a node with rails rebuilds them on the server.
 */
public class UniversalNodeScreen extends SidePanelScreen {

    private static final double MAX_OFFSET = BlockUniversalNode.BlockEntity.MAX_OFFSET;
    private static final double MAX_PITCH = BlockUniversalNode.BlockEntity.MAX_PITCH_DEGREES;
    private static final double MAX_ROLL = BlockUniversalNode.BlockEntity.MAX_ROLL_DEGREES;

    private final BlockPos pos;
    private double direction;
    private boolean bonded;
    private final boolean connected;
    private double offsetX, offsetY, offsetZ;
    private double pitch, roll;
    private boolean superelevation;
    private double halfGauge;
    private int railPage;
    private int railsY;

    private UniversalNodeScreen(BlockPos pos, BlockUniversalNode.BlockEntity node) {
        super("Universal Rail Node");
        this.pos = pos;
        direction = node.getDirectionDegrees() % 180;
        bonded = node.isDirectionBonded();
        connected = node.isConnected();
        offsetX = node.getOffsetX();
        offsetY = node.getOffsetY();
        offsetZ = node.getOffsetZ();
        pitch = node.getPitchDegrees();
        roll = node.getRollDegrees();
        superelevation = node.isSuperelevationEnabled();
        halfGauge = node.getHalfGauge();
    }

    /**
     * Opens the screen of the node at the position, with its settings as last synced to this client.
     */
    public static void open(BlockPos pos) {
        final BlockEntity blockEntity = MinecraftClient.getInstance().world == null ? null : MinecraftClient.getInstance().world.getBlockEntity(pos);
        if (blockEntity instanceof BlockUniversalNode.BlockEntity) {
            open(new UniversalNodeScreen(pos.toImmutable(), (BlockUniversalNode.BlockEntity) blockEntity));
        }
    }

    @Override
    protected void initContent() {
        int y = MagicUiStyle.contentY(PANEL_X);
        setting(y, "Direction (°)", 0, 179.9, 0.1, direction, value -> direction = value);
        y += ROW;
        setting(y, "Offset X (m)", -MAX_OFFSET, MAX_OFFSET, 0.01, offsetX, value -> offsetX = value);
        y += ROW;
        setting(y, "Offset Y (m)", -MAX_OFFSET, MAX_OFFSET, 0.01, offsetY, value -> offsetY = value);
        y += ROW;
        setting(y, "Offset Z (m)", -MAX_OFFSET, MAX_OFFSET, 0.01, offsetZ, value -> offsetZ = value);
        y += ROW;
        setting(y, "Pitch (°)", -MAX_PITCH, MAX_PITCH, 0.1, pitch, value -> pitch = value);
        y += ROW;
        setting(y, "Roll (°)", -MAX_ROLL, MAX_ROLL, 0.1, roll, value -> roll = value);
        y += ROW;
        setting(y, "Half gauge (m)", BlockUniversalNode.BlockEntity.MIN_HALF_GAUGE, BlockUniversalNode.BlockEntity.MAX_HALF_GAUGE, 0.01, halfGauge, value -> halfGauge = value);
        y += ROW;

        final int half = (CONTENT_WIDTH - 4) / 2;
        final ButtonWidgetExtension[] buttons = new ButtonWidgetExtension[2];
        buttons[0] = addButton(CONTENT_X, y, half, bindLabel(), () -> {
            bonded = !bonded;
            setLabel(buttons[0], bindLabel());
        });
        // A node with rails keeps its direction.
        buttons[0].setActiveMapped(!connected);
        buttons[1] = addButton(CONTENT_X + half + 4, y, half, superelevationLabel(), () -> {
            superelevation = !superelevation;
            setLabel(buttons[1], superelevationLabel());
            preview();
        });
        y += ROW + 2;

        railsY = y;
        final List<RailEnd> rails = rails();
        final int rows = railRows();
        final int pages = Math.max(1, (rails.size() + rows - 1) / rows);
        railPage %= pages;
        if (pages > 1) {
            addButton(CONTENT_X, MagicUiStyle.footerY(PANEL_X, panelHeight()), 40, (railPage + 1) + "/" + pages + " >", () -> {
                railPage++;
                relayout();
            });
        }
        y += 13;
        for (int i = railPage * rows; i < Math.min(rails.size(), (railPage + 1) * rows); i++) {
            final RailEnd rail = rails.get(i);
            addButton(CONTENT_X + CONTENT_WIDTH - 90, y, 48, "Shape", () -> ClientPacketHelper.openRailShapeModifierScreen(rail.hexId));
            addButton(CONTENT_X + CONTENT_WIDTH - 38, y, 38, "Tilt", () -> RailTiltScreen.open(pos, rail.otherPos, rail.pose));
            y += ROW;
        }
        preview();
    }

    private int railRows() {
        return Math.max(1, (MagicUiStyle.footerY(PANEL_X, panelHeight()) - 14 - railsY - 13) / ROW);
    }

    private void setting(int y, String label, double min, double max, double step, double value, DoubleConsumer setter) {
        addValue(y, label, min, max, step, value, newValue -> {
            setter.accept(newValue);
            preview();
        });
    }

    private void preview() {
        UniversalNodePreview.show(pos, direction, offsetX, offsetY, offsetZ, pitch, roll, superelevation, halfGauge);
    }

    @Override
    protected void renderContent(GraphicsHolder graphicsHolder, int mouseX, int mouseY) {
        final List<RailEnd> rails = rails();
        MagicUiStyle.drawSection(graphicsHolder, "Rails", CONTENT_X, railsY, CONTENT_WIDTH);
        final int rows = railRows();
        int y = railsY + 13;
        for (int i = railPage * rows; i < Math.min(rails.size(), (railPage + 1) * rows); i++) {
            final BlockPos other = rails.get(i).otherPos;
            MagicUiStyle.drawText(graphicsHolder, MagicUiStyle.fit("to " + other.getX() + ", " + other.getY() + ", " + other.getZ(), CONTENT_WIDTH - 94), CONTENT_X, y + 6, MagicUiStyle.TEXT);
            y += ROW;
        }
        final int impossible = UniversalNodePreview.getImpossibleRails();
        final int noteY = MagicUiStyle.footerY(PANEL_X, panelHeight()) - 12;
        if (impossible > 0) {
            MagicUiStyle.drawText(graphicsHolder, MagicUiStyle.fit(impossible + (impossible == 1 ? " rail" : " rails") + " cannot be made like this", CONTENT_WIDTH), CONTENT_X, noteY, MagicUiStyle.TEXT_WARNING);
        } else {
            MagicUiStyle.drawText(graphicsHolder, MagicUiStyle.fit(rails.isEmpty() ? "No rails yet" : "Drag the world to look around", CONTENT_WIDTH), CONTENT_X, noteY, MagicUiStyle.TEXT_MUTED);
        }
    }

    @Override
    protected void save() {
        UniversalNodePackets.sendSettings(pos, direction, bonded, offsetX, offsetY, offsetZ, pitch, roll, superelevation, halfGauge);
    }

    @Override
    protected void closed(boolean wasSaved) {
        if (wasSaved) {
            UniversalNodePreview.keep();
        } else {
            UniversalNodePreview.cancel();
        }
    }

    private List<RailEnd> rails() {
        final List<RailEnd> rails = new ArrayList<>();
        final Map<Position, Rail> connections = MinecraftClientData.getInstance().positionsToRail.get(Init.blockPosToPosition(new org.mtr.mapping.holder.BlockPos(pos)));
        if (connections != null) {
            connections.forEach((position, rail) -> rails.add(new RailEnd(
                    new BlockPos((int) position.getX(), (int) position.getY(), (int) position.getZ()), rail.getHexId(), RailPoseHolder.peek(rail))));
        }
        return rails;
    }

    private static void setLabel(ButtonWidgetExtension button, String label) {
        button.setMessage2(Text.cast(TextHelper.literal(label)));
    }

    private String bindLabel() {
        return bonded || connected ? "§a● Bound" : "Free";
    }

    private String superelevationLabel() {
        return (superelevation ? "§a● " : "") + "Superelevation";
    }

    private static final class RailEnd {
        private final BlockPos otherPos;
        private final String hexId;
        private final RailPose pose;

        private RailEnd(BlockPos otherPos, String hexId, RailPose pose) {
            this.otherPos = otherPos;
            this.hexId = hexId;
            this.pose = pose;
        }
    }

    /**
     * The tilt of one rail along its length: at its start, middle and end (operators, or builders in creative mode).
     * Clearing it makes the rail follow its nodes' roll again.
     */
    public static class RailTiltScreen extends SidePanelScreen {

        private final BlockPos pos;
        private final BlockPos otherPos;
        private double start, middle, end, halfGauge;
        private boolean clear;

        private RailTiltScreen(BlockPos pos, BlockPos otherPos, RailPose pose) {
            super("Rail Tilt");
            this.pos = pos;
            this.otherPos = otherPos;
            start = pose.hasRailTilt() ? pose.railTiltStartDegrees : pose.roll1Degrees;
            middle = pose.hasRailTilt() ? pose.railTiltMiddleDegrees : (pose.roll1Degrees + pose.roll2Degrees) / 2;
            end = pose.hasRailTilt() ? pose.railTiltEndDegrees : pose.roll2Degrees;
            halfGauge = pose.halfGauge;
        }

        static void open(BlockPos pos, BlockPos otherPos, RailPose pose) {
            open(new RailTiltScreen(pos, otherPos, pose));
        }

        @Override
        protected void initContent() {
            final double limit = RailPose.MAX_RAIL_TILT_DEGREES;
            int y = MagicUiStyle.contentY(PANEL_X) + 14;
            addValue(y, "Start (°)", -limit, limit, 0.1, start, value -> start = value);
            y += ROW;
            addValue(y, "Middle (°)", -limit, limit, 0.1, middle, value -> middle = value);
            y += ROW;
            addValue(y, "End (°)", -limit, limit, 0.1, end, value -> end = value);
            y += ROW;
            addValue(y, "Half gauge (m)", BlockUniversalNode.BlockEntity.MIN_HALF_GAUGE, BlockUniversalNode.BlockEntity.MAX_HALF_GAUGE, 0.01, halfGauge, value -> halfGauge = value);
            y += ROW;
            addButton(CONTENT_X, y, 100, "Clear tilt", () -> {
                clear = true;
                saveAndClose();
            });
        }

        @Override
        protected void renderContent(GraphicsHolder graphicsHolder, int mouseX, int mouseY) {
            MagicUiStyle.drawText(graphicsHolder, MagicUiStyle.fit("Rail to " + otherPos.getX() + ", " + otherPos.getY() + ", " + otherPos.getZ(), CONTENT_WIDTH), CONTENT_X, MagicUiStyle.contentY(PANEL_X), MagicUiStyle.TEXT_ACCENT);
            final int y = MagicUiStyle.contentY(PANEL_X) + 14 + ROW * 5 + 4;
            MagicUiStyle.drawText(graphicsHolder, "Start is at the lower node position", CONTENT_X, y, MagicUiStyle.TEXT_MUTED);
            MagicUiStyle.drawText(graphicsHolder, "(x, then y, then z). Needs operator", CONTENT_X, y + 11, MagicUiStyle.TEXT_MUTED);
            MagicUiStyle.drawText(graphicsHolder, "rights or creative mode.", CONTENT_X, y + 22, MagicUiStyle.TEXT_MUTED);
        }

        @Override
        protected void save() {
            UniversalNodePackets.sendRailTilt(pos, otherPos, !clear, start, middle, end, halfGauge);
        }
    }
}
