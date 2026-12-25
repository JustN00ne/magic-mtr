/*
 * MAGIC Bridge Creator. Licence notices: THIRD_PARTY_NOTICES (in the jar).
 */
package org.justnoone.jme.bridge;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.block.BlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import org.justnoone.jme.Jme;
import org.justnoone.jme.compat.McCompat;
import org.justnoone.jme.network.MagicNetworkingCompat;
import org.mtr.mapping.holder.Identifier;
import org.mtr.mapping.holder.Text;
import org.mtr.mapping.mapper.TextHelper;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Saves the editor's design on the item. A design can be larger than a packet from a client may be, so it is sent
 * compressed and in parts.
 */
public final class BridgePackets {

    public static final Identifier PACKET_ID = new Identifier(Jme.MOD_ID, "bridge_creator");
    private static final int PART_SIZE = 28_000;
    private static final int MAX_PARTS = 40;
    private static final int MAX_JSON_BYTES = 12_000_000;
    /**
     * Blocks only operators can place.
     */
    private static final Set<String> OPERATOR_BLOCKS = new HashSet<>(Arrays.asList(
            "minecraft:command_block", "minecraft:chain_command_block", "minecraft:repeating_command_block", "minecraft:structure_block", "minecraft:jigsaw"));
    private static final Map<UUID, Upload> UPLOADS = new ConcurrentHashMap<>();

    private BridgePackets() {
    }

    public static void register() {
        MagicNetworkingCompat.registerServerReceiver(PACKET_ID, (server, player, buf) -> {
            final int id = buf.readInt();
            final boolean offHand = buf.readBoolean();
            final int part = buf.readVarInt();
            final int parts = buf.readVarInt();
            final byte[] bytes = buf.readByteArray(PART_SIZE);
            MagicNetworkingCompat.executeOnServer(server, () -> receive(player, id, offHand, part, parts, bytes));
        });
    }

    /**
     * @return false if the design is too big to be saved on an item
     */
    public static boolean send(BridgeDesign design, boolean offHand) {
        if (design.checkSize() < 0) {
            return false;
        }
        final ByteArrayOutputStream compressed = new ByteArrayOutputStream();
        try (final GZIPOutputStream out = new GZIPOutputStream(compressed)) {
            out.write(design.toJson().getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            return false;
        }
        final byte[] bytes = compressed.toByteArray();
        final int parts = (bytes.length + PART_SIZE - 1) / PART_SIZE;
        if (parts > MAX_PARTS) {
            return false;
        }
        final int id = new java.util.Random().nextInt();
        for (int part = 0; part < parts; part++) {
            final PacketByteBuf buf = PacketByteBufs.create();
            buf.writeInt(id);
            buf.writeBoolean(offHand);
            buf.writeVarInt(part);
            buf.writeVarInt(parts);
            buf.writeByteArray(Arrays.copyOfRange(bytes, part * PART_SIZE, Math.min(bytes.length, (part + 1) * PART_SIZE)));
            MagicNetworkingCompat.sendToServer(PACKET_ID, buf);
        }
        return true;
    }

    private static void receive(ServerPlayerEntity player, int id, boolean offHand, int part, int parts, byte[] bytes) {
        final UUID playerId = player.getUuid();
        if (parts < 1 || parts > MAX_PARTS || part < 0 || part >= parts) {
            UPLOADS.remove(playerId);
            return;
        }
        Upload upload = UPLOADS.get(playerId);
        if (part == 0) {
            upload = new Upload(id);
            UPLOADS.put(playerId, upload);
        }
        // Parts arrive in the order they were sent.
        if (upload == null || upload.id != id || upload.nextPart != part) {
            UPLOADS.remove(playerId);
            return;
        }
        upload.nextPart++;
        upload.bytes.write(bytes, 0, bytes.length);
        if (upload.nextPart == parts) {
            UPLOADS.remove(playerId);
            save(player, offHand, upload.bytes.toByteArray());
        }
    }

    private static void save(ServerPlayerEntity player, boolean offHand, byte[] compressed) {
        final ItemStack stack = player.getStackInHand(offHand ? Hand.OFF_HAND : Hand.MAIN_HAND);
        if (!(stack.getItem() instanceof BridgeCreatorItem) || player.isSpectator()) {
            message(player, "The design was not saved: hold the MAGIC Bridge Creator");
            return;
        }
        final BridgeDesign design;
        try {
            design = BridgeDesign.fromJson(decompress(compressed));
        } catch (IOException | IllegalArgumentException e) {
            message(player, "The design was not saved: it could not be read");
            return;
        }
        if (design.checkSize() < 0) {
            message(player, "The design was not saved: it is too big");
            return;
        }
        if (!player.hasPermissionLevel(2) && hasOperatorBlocks(design)) {
            message(player, "The design was not saved: it has blocks only operators can place");
            return;
        }
        design.writeNbt(McCompat.getOrCreateNbt(stack));
        message(player, "Bridge design saved");
    }

    private static boolean hasOperatorBlocks(BridgeDesign design) {
        for (final BridgeSection section : design.sections) {
            if (section.blockNames().stream().anyMatch(OPERATOR_BLOCKS::contains)) {
                return true;
            }
        }
        return design.mixes.stream().flatMap(mix -> mix.entries.stream()).map(entry -> entry.state).anyMatch(BridgePackets::isOperatorBlock);
    }

    private static boolean isOperatorBlock(BlockState state) {
        return state != null && OPERATOR_BLOCKS.contains(BridgeCell.blockName(state));
    }

    private static String decompress(byte[] compressed) throws IOException {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (final GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(compressed))) {
            final byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) >= 0) {
                out.write(buffer, 0, read);
                if (out.size() > MAX_JSON_BYTES) {
                    throw new IOException("Too big");
                }
            }
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    static void message(ServerPlayerEntity player, String text) {
        player.sendMessage(Text.cast(TextHelper.literal(text)).data, true);
    }

    private static final class Upload {
        private final int id;
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        private int nextPart;

        private Upload(int id) {
            this.id = id;
        }
    }
}
