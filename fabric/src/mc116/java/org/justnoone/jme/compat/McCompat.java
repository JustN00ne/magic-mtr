package org.justnoone.jme.compat;

import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.registry.Registry;
import net.minecraft.world.BlockView;

/**
 * Minecraft API calls that changed between the supported versions (this copy: 1.16.x).
 */
public final class McCompat {

    private McCompat() {
    }

    public static SoundEvent createSoundEvent(Identifier id) {
        return new SoundEvent(id);
    }

    public static void registerSoundEvent(Identifier id, SoundEvent sound) {
        Registry.register(Registry.SOUND_EVENT, id, sound);
    }

    public static <T extends Entity> EntityType<T> registerEntityType(Identifier id, EntityType<T> type) {
        return Registry.register(Registry.ENTITY_TYPE, id, type);
    }

    /**
     * Whether entities at this position are loaded and ticking.
     */
    public static boolean shouldTickEntity(ServerWorld world, BlockPos pos) {
        // 1.16 has no per-position check; entities tick in the chunks that tick.
        return world.getChunkManager().shouldTickChunk(new ChunkPos(pos));
    }

    public static NbtCompound getNbt(ItemStack stack) {
        return stack.getTag();
    }

    public static NbtCompound getOrCreateNbt(ItemStack stack) {
        return stack.getOrCreateTag();
    }

    public static int getMapColor(BlockState state, BlockView world, BlockPos pos) {
        return state.getTopMaterialColor(world, pos).color;
    }

    /** Leaves and logs. */
    public static boolean isTree(net.minecraft.block.BlockState state) {
        return state.isIn(net.minecraft.tag.BlockTags.LEAVES) || state.isIn(net.minecraft.tag.BlockTags.LOGS);
    }

    public static int getBottomY(ServerWorld world) {
        // 1.16 worlds always start at y = 0.
        return 0;
    }

    /** Chat text that opens {@code url} when clicked (underlined, aqua). */
    public static net.minecraft.text.Text link(String label, String url) {
        return new net.minecraft.text.LiteralText(label).styled(style -> style
                .withClickEvent(new net.minecraft.text.ClickEvent(net.minecraft.text.ClickEvent.Action.OPEN_URL, url))
                .withFormatting(net.minecraft.util.Formatting.AQUA, net.minecraft.util.Formatting.UNDERLINE));
    }

    /** Chat text that copies {@code value} to the clipboard when clicked (underlined, yellow), with a hover hint. */
    public static net.minecraft.text.Text copyable(String label, String value, String hover) {
        return new net.minecraft.text.LiteralText(label).styled(style -> style
                .withClickEvent(new net.minecraft.text.ClickEvent(net.minecraft.text.ClickEvent.Action.COPY_TO_CLIPBOARD, value))
                .withHoverEvent(new net.minecraft.text.HoverEvent(net.minecraft.text.HoverEvent.Action.SHOW_TEXT, new net.minecraft.text.LiteralText(hover)))
                .withFormatting(net.minecraft.util.Formatting.YELLOW, net.minecraft.util.Formatting.UNDERLINE));
    }

    /**
     * Sends a system message to everyone on the server, the way the server announces things (also written to the
     * server log), so mods that relay the server's chat (eg to Discord) see it.
     */
    public static void broadcastSystemMessage(net.minecraft.server.MinecraftServer server, net.minecraft.text.Text text) {
        server.getPlayerManager().broadcastChatMessage(text, net.minecraft.network.MessageType.SYSTEM, net.minecraft.util.Util.NIL_UUID);
    }

    /** Chat text that runs {@code command} when clicked (underlined, aqua), with a hover hint. */
    public static net.minecraft.text.Text commandLink(String label, String command, String hover) {
        return new net.minecraft.text.LiteralText(label).styled(style -> style
                .withClickEvent(new net.minecraft.text.ClickEvent(net.minecraft.text.ClickEvent.Action.RUN_COMMAND, command))
                .withHoverEvent(new net.minecraft.text.HoverEvent(net.minecraft.text.HoverEvent.Action.SHOW_TEXT, new net.minecraft.text.LiteralText(hover)))
                .withFormatting(net.minecraft.util.Formatting.AQUA, net.minecraft.util.Formatting.UNDERLINE));
    }

    public static Identifier getItemId(net.minecraft.item.Item item) {
        return net.minecraft.util.registry.Registry.ITEM.getId(item);
    }

    public static Identifier getBlockId(net.minecraft.block.Block block) {
        return net.minecraft.util.registry.Registry.BLOCK.getId(block);
    }

    /** The block with this id, or air. */
    public static net.minecraft.block.Block getBlock(Identifier id) {
        return net.minecraft.util.registry.Registry.BLOCK.get(id);
    }

    /** Every block there is, in the order they were registered. */
    public static Iterable<net.minecraft.block.Block> getBlocks() {
        return net.minecraft.util.registry.Registry.BLOCK;
    }
}
