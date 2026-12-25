package org.justnoone.jme.compat;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

/**
 * Minecraft API calls that changed between the supported versions (this copy: 1.19.3+).
 */
public final class McCompat {

    private McCompat() {
    }

    public static SoundEvent createSoundEvent(Identifier id) {
        return SoundEvent.of(id);
    }

    public static void registerSoundEvent(Identifier id, SoundEvent sound) {
        Registry.register(Registries.SOUND_EVENT, id, sound);
    }

    public static <T extends Entity> EntityType<T> registerEntityType(Identifier id, EntityType<T> type) {
        return Registry.register(Registries.ENTITY_TYPE, id, type);
    }

    /**
     * Whether entities at this position are loaded and ticking.
     */
    public static boolean shouldTickEntity(ServerWorld world, BlockPos pos) {
        return world.shouldTickEntity(pos);
    }

    public static NbtCompound getNbt(ItemStack stack) {
        return stack.getNbt();
    }

    public static NbtCompound getOrCreateNbt(ItemStack stack) {
        return stack.getOrCreateNbt();
    }

    public static int getMapColor(net.minecraft.block.BlockState state, net.minecraft.world.BlockView world, BlockPos pos) {
        return state.getMapColor(world, pos).color;
    }

    /** Leaves and logs. */
    public static boolean isTree(net.minecraft.block.BlockState state) {
        return state.isIn(net.minecraft.registry.tag.BlockTags.LEAVES) || state.isIn(net.minecraft.registry.tag.BlockTags.LOGS);
    }

    public static int getBottomY(ServerWorld world) {
        return world.getBottomY();
    }

    /** Chat text that opens {@code url} when clicked (underlined, aqua). */
    public static net.minecraft.text.Text link(String label, String url) {
        return net.minecraft.text.Text.literal(label).styled(style -> style
                .withClickEvent(new net.minecraft.text.ClickEvent(net.minecraft.text.ClickEvent.Action.OPEN_URL, url))
                .withFormatting(net.minecraft.util.Formatting.AQUA, net.minecraft.util.Formatting.UNDERLINE));
    }

    /** Chat text that copies {@code value} to the clipboard when clicked (underlined, yellow), with a hover hint. */
    public static net.minecraft.text.Text copyable(String label, String value, String hover) {
        return net.minecraft.text.Text.literal(label).styled(style -> style
                .withClickEvent(new net.minecraft.text.ClickEvent(net.minecraft.text.ClickEvent.Action.COPY_TO_CLIPBOARD, value))
                .withHoverEvent(new net.minecraft.text.HoverEvent(net.minecraft.text.HoverEvent.Action.SHOW_TEXT, net.minecraft.text.Text.literal(hover)))
                .withFormatting(net.minecraft.util.Formatting.YELLOW, net.minecraft.util.Formatting.UNDERLINE));
    }

    /**
     * Sends a system message to everyone on the server, the way the server announces things (also written to the
     * server log), so mods that relay the server's chat (eg to Discord) see it.
     */
    public static void broadcastSystemMessage(net.minecraft.server.MinecraftServer server, net.minecraft.text.Text text) {
        server.getPlayerManager().broadcast(text, false);
    }

    /** Chat text that runs {@code command} when clicked (underlined, aqua), with a hover hint. */
    public static net.minecraft.text.Text commandLink(String label, String command, String hover) {
        return net.minecraft.text.Text.literal(label).styled(style -> style
                .withClickEvent(new net.minecraft.text.ClickEvent(net.minecraft.text.ClickEvent.Action.RUN_COMMAND, command))
                .withHoverEvent(new net.minecraft.text.HoverEvent(net.minecraft.text.HoverEvent.Action.SHOW_TEXT, net.minecraft.text.Text.literal(hover)))
                .withFormatting(net.minecraft.util.Formatting.AQUA, net.minecraft.util.Formatting.UNDERLINE));
    }

    public static Identifier getItemId(net.minecraft.item.Item item) {
        return net.minecraft.registry.Registries.ITEM.getId(item);
    }

    public static Identifier getBlockId(net.minecraft.block.Block block) {
        return net.minecraft.registry.Registries.BLOCK.getId(block);
    }

    /** The block with this id, or air. */
    public static net.minecraft.block.Block getBlock(Identifier id) {
        return net.minecraft.registry.Registries.BLOCK.get(id);
    }

    /** Every block there is, in the order they were registered. */
    public static Iterable<net.minecraft.block.Block> getBlocks() {
        return net.minecraft.registry.Registries.BLOCK;
    }
}
