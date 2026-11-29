package org.justnoone.jme.client.screen;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.PacketByteBuf;
import org.justnoone.jme.client.DashboardRemoteMap;
import org.justnoone.jme.network.MagicNetworkingCompat;
import org.justnoone.jme.rail.CarStopMarkerRegistry;
import org.justnoone.jme.rail.MagicRailConstants;
import org.justnoone.jme.util.RouteTypeKeys;
import org.mtr.core.data.Platform;
import org.mtr.mapping.holder.ClickableWidget;
import org.mtr.mapping.holder.Text;
import org.mtr.mapping.mapper.ButtonWidgetExtension;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.mapper.ScreenExtension;
import org.mtr.mapping.mapper.TextFieldWidgetExtension;
import org.mtr.mapping.mapper.TextHelper;
import org.mtr.mapping.tool.TextCase;
import org.mtr.mod.client.MinecraftClientData;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Sets the rule of a car stop marker. What a board can say depends on its style: British boards a car count, a range or
 * S; Dutch boards one number, or none (blank: every train); French boards car counts (eg 10/12), TGV and a number of
 * coupled sets, or TT; German boards a length plate (eg 130 m) or no plate. The server links the
 * marker to the closest platform when it is saved and refuses rules that overlap another marker of that platform.
 */
public class CarStopMarkerScreen extends ScreenExtension {

    private static final int MAX_PANEL_WIDTH = 340;
    /**
     * Dutch markers have a second column, on the right, for the route types they apply to and the reference car length;
     * the panel is wider instead of taller, so it fits small screens (GUI scale 4).
     */
    private static final int MAX_DUTCH_PANEL_WIDTH = 480;
    private static final int PANEL_HEIGHT = 222;
    private static final int ROUTE_TYPE_COLUMNS = 2;
    private static final int ROUTE_TYPE_BUTTON_HEIGHT = 16;
    /**
     * Short labels of {@link RouteTypeKeys#TRAIN_ROUTE_TYPE_ORDER}, to fit four buttons in a row.
     */
    private static final String[] ROUTE_TYPE_SHORT_LABELS = {"Train", "Metro", "Commuter", "Regional", "Intercity", "High-Speed", "Light Rail", "Tram", "Bus", "Trolleybus", "Freight"};
    private static final int MODE_COUNT = 0;
    private static final int MODE_RANGE = 1;
    private static final int MODE_S = 2;
    private static final int MODE_LIST = 3;
    private static final int MODE_TGV = 4;
    private static final int MODE_LENGTH = 5;

    private final long x;
    private final long y;
    private final long z;
    private final String dimension;
    private final CarStopMarkerRegistry.Style style;
    private final Set<String> routeTypes = new TreeSet<>();
    private String carLengthText;
    private double carLength;
    /**
     * The modes this style of board offers, in button order.
     */
    private final int[] modes;
    private int mode;
    private String countText = "4";
    private String fromText = "4";
    private String toText = "8";
    private String listText = "4";
    private String tgvText = "1";
    private String lengthText = "200";

    private TextFieldWidgetExtension countField;
    private TextFieldWidgetExtension fromField;
    private TextFieldWidgetExtension toField;
    private TextFieldWidgetExtension listField;
    private TextFieldWidgetExtension tgvField;
    private TextFieldWidgetExtension lengthField;
    private final ButtonWidgetExtension[] modeButtons;
    private final ButtonWidgetExtension[] routeTypeButtons = new ButtonWidgetExtension[RouteTypeKeys.TRAIN_ROUTE_TYPE_ORDER.length];
    private TextFieldWidgetExtension carLengthField;
    private ButtonWidgetExtension saveButton;

    private CarStopMarkerRegistry.Rule rule;
    private String status = "";
    private boolean valid;

    public CarStopMarkerScreen(long x, long y, long z) {
        this.x = x;
        this.y = y;
        this.z = z;
        dimension = DashboardRemoteMap.getDimension();
        final net.minecraft.client.world.ClientWorld world = net.minecraft.client.MinecraftClient.getInstance().world;
        final net.minecraft.block.Block block = world == null ? null : world.getBlockState(new net.minecraft.util.math.BlockPos((int) x, (int) y, (int) z)).getBlock();
        style = block instanceof org.justnoone.jme.block.BlockCarStopMarker ? ((org.justnoone.jme.block.BlockCarStopMarker) block).style : CarStopMarkerRegistry.Style.UK;
        final CarStopMarkerRegistry.Marker marker = CarStopMarkerRegistry.get(dimension, x, y, z);
        routeTypes.addAll(marker == null ? style.defaultRouteTypes() : marker.routeTypes);
        carLengthText = marker == null || marker.carLength <= 0 ? "" : formatLength(marker.carLength);
        switch (style) {
            case NL_INTERCITY:
            case NL_SPRINTER:
                modes = new int[]{MODE_COUNT, MODE_S};
                break;
            case FR:
                modes = new int[]{MODE_LIST, MODE_TGV, MODE_S};
                break;
            case DE:
                modes = new int[]{MODE_LENGTH, MODE_S};
                break;
            default:
                modes = new int[]{MODE_COUNT, MODE_RANGE, MODE_S};
                break;
        }
        modeButtons = new ButtonWidgetExtension[modes.length];
        mode = modes[0];
        if (marker != null) {
            final CarStopMarkerRegistry.Rule markerRule = marker.rule;
            if (markerRule.isS()) {
                mode = MODE_S;
            } else if (markerRule.kind == CarStopMarkerRegistry.Rule.Kind.TGV) {
                mode = MODE_TGV;
                tgvText = Integer.toString(markerRule.min);
            } else if (markerRule.kind == CarStopMarkerRegistry.Rule.Kind.LENGTH) {
                mode = MODE_LENGTH;
                lengthText = Integer.toString(markerRule.min);
            } else if (style == CarStopMarkerRegistry.Style.FR) {
                mode = MODE_LIST;
                listText = markerRule.toString();
            } else if (markerRule.isSingleCount()) {
                mode = MODE_COUNT;
                countText = Integer.toString(markerRule.min);
            } else {
                mode = MODE_RANGE;
                fromText = Integer.toString(markerRule.min);
                toText = Integer.toString(markerRule.max);
            }
        }
    }

    @Override
    protected void init2() {
        final int[] panel = panel();
        final int panelX = panel[0];
        final int panelY = panel[1];
        final int panelWidth = panel[2];
        final int innerWidth = panelWidth - MagicUiStyle.PADDING * 2;
        final int contentY = MagicUiStyle.contentY(panelY);
        final int leftWidth = leftWidth(innerWidth);
        final int rightX = panelX + MagicUiStyle.PADDING + leftWidth + MagicUiStyle.PADDING;
        final int rightWidth = innerWidth - leftWidth - MagicUiStyle.PADDING;

        final int buttonWidth = (leftWidth - MagicUiStyle.ROW_GAP * (modes.length - 1)) / modes.length;
        for (int i = 0; i < modes.length; i++) {
            final int newMode = modes[i];
            modeButtons[i] = new MagicButton(panelX + MagicUiStyle.PADDING + i * (buttonWidth + MagicUiStyle.ROW_GAP), contentY + 12, buttonWidth, MagicUiStyle.ROW_HEIGHT, TextHelper.literal(modeLabel(newMode)), button -> {
                mode = newMode;
                updateWidgets();
            });
            addChild(new ClickableWidget(modeButtons[i]));
        }

        final int fieldX = panelX + MagicUiStyle.PADDING;
        final int fieldY = contentY + 50;
        countField = new TextFieldWidgetExtension(fieldX, fieldY, 80, MagicUiStyle.ROW_HEIGHT, 2, TextCase.DEFAULT, "\\D", "4");
        countField.setText2(countText);
        fromField = new TextFieldWidgetExtension(fieldX, fieldY, 60, MagicUiStyle.ROW_HEIGHT, 2, TextCase.DEFAULT, "\\D", "4");
        fromField.setText2(fromText);
        toField = new TextFieldWidgetExtension(fieldX + 90, fieldY, 60, MagicUiStyle.ROW_HEIGHT, 2, TextCase.DEFAULT, "\\D", "8");
        toField.setText2(toText);
        listField = new TextFieldWidgetExtension(fieldX, fieldY, 100, MagicUiStyle.ROW_HEIGHT, 11, TextCase.DEFAULT, "[^0-9/]", "10/12");
        listField.setText2(listText);
        tgvField = new TextFieldWidgetExtension(fieldX, fieldY, 40, MagicUiStyle.ROW_HEIGHT, 1, TextCase.DEFAULT, "\\D", "1");
        tgvField.setText2(tgvText);
        lengthField = new TextFieldWidgetExtension(fieldX, fieldY, 80, MagicUiStyle.ROW_HEIGHT, 4, TextCase.DEFAULT, "\\D", "200");
        lengthField.setText2(lengthText);
        addChild(new ClickableWidget(countField));
        addChild(new ClickableWidget(fromField));
        addChild(new ClickableWidget(toField));
        addChild(new ClickableWidget(listField));
        addChild(new ClickableWidget(tgvField));
        addChild(new ClickableWidget(lengthField));

        if (style.isDutch()) {
            final int columnWidth = (rightWidth - MagicUiStyle.ROW_GAP * (ROUTE_TYPE_COLUMNS - 1)) / ROUTE_TYPE_COLUMNS;
            for (int i = 0; i < routeTypeButtons.length; i++) {
                final String routeType = RouteTypeKeys.TRAIN_ROUTE_TYPE_ORDER[i];
                final int column = i % ROUTE_TYPE_COLUMNS;
                final int row = i / ROUTE_TYPE_COLUMNS;
                routeTypeButtons[i] = new MagicButton(rightX + column * (columnWidth + MagicUiStyle.ROW_GAP), contentY + 14 + row * (ROUTE_TYPE_BUTTON_HEIGHT + 2), columnWidth, ROUTE_TYPE_BUTTON_HEIGHT, TextHelper.literal(ROUTE_TYPE_SHORT_LABELS[i]), button -> {
                    if (!routeTypes.remove(routeType)) {
                        routeTypes.add(routeType);
                    }
                    updateWidgets();
                });
                addChild(new ClickableWidget(routeTypeButtons[i]));
            }
            carLengthField = new TextFieldWidgetExtension(rightX, contentY + 140, 50, MagicUiStyle.ROW_HEIGHT, 6, TextCase.DEFAULT, "[^0-9.]", "");
            carLengthField.setText2(carLengthText);
            addChild(new ClickableWidget(carLengthField));
        }

        final int footerY = MagicUiStyle.footerY(panelY, panel[3]);
        final ButtonWidgetExtension clearButton = new MagicButton(panelX + MagicUiStyle.PADDING, footerY, MagicUiStyle.FOOTER_BUTTON_WIDTH, MagicUiStyle.ROW_HEIGHT, TextHelper.literal("Clear"), button -> send(""));
        clearButton.active = CarStopMarkerRegistry.get(dimension, x, y, z) != null;
        addChild(new ClickableWidget(clearButton));
        addChild(new ClickableWidget(new MagicButton(MagicUiStyle.footerButtonX(panelX, panelWidth, 1), footerY, MagicUiStyle.FOOTER_BUTTON_WIDTH, MagicUiStyle.ROW_HEIGHT, TextHelper.literal("Cancel"), button -> onClose2())));
        saveButton = new MagicButton(MagicUiStyle.footerButtonX(panelX, panelWidth, 0), footerY, MagicUiStyle.FOOTER_BUTTON_WIDTH, MagicUiStyle.ROW_HEIGHT, TextHelper.literal("Save"), button -> {
            if (rule != null) {
                send(rule.toString());
            }
        });
        addChild(new ClickableWidget(saveButton));
        updateWidgets();
    }

    @Override
    public void render(GraphicsHolder graphicsHolder, int mouseX, int mouseY, float delta) {
        renderBackground(graphicsHolder);
        final int[] panel = panel();
        final int panelX = panel[0];
        final int panelY = panel[1];
        final int panelWidth = panel[2];
        final int innerWidth = panelWidth - MagicUiStyle.PADDING * 2;
        final int left = panelX + MagicUiStyle.PADDING;
        final int contentY = MagicUiStyle.contentY(panelY);
        final int leftWidth = leftWidth(innerWidth);
        final int rightX = left + leftWidth + MagicUiStyle.PADDING;
        final int rightWidth = innerWidth - leftWidth - MagicUiStyle.PADDING;
        MagicUiStyle.drawPanel(graphicsHolder, panelX, panelY, panelWidth, panel[3], title() + " - " + x + ", " + y + ", " + z);

        countText = countField.getText2();
        fromText = fromField.getText2();
        toText = toField.getText2();
        listText = listField.getText2();
        tgvText = tgvField.getText2();
        lengthText = lengthField.getText2();
        if (carLengthField != null) {
            carLengthText = carLengthField.getText2();
        }
        updateRule();

        MagicUiStyle.drawText(graphicsHolder, "Which trains stop at this marker?", left, contentY, MagicUiStyle.TEXT_SECONDARY);
        MagicUiStyle.drawText(graphicsHolder, MagicUiStyle.fit(fieldLabel(), leftWidth), left, contentY + 39, MagicUiStyle.TEXT_MUTED);
        if (mode == MODE_RANGE) {
            MagicUiStyle.drawText(graphicsHolder, "-", left + 72, contentY + 56, MagicUiStyle.TEXT);
        } else if (mode == MODE_LENGTH) {
            MagicUiStyle.drawText(graphicsHolder, "m", left + 86, contentY + 56, MagicUiStyle.TEXT);
        }
        if (mode == MODE_S) {
            MagicUiStyle.drawText(graphicsHolder, MagicUiStyle.fit(everyTrainText(), leftWidth), left, contentY + 50, MagicUiStyle.TEXT);
        }

        MagicUiStyle.drawText(graphicsHolder, MagicUiStyle.fit(status, leftWidth), left, contentY + 80, valid ? MagicUiStyle.TEXT_OK : MagicUiStyle.TEXT_ERROR);

        final int platformY = contentY + 98;
        if (style.isDutch()) {
            MagicUiStyle.drawSection(graphicsHolder, "Route types", rightX, contentY, rightWidth);
            MagicUiStyle.drawSection(graphicsHolder, "Car length (blocks)", rightX, contentY + 128, rightWidth);
            MagicUiStyle.drawText(graphicsHolder, MagicUiStyle.fit("empty: count cars", rightWidth - 56), rightX + 56, contentY + 146, MagicUiStyle.TEXT_MUTED);
        }

        final CarStopMarkerRegistry.Marker marker = CarStopMarkerRegistry.get(dimension, x, y, z);
        MagicUiStyle.drawSection(graphicsHolder, "Platform", left, platformY, leftWidth);
        if (marker == null) {
            MagicUiStyle.drawText(graphicsHolder, MagicUiStyle.fit("Linked to the closest MTR platform (within 6 blocks) when saved.", leftWidth), left, platformY + 14, MagicUiStyle.TEXT_MUTED);
        } else {
            MagicUiStyle.drawText(graphicsHolder, MagicUiStyle.fit("Linked to " + describePlatform(marker.platformId), leftWidth), left, platformY + 14, MagicUiStyle.TEXT);
            final List<String> others = new ArrayList<>();
            for (final CarStopMarkerRegistry.Marker other : CarStopMarkerRegistry.getForPlatform(marker.platformId)) {
                if (!other.key().equals(marker.key())) {
                    others.add(other.rule + shortStyle(other.style));
                }
            }
            MagicUiStyle.drawText(graphicsHolder, MagicUiStyle.fit(others.isEmpty() ? "No other markers on this platform." : "Other markers: " + String.join(", ", others), leftWidth), left, platformY + 26, MagicUiStyle.TEXT_MUTED);
        }
        MagicUiStyle.drawText(graphicsHolder, MagicUiStyle.fit("Trains stop with their front at the marker.", leftWidth), left, platformY + 44, MagicUiStyle.TEXT_MUTED);

        super.render(graphicsHolder, mouseX, mouseY, delta);
    }

    @Override
    public boolean isPauseScreen2() {
        return false;
    }

    private void updateWidgets() {
        for (int i = 0; i < modes.length; i++) {
            modeButtons[i].setMessage2(Text.cast(modes[i] == mode ? MagicUiStyle.selectedLabel(modeLabel(modes[i])) : TextHelper.literal(modeLabel(modes[i]))));
        }
        for (int i = 0; i < routeTypeButtons.length; i++) {
            if (routeTypeButtons[i] != null) {
                final boolean selected = routeTypes.contains(RouteTypeKeys.TRAIN_ROUTE_TYPE_ORDER[i]);
                routeTypeButtons[i].setMessage2(Text.cast(selected ? MagicUiStyle.selectedLabel(ROUTE_TYPE_SHORT_LABELS[i]) : TextHelper.literal("§7" + ROUTE_TYPE_SHORT_LABELS[i])));
            }
        }
        countField.setVisible2(mode == MODE_COUNT);
        fromField.setVisible2(mode == MODE_RANGE);
        toField.setVisible2(mode == MODE_RANGE);
        listField.setVisible2(mode == MODE_LIST);
        tgvField.setVisible2(mode == MODE_TGV);
        lengthField.setVisible2(mode == MODE_LENGTH);
        updateRule();
    }

    private void updateRule() {
        final String text;
        switch (mode) {
            case MODE_S:
                text = "S";
                break;
            case MODE_RANGE:
                text = fromText + "-" + toText;
                break;
            case MODE_LIST:
                text = listText;
                break;
            case MODE_TGV:
                text = tgvText.isEmpty() ? "" : "TGV" + tgvText;
                break;
            case MODE_LENGTH:
                text = lengthText.isEmpty() ? "" : lengthText + "m";
                break;
            default:
                text = countText;
                break;
        }
        final String[] error = new String[1];
        rule = CarStopMarkerRegistry.Rule.parse(text, error);
        if (rule == null && text.isEmpty()) {
            if (mode == MODE_TGV) {
                error[0] = "Enter the number of coupled sets (1 or 2)";
            } else if (mode == MODE_LENGTH) {
                error[0] = "Enter the length in metres (blocks), eg 130";
            }
        }
        if (rule != null) {
            final String styleError = style.checkRule(rule);
            if (styleError != null) {
                rule = null;
                error[0] = styleError;
            }
        }
        if (rule != null && style.isDutch()) {
            final String trimmed = carLengthText == null ? "" : carLengthText.trim();
            carLength = 0;
            if (!trimmed.isEmpty()) {
                try {
                    carLength = Double.parseDouble(trimmed);
                } catch (NumberFormatException ignored) {
                    carLength = -1;
                }
            }
            if (routeTypes.isEmpty()) {
                rule = null;
                error[0] = "Choose at least one route type";
            } else if (!(carLength >= 0) || carLength > 1000 || (!trimmed.isEmpty() && carLength == 0)) {
                rule = null;
                error[0] = "The car length is a number of blocks, eg 20, or empty";
            }
        }
        String conflict = null;
        final CarStopMarkerRegistry.Marker marker = CarStopMarkerRegistry.get(dimension, x, y, z);
        if (rule != null && marker != null) {
            // Checked here for the platform the marker is already linked to; the server checks again when saving.
            conflict = CarStopMarkerRegistry.findConflict(new CarStopMarkerRegistry.Marker(dimension, x, y, z, rule, marker.platformId, marker.fraction, marker.fromX, marker.fromY, marker.fromZ, style, routeTypes, carLength));
        }
        valid = rule != null && conflict == null;
        status = rule == null ? error[0] : conflict != null ? conflict : describeRule(rule);
        if (saveButton != null) {
            saveButton.active = valid;
        }
    }

    private String describeRule(CarStopMarkerRegistry.Rule rule) {
        switch (rule.kind) {
            case ALL:
                return style.isDutch() ? "Blank board" : style == CarStopMarkerRegistry.Style.FR ? "Board TT" : style == CarStopMarkerRegistry.Style.DE ? "H without a plate" : "Marker S";
            case TGV:
                return rule.min == 1 ? "Single TGVs stop here" : "TGVs of " + rule.min + " coupled sets stop here";
            case LENGTH:
                return "Trains up to " + rule.min + " m stop here, if they reach no other fitting board first";
            default:
                final String cars;
                if (style == CarStopMarkerRegistry.Style.FR) {
                    cars = String.join(" or ", rule.getParts()) + " cars";
                } else {
                    cars = rule.min == rule.max ? rule.min + (rule.min == 1 ? " car" : " cars") : rule.min + " to " + rule.max + " cars";
                }
                if (style.isDutch() && carLength > 0) {
                    return "Trains as long as " + cars + " of " + formatLength(carLength) + " blocks stop here";
                }
                if (style.isDutch()) {
                    return "Trains of " + cars + " stop here (and shorter ones with no board of their own)";
                }
                return "Trains of " + cars + " stop here";
        }
    }

    private String modeLabel(int mode) {
        switch (mode) {
            case MODE_RANGE:
                return "Range";
            case MODE_LIST:
                return "Cars";
            case MODE_TGV:
                return "TGV";
            case MODE_LENGTH:
                return "Length";
            case MODE_S:
                return style.isDutch() ? "All (blank)" : style == CarStopMarkerRegistry.Style.FR ? "TT" : style == CarStopMarkerRegistry.Style.DE ? "No plate" : "S";
            default:
                return style.isDutch() ? "Number" : "Car count";
        }
    }

    private String fieldLabel() {
        switch (mode) {
            case MODE_COUNT:
                return "Cars";
            case MODE_RANGE:
                return "From          to   cars";
            case MODE_LIST:
                return "Car counts: 8, or 10/12 for a board for both";
            case MODE_TGV:
                return "Coupled sets (for trains with TGV in a car ID or the route name)";
            case MODE_LENGTH:
                return "Longest train that stops here (metres = blocks)";
            default:
                return "";
        }
    }

    private String everyTrainText() {
        switch (style) {
            case NL_INTERCITY:
            case NL_SPRINTER:
                return "Every train of its route types that no other marker matches (blank board).";
            case FR:
                return "TT (tete de train): every train no other board matches.";
            case DE:
                return "H without a plate: every train no other board matches.";
            default:
                return "Every train that no other marker of the platform matches.";
        }
    }

    private String title() {
        switch (style) {
            case NL_INTERCITY:
                return "Intercity car stop marker";
            case NL_SPRINTER:
                return "Sprinter car stop marker";
            case FR:
                return "French stopping board";
            case DE:
                return "German stop board (Ne 5)";
            default:
                return "Car stop marker";
        }
    }

    private static String shortStyle(CarStopMarkerRegistry.Style style) {
        switch (style) {
            case NL_INTERCITY:
                return " (IC)";
            case NL_SPRINTER:
                return " (Sprinter)";
            case FR:
                return " (FR)";
            case DE:
                return " (DE)";
            default:
                return "";
        }
    }

    private void send(String text) {
        final PacketByteBuf packet = PacketByteBufs.create();
        packet.writeBlockPos(new net.minecraft.util.math.BlockPos((int) x, (int) y, (int) z));
        packet.writeString(text);
        packet.writeVarInt(style.isDutch() ? routeTypes.size() : 0);
        if (style.isDutch()) {
            routeTypes.forEach(packet::writeString);
        }
        packet.writeDouble(style.isDutch() ? carLength : 0);
        MagicNetworkingCompat.sendToServer(MagicRailConstants.SET_CAR_STOP_MARKER_PACKET_ID, packet);
        onClose2();
    }

    private static String describePlatform(long platformId) {
        for (final MinecraftClientData data : new MinecraftClientData[]{MinecraftClientData.getDashboardInstance(), MinecraftClientData.getInstance()}) {
            final Platform platform = data == null ? null : data.platformIdMap.get(platformId);
            if (platform != null) {
                final String station = platform.getStationName();
                return "platform " + platform.getName() + (station == null || station.isEmpty() ? "" : " (" + station.replace('|', ' ') + ")");
            }
        }
        return "a platform";
    }

    /**
     * Width of the left column (all of the panel except for Dutch markers).
     */
    private int leftWidth(int innerWidth) {
        return style.isDutch() ? (innerWidth - MagicUiStyle.PADDING) / 2 : innerWidth;
    }

    private static String formatLength(double length) {
        return length == Math.rint(length) ? Long.toString((long) length) : Double.toString(length);
    }

    private int[] panel() {
        return MagicUiStyle.centeredPanel(width, height, style.isDutch() ? MAX_DUTCH_PANEL_WIDTH : MAX_PANEL_WIDTH, PANEL_HEIGHT);
    }
}
