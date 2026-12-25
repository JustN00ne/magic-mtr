package org.justnoone.jme.client.screen;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.PacketByteBuf;
import org.justnoone.jme.network.MagicNetworkingCompat;
import org.justnoone.jme.network.MagicRouteStateSync;
import org.justnoone.jme.rail.DepotRecallRegistry;
import org.justnoone.jme.rail.MagicRailConstants;
import org.mtr.core.data.Depot;
import org.mtr.mapping.holder.ClickableWidget;
import org.mtr.mapping.holder.Screen;
import org.mtr.mapping.holder.Text;
import org.mtr.mapping.mapper.ButtonWidgetExtension;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.mapper.ScreenExtension;
import org.mtr.mapping.mapper.TextFieldWidgetExtension;
import org.mtr.mapping.mapper.TextHelper;
import org.mtr.mapping.tool.TextCase;

/**
 * Edits the service hours of a "Repeat Indefinitely" depot ({@link DepotRecallRegistry}). Opened from MTR's depot
 * screen, next to "Repeat Indefinitely".
 */
public class DepotServiceHoursScreen extends ScreenExtension {

    private static final int PANEL_WIDTH = 340;
    private static final int PANEL_HEIGHT = 206;

    private final Screen parent;
    private final Depot depot;
    private final boolean hadEntry;
    private String periodsText;
    private int clock;

    private TextFieldWidgetExtension periodsField;
    private ButtonWidgetExtension saveButton;
    private ButtonWidgetExtension clockButton;

    private String cachedText;
    private DepotRecallRegistry.Settings cachedSettings;
    private String cachedStatus = "";

    public DepotServiceHoursScreen(ScreenExtension parent, Depot depot) {
        this.parent = new Screen(parent);
        this.depot = depot;
        final DepotRecallRegistry.Settings settings = DepotRecallRegistry.get(depot.getId());
        hadEntry = settings != null;
        periodsText = settings == null ? "06:00-23:00" : settings.format();
        clock = settings == null ? DepotRecallRegistry.Settings.CLOCK_DEPOT : settings.clock;
    }

    @Override
    protected void init2() {
        final int panelX = (width - PANEL_WIDTH) / 2;
        final int panelY = (height - PANEL_HEIGHT) / 2;

        periodsField = new TextFieldWidgetExtension(panelX + 12, panelY + 44, PANEL_WIDTH - 24, 20, 256, TextCase.DEFAULT, null, "06:30-10:00, 16:30-20:00");
        periodsField.setText2(periodsText);
        addChild(new ClickableWidget(periodsField));

        clockButton = new MagicButton(panelX + 12, panelY + 146, PANEL_WIDTH - 24, 20, TextHelper.literal(clockLabel()), button -> {
            clock = (clock + 1) % 3;
            clockButton.setMessage2(Text.cast(TextHelper.literal(clockLabel())));
        });
        addChild(new ClickableWidget(clockButton));

        final ButtonWidgetExtension removeButton = new MagicButton(panelX + 12, panelY + PANEL_HEIGHT - 26, 100, 20, TextHelper.literal("Loop all day"), button -> send(true));
        removeButton.active = hadEntry;
        addChild(new ClickableWidget(removeButton));

        final ButtonWidgetExtension cancelButton = new MagicButton(panelX + PANEL_WIDTH - 160, panelY + PANEL_HEIGHT - 26, 72, 20, TextHelper.literal("Cancel"), button -> onClose2());
        addChild(new ClickableWidget(cancelButton));

        saveButton = new MagicButton(panelX + PANEL_WIDTH - 84, panelY + PANEL_HEIGHT - 26, 72, 20, TextHelper.literal("Save"), button -> send(false));
        addChild(new ClickableWidget(saveButton));
    }

    @Override
    public void render(GraphicsHolder graphicsHolder, int mouseX, int mouseY, float delta) {
        renderBackground(graphicsHolder);
        final int panelX = (width - PANEL_WIDTH) / 2;
        final int panelY = (height - PANEL_HEIGHT) / 2;
        MagicUiStyle.drawPanel(graphicsHolder, panelX, panelY, PANEL_WIDTH, PANEL_HEIGHT, "Service Hours - " + depot.getName());

        periodsText = periodsField.getText2();
        updateStatus();
        saveButton.active = cachedSettings != null;

        final int light = GraphicsHolder.getDefaultLight();
        graphicsHolder.drawText(TextHelper.literal("Periods when trains loop (" + (usesRealTime() ? "real world time" : "Minecraft time") + ")"), panelX + 12, panelY + 32, MagicUiStyle.TEXT_MUTED, true, light);
        graphicsHolder.drawText(TextHelper.literal(cachedStatus), panelX + 12, panelY + 70, cachedSettings != null ? 0x55FF55 : 0xFF5555, true, light);
        graphicsHolder.drawText(TextHelper.literal("Outside these periods no train leaves the depot, and every"), panelX + 12, panelY + 88, MagicUiStyle.TEXT_MUTED, true, light);
        graphicsHolder.drawText(TextHelper.literal("train finishes its lap, then returns to its siding."), panelX + 12, panelY + 98, MagicUiStyle.TEXT_MUTED, true, light);
        graphicsHolder.drawText(TextHelper.literal("Example (peak hours only): 06:30-10:00, 16:30-20:00"), panelX + 12, panelY + 112, MagicUiStyle.TEXT_MUTED, true, light);
        if (!depot.getRepeatInfinitely()) {
            graphicsHolder.drawText(TextHelper.literal("Only used while \"Repeat Indefinitely\" is on."), panelX + 12, panelY + 130, MagicUiStyle.TEXT_WARNING, true, light);
        }

        super.render(graphicsHolder, mouseX, mouseY, delta);
    }

    @Override
    public void onClose2() {
        org.mtr.mapping.holder.MinecraftClient.getInstance().openScreen(parent);
    }

    private boolean usesRealTime() {
        return new DepotRecallRegistry.Settings(new int[0], new int[0], clock).usesRealTime(depot.getUseRealTime());
    }

    private String clockLabel() {
        final String depotClock = depot.getUseRealTime() ? "real time" : "Minecraft time";
        return "Clock: " + (clock == DepotRecallRegistry.Settings.CLOCK_MINECRAFT ? "Minecraft time" : clock == DepotRecallRegistry.Settings.CLOCK_REAL ? "real time" : "the depot's (" + depotClock + ")");
    }

    private void updateStatus() {
        if (periodsText.equals(cachedText)) {
            return;
        }
        cachedText = periodsText;
        final String[] error = new String[1];
        cachedSettings = DepotRecallRegistry.parse(periodsText, error);
        cachedStatus = cachedSettings == null ? error[0] : "Trains loop " + cachedSettings.format();
    }

    private void send(boolean remove) {
        final PacketByteBuf packet = PacketByteBufs.create();
        packet.writeLong(depot.getId());
        packet.writeBoolean(remove);
        MagicRouteStateSync.writeServiceHours(packet, remove || cachedSettings == null ? new DepotRecallRegistry.Settings(new int[0], new int[0]) : cachedSettings);
        packet.writeByte(clock);
        MagicNetworkingCompat.sendToServer(MagicRailConstants.SET_DEPOT_RECALL_PACKET_ID, packet);
        onClose2();
    }
}
