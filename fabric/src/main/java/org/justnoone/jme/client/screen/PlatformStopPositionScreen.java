package org.justnoone.jme.client.screen;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.PacketByteBuf;
import org.justnoone.jme.mixin.RoutePlatformDataAccessor;
import org.justnoone.jme.mixin.SavedRailBasePositionAccessor;
import org.justnoone.jme.network.MagicNetworkingCompat;
import org.justnoone.jme.rail.MagicRailConstants;
import org.justnoone.jme.rail.PlatformStopPositionRegistry;
import org.mtr.core.data.Data;
import org.mtr.core.data.Depot;
import org.mtr.core.data.Platform;
import org.mtr.core.data.Position;
import org.mtr.core.data.Rail;
import org.mtr.core.data.Route;
import org.mtr.core.data.RoutePlatformData;
import org.mtr.core.data.Siding;
import org.mtr.core.data.VehicleCar;
import org.mtr.mapping.holder.ClickableWidget;
import org.mtr.mapping.holder.MinecraftClient;
import org.mtr.mapping.holder.Screen;
import org.mtr.mapping.mapper.ButtonWidgetExtension;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.mapper.GuiDrawing;
import org.mtr.mapping.mapper.ScreenExtension;
import org.mtr.mapping.mapper.TextHelper;
import org.mtr.mod.client.MinecraftClientData;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/**
 * Where trains stop at a platform: a drawing of the platform with the train on it and a line for the front of the train
 * that can be dragged along the platform, plus the Start / Middle / End presets. The train drawn is one of the trains of
 * the depots whose routes stop here (button to switch between their lengths), so the stop shown is the one trains make:
 * a train never stops with its rear off the platform when it fits on it.
 */
public class PlatformStopPositionScreen extends ScreenExtension {

    private static final int MAX_PANEL_WIDTH = 400;
    private static final int PANEL_HEIGHT = 214;
    private static final int PREVIEW_HEIGHT = 64;
    private static final int TRACK_MARGIN = 26;
    private static final int TRAIN_COLOR = MagicUiStyle.COLOR_ACCENT;
    private static final int TRAIN_CAR_GAP_COLOR = MagicUiStyle.COLOR_INSET;
    private static final int PLATFORM_COLOR = 0xFF999195;
    private static final int RAIL_COLOR = 0xFF544B50;

    private final Screen parent;
    private final Platform platform;
    private final double platformLength;
    private final List<TrainOption> trains;
    private int trainIndex;

    private PlatformStopPositionRegistry.StopPosition stopPosition;
    private double customFraction;
    private boolean dragging;

    private ButtonWidgetExtension trainButton;
    private int trainButtonWidth = Integer.MAX_VALUE;

    public PlatformStopPositionScreen(ScreenExtension parent, Platform platform) {
        this.parent = new Screen(parent);
        this.platform = platform;
        platformLength = getPlatformLength(platform);
        trains = getTrains(platform);
        stopPosition = PlatformStopPositionRegistry.get(platform.getId());
        customFraction = PlatformStopPositionRegistry.getCustomFraction(platform.getId());
    }

    @Override
    protected void init2() {
        final int[] panel = panel();
        final int panelX = panel[0];
        final int panelY = panel[1];
        final int panelWidth = panel[2];
        final int rowY = previewY(panelY) + PREVIEW_HEIGHT + 26;
        final int third = (panelWidth - MagicUiStyle.PADDING * 2 - MagicUiStyle.ROW_GAP * 2) / 3;

        addChild(new ClickableWidget(new MagicButton(panelX + MagicUiStyle.PADDING, rowY, third, MagicUiStyle.ROW_HEIGHT, TextHelper.literal("Start"), button -> preset(PlatformStopPositionRegistry.StopPosition.START))));
        addChild(new ClickableWidget(new MagicButton(panelX + MagicUiStyle.PADDING + third + MagicUiStyle.ROW_GAP, rowY, third, MagicUiStyle.ROW_HEIGHT, TextHelper.literal("Middle"), button -> preset(PlatformStopPositionRegistry.StopPosition.MIDDLE))));
        addChild(new ClickableWidget(new MagicButton(panelX + MagicUiStyle.PADDING + (third + MagicUiStyle.ROW_GAP) * 2, rowY, third, MagicUiStyle.ROW_HEIGHT, TextHelper.literal("End (MTR)"), button -> preset(PlatformStopPositionRegistry.StopPosition.END))));

        final int footerY = MagicUiStyle.footerY(panelY, PANEL_HEIGHT);
        trainButtonWidth = panelWidth - MagicUiStyle.PADDING * 2 - (MagicUiStyle.FOOTER_BUTTON_WIDTH + MagicUiStyle.ROW_GAP) * 2;
        trainButton = new MagicButton(panelX + MagicUiStyle.PADDING, footerY, trainButtonWidth, MagicUiStyle.ROW_HEIGHT, TextHelper.literal(trainLabel()), button -> {
            if (!trains.isEmpty()) {
                trainIndex = (trainIndex + 1) % trains.size();
                trainButton.setMessage2(org.mtr.mapping.holder.Text.cast(TextHelper.literal(trainLabel())));
            }
        });
        trainButton.active = trains.size() > 1;
        addChild(new ClickableWidget(trainButton));
        addChild(new ClickableWidget(new MagicButton(MagicUiStyle.footerButtonX(panelX, panelWidth, 1), footerY, MagicUiStyle.FOOTER_BUTTON_WIDTH, MagicUiStyle.ROW_HEIGHT, TextHelper.literal("Cancel"), button -> onClose2())));
        addChild(new ClickableWidget(new MagicButton(MagicUiStyle.footerButtonX(panelX, panelWidth, 0), footerY, MagicUiStyle.FOOTER_BUTTON_WIDTH, MagicUiStyle.ROW_HEIGHT, TextHelper.literal("Save"), button -> save())));
    }

    @Override
    public void render(GraphicsHolder graphicsHolder, int mouseX, int mouseY, float delta) {
        renderBackground(graphicsHolder);
        final int[] panel = panel();
        final int panelX = panel[0];
        final int panelY = panel[1];
        final int panelWidth = panel[2];
        MagicUiStyle.drawPanel(graphicsHolder, panelX, panelY, panelWidth, PANEL_HEIGHT, "Stop position - Platform " + platform.getName() + (platform.area == null ? "" : " (" + platform.getStationName() + ")"));

        final int contentY = MagicUiStyle.contentY(panelY);
        MagicUiStyle.drawText(graphicsHolder, "Drag the line to where the front of the train stops.", panelX + MagicUiStyle.PADDING, contentY, MagicUiStyle.TEXT_SECONDARY);

        final int previewX = panelX + MagicUiStyle.PADDING;
        final int previewY = previewY(panelY);
        final int previewWidth = panelWidth - MagicUiStyle.PADDING * 2;
        MagicUiStyle.drawInset(graphicsHolder, previewX, previewY, previewWidth, PREVIEW_HEIGHT);

        final int trackLeft = trackLeft(panelX);
        final int trackRight = trackRight(panelX, panelWidth);
        final int trackWidth = trackRight - trackLeft;
        final double trainLength = currentTrainLength();
        final double frontFraction = frontFraction(trainLength);
        final double trainFraction = Math.min(1, trainLength / Math.max(1e-3, platformLength));
        final int frontX = trackLeft + (int) Math.round(frontFraction * trackWidth);
        final int rearX = trackLeft + (int) Math.round((frontFraction - trainFraction) * trackWidth);
        final int railY = previewY + PREVIEW_HEIGHT / 2 + 4;
        final boolean hover = isOnLine(mouseX, mouseY, panelX, panelY, panelWidth);

        final GuiDrawing guiDrawing = new GuiDrawing(graphicsHolder);
        guiDrawing.beginDrawingRectangle();
        // Rail through the preview, the platform beside it, and its two ends.
        guiDrawing.drawRectangle(previewX + 4, railY - 1, previewX + previewWidth - 4, railY + 1, RAIL_COLOR);
        guiDrawing.drawRectangle(trackLeft, railY + 8, trackRight, railY + 14, PLATFORM_COLOR);
        guiDrawing.drawRectangle(trackLeft, railY - 14, trackLeft + 1, railY + 14, MagicUiStyle.COLOR_BORDER | 0xFF000000);
        guiDrawing.drawRectangle(trackRight - 1, railY - 14, trackRight, railY + 14, MagicUiStyle.COLOR_BORDER | 0xFF000000);
        // Direction of travel: an arrow head at the right end of the rail, centred on the 2-pixel rail (railY - 1 to
        // railY + 1), so each column is an even number of pixels tall.
        for (int i = 0; i < 5; i++) {
            guiDrawing.drawRectangle(previewX + previewWidth - 12 + i, railY - 5 + i, previewX + previewWidth - 11 + i, railY + 5 - i, RAIL_COLOR);
        }
        // The train, its cars separated by a gap, the front a little brighter.
        if (trainLength > 0) {
            guiDrawing.drawRectangle(rearX, railY - 6, frontX, railY + 6, TRAIN_COLOR);
            final TrainOption train = trains.isEmpty() ? null : trains.get(trainIndex);
            if (train != null && train.carLengths.length > 1) {
                double offset = 0;
                for (int i = 0; i < train.carLengths.length - 1; i++) {
                    offset += train.carLengths[i];
                    final int gapX = frontX - (int) Math.round(offset / Math.max(1e-3, platformLength) * trackWidth);
                    if (gapX > rearX && gapX < frontX) {
                        guiDrawing.drawRectangle(gapX, railY - 6, gapX + 1, railY + 6, TRAIN_CAR_GAP_COLOR);
                    }
                }
            }
            guiDrawing.drawRectangle(Math.max(rearX, frontX - 3), railY - 6, frontX, railY + 6, MagicUiStyle.COLOR_ACCENT_LIGHT);
        }
        // The stop line and its handle.
        final int lineColor = dragging || hover ? 0xFFFFD25A : 0xFFFFB547;
        guiDrawing.drawRectangle(frontX - 1, previewY + 6, frontX + 1, previewY + PREVIEW_HEIGHT - 4, lineColor);
        guiDrawing.drawRectangle(frontX - 4, previewY + 4, frontX + 4, previewY + 10, lineColor);
        guiDrawing.finishDrawingRectangle();

        // Short labels that fit in the margins beside the platform ends, where the stop line never goes.
        MagicUiStyle.drawText(graphicsHolder, "In", previewX + 4, previewY + 4, MagicUiStyle.TEXT_MUTED);
        final String exit = "Out";
        MagicUiStyle.drawText(graphicsHolder, exit, previewX + previewWidth - 4 - GraphicsHolder.getTextWidth(exit), previewY + 4, MagicUiStyle.TEXT_MUTED);

        final double frontMeters = frontFraction * platformLength;
        final String info = String.format(Locale.ROOT, "%s: front %.1f m into the platform (%.1f m long)", label(stopPosition), frontMeters, platformLength);
        MagicUiStyle.drawText(graphicsHolder, MagicUiStyle.fit(info, previewWidth), previewX, previewY + PREVIEW_HEIGHT + 6, MagicUiStyle.TEXT);
        if (trainLength > platformLength + 1e-3) {
            MagicUiStyle.drawText(graphicsHolder, MagicUiStyle.fit("This train is longer than the platform.", previewWidth), previewX, previewY + PREVIEW_HEIGHT + 16, MagicUiStyle.TEXT_WARNING);
        } else if (stopPosition == PlatformStopPositionRegistry.StopPosition.CUSTOM && Math.abs(frontFraction - customFraction) > 1e-3) {
            MagicUiStyle.drawText(graphicsHolder, MagicUiStyle.fit("The train is kept on the platform, so it stops further on.", previewWidth), previewX, previewY + PREVIEW_HEIGHT + 16, MagicUiStyle.TEXT_MUTED);
        }

        super.render(graphicsHolder, mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked2(double mouseX, double mouseY, int button) {
        final int[] panel = panel();
        if (button == 0 && isInPreview(mouseX, mouseY, panel[0], panel[1], panel[2])) {
            dragging = true;
            moveLine(mouseX, panel[0], panel[2]);
            return true;
        }
        return super.mouseClicked2(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged2(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (dragging) {
            final int[] panel = panel();
            moveLine(mouseX, panel[0], panel[2]);
            return true;
        }
        return super.mouseDragged2(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased2(double mouseX, double mouseY, int button) {
        dragging = false;
        return super.mouseReleased2(mouseX, mouseY, button);
    }

    @Override
    public void onClose2() {
        MinecraftClient.getInstance().openScreen(parent);
    }

    private void moveLine(double mouseX, int panelX, int panelWidth) {
        final int trackLeft = trackLeft(panelX);
        final int trackWidth = trackRight(panelX, panelWidth) - trackLeft;
        final double fraction = Math.max(0, Math.min(1, (mouseX - trackLeft) / Math.max(1, trackWidth)));
        // Snap to whole blocks of the platform, and to its far end.
        final double meters = Math.round(fraction * platformLength);
        final double snapped = platformLength <= 0 ? fraction : Math.min(1, meters / platformLength);
        if (snapped >= 0.999) {
            stopPosition = PlatformStopPositionRegistry.StopPosition.END;
            customFraction = 1;
        } else {
            stopPosition = PlatformStopPositionRegistry.StopPosition.CUSTOM;
            customFraction = snapped;
        }
    }

    private void preset(PlatformStopPositionRegistry.StopPosition preset) {
        stopPosition = preset;
        customFraction = 1;
    }

    private void save() {
        final String value;
        if (stopPosition == PlatformStopPositionRegistry.StopPosition.CUSTOM) {
            value = String.format(Locale.ROOT, "%.4f", customFraction);
            PlatformStopPositionRegistry.setCustom(platform.getId(), customFraction);
        } else {
            value = stopPosition.getSerializedId();
            PlatformStopPositionRegistry.set(platform.getId(), stopPosition);
        }
        final PacketByteBuf packet = PacketByteBufs.create();
        packet.writeLong(platform.getId());
        packet.writeString(value);
        MagicNetworkingCompat.sendToServer(MagicRailConstants.SET_PLATFORM_STOP_POSITION_PACKET_ID, packet);
        onClose2();
    }

    /**
     * Where the front stops for the chosen position, the same way {@link PlatformStopPositionRegistry} works it out.
     */
    private double frontFraction(double trainLength) {
        final double length = Math.max(1e-3, platformLength);
        final double train = Math.max(0, Math.min(length, trainLength));
        final double wanted;
        switch (stopPosition) {
            case START:
                wanted = train;
                break;
            case MIDDLE:
                wanted = (length + train) * 0.5;
                break;
            case CUSTOM:
                wanted = customFraction * length;
                break;
            case END:
            default:
                wanted = length;
                break;
        }
        return Math.max(train, Math.min(length, wanted)) / length;
    }

    private double currentTrainLength() {
        return trains.isEmpty() ? 0 : trains.get(trainIndex).length;
    }

    private String trainLabel() {
        return MagicUiStyle.fit(trainLabelFull(), trainButtonWidth - 8);
    }

    private String trainLabelFull() {
        if (trains.isEmpty()) {
            return "No train of this platform's routes";
        }
        final TrainOption train = trains.get(trainIndex);
        final String cars = String.format(Locale.ROOT, "%d car%s, %.0f m", train.carLengths.length, train.carLengths.length == 1 ? "" : "s", train.length);
        if (trains.size() == 1) {
            return cars + " (" + train.depotName + ")";
        }
        // Several depots with different trains serve the platform: say whose train this is and that clicking switches.
        return String.format(Locale.ROOT, "Train %d/%d: %s (%s)", trainIndex + 1, trains.size(), cars, train.depotName);
    }

    private static String label(PlatformStopPositionRegistry.StopPosition stopPosition) {
        switch (stopPosition) {
            case START:
                return "Start";
            case MIDDLE:
                return "Middle";
            case CUSTOM:
                return "Custom";
            case END:
            default:
                return "End";
        }
    }

    private int[] panel() {
        return MagicUiStyle.centeredPanel(width, height, MAX_PANEL_WIDTH, PANEL_HEIGHT);
    }

    private static int previewY(int panelY) {
        return MagicUiStyle.contentY(panelY) + MagicUiStyle.LINE_HEIGHT + 4;
    }

    private static int trackLeft(int panelX) {
        return panelX + MagicUiStyle.PADDING + TRACK_MARGIN;
    }

    private static int trackRight(int panelX, int panelWidth) {
        return panelX + panelWidth - MagicUiStyle.PADDING - TRACK_MARGIN;
    }

    private boolean isInPreview(double mouseX, double mouseY, int panelX, int panelY, int panelWidth) {
        final int previewY = previewY(panelY);
        return mouseX >= panelX + MagicUiStyle.PADDING && mouseX <= panelX + panelWidth - MagicUiStyle.PADDING && mouseY >= previewY && mouseY <= previewY + PREVIEW_HEIGHT;
    }

    private boolean isOnLine(double mouseX, double mouseY, int panelX, int panelY, int panelWidth) {
        if (!isInPreview(mouseX, mouseY, panelX, panelY, panelWidth)) {
            return false;
        }
        final int trackLeft = trackLeft(panelX);
        final int frontX = trackLeft + (int) Math.round(frontFraction(currentTrainLength()) * (trackRight(panelX, panelWidth) - trackLeft));
        return Math.abs(mouseX - frontX) <= 4;
    }

    private static double getPlatformLength(Platform platform) {
        final Position position1 = ((SavedRailBasePositionAccessor) (Object) platform).jme$getPosition1();
        final Position position2 = ((SavedRailBasePositionAccessor) (Object) platform).jme$getPosition2();
        if (position1 == null || position2 == null) {
            return 1;
        }
        for (final MinecraftClientData data : new MinecraftClientData[]{MinecraftClientData.getInstance(), MinecraftClientData.getDashboardInstance()}) {
            if (data != null) {
                final Rail rail = Data.tryGet(data.positionsToRail, position1, position2);
                if (rail != null) {
                    return Math.max(1, rail.railMath.getLength());
                }
            }
        }
        final double dx = position1.getX() - position2.getX();
        final double dy = position1.getY() - position2.getY();
        final double dz = position1.getZ() - position2.getZ();
        return Math.max(1, Math.sqrt(dx * dx + dy * dy + dz * dz));
    }

    /**
     * The trains (by their cars) of the depots that run a route stopping at the platform, shortest first.
     */
    private static List<TrainOption> getTrains(Platform platform) {
        final MinecraftClientData data = MinecraftClientData.getDashboardInstance();
        final List<TrainOption> result = new ArrayList<>();
        if (data == null) {
            return result;
        }
        final Set<Long> routeIds = new HashSet<>();
        for (final Route route : data.routes) {
            for (final RoutePlatformData routePlatformData : route.getRoutePlatforms()) {
                if (((RoutePlatformDataAccessor) (Object) routePlatformData).jme$getPlatformId() == platform.getId()) {
                    routeIds.add(route.getId());
                    break;
                }
            }
        }
        final Set<String> seen = new TreeSet<>();
        for (final Siding siding : data.sidings) {
            final Depot depot = siding.area;
            if (depot == null || siding.getVehicleCars().isEmpty()) {
                continue;
            }
            boolean serves = false;
            for (final long routeId : depot.getRouteIds()) {
                if (routeIds.contains(routeId)) {
                    serves = true;
                    break;
                }
            }
            if (!serves) {
                continue;
            }
            final double[] carLengths = new double[siding.getVehicleCars().size()];
            for (int i = 0; i < carLengths.length; i++) {
                final VehicleCar car = siding.getVehicleCars().get(i);
                carLengths[i] = car.getLength();
            }
            final double length = Siding.getTotalVehicleLength(siding.getVehicleCars());
            // Trains are told apart the way the button shows them (cars and whole metres), so two that look the same are
            // listed once.
            final String key = String.format(Locale.ROOT, "%d:%.0f", carLengths.length, length);
            if (seen.add(key)) {
                final String depotName = depot.getName() == null || depot.getName().isEmpty() ? "depot" : depot.getName().split("\\|", 2)[0];
                result.add(new TrainOption(length, carLengths, depotName));
            }
        }
        result.sort((a, b) -> Double.compare(a.length, b.length));
        return result;
    }

    private static final class TrainOption {
        private final double length;
        private final double[] carLengths;
        private final String depotName;

        private TrainOption(double length, double[] carLengths, String depotName) {
            this.length = length;
            this.carLengths = carLengths;
            this.depotName = depotName;
        }
    }
}
