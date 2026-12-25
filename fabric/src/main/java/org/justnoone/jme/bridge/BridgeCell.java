/*
 * MAGIC Bridge Creator. Licence notices: THIRD_PARTY_NOTICES (in the jar).
 */
package org.justnoone.jme.bridge;

import com.google.common.collect.ImmutableMap;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.state.property.Property;
import net.minecraft.util.Identifier;
import org.justnoone.jme.compat.McCompat;

import javax.annotation.Nullable;
import java.util.Map;

/**
 * One cell of a section: a block, a mix of blocks, or nothing (what is there stays).
 */
public final class BridgeCell {

    public static final BridgeCell EMPTY = new BridgeCell(null, true, -1);

    @Nullable
    public final BlockState state;
    /**
     * Whether the block also replaces other blocks, or only air.
     */
    public final boolean replaces;
    /**
     * Index of a {@link BridgeMix}, or -1.
     */
    public final int mix;

    private BridgeCell(@Nullable BlockState state, boolean replaces, int mix) {
        this.state = state;
        this.replaces = replaces;
        this.mix = mix;
    }

    public static BridgeCell of(@Nullable BlockState state, boolean replaces) {
        return state == null && replaces ? EMPTY : new BridgeCell(state, replaces, -1);
    }

    public static BridgeCell ofMix(int mix, boolean replaces) {
        return mix < 0 ? EMPTY : new BridgeCell(null, replaces, mix);
    }

    public boolean isEmpty() {
        return state == null && mix < 0;
    }

    static String blockName(BlockState state) {
        return McCompat.getBlockId(state.getBlock()).toString();
    }

    /**
     * The block state's properties: {@code facing=north,half=top}.
     */
    static String properties(BlockState state) {
        final ImmutableMap<Property<?>, Comparable<?>> entries = state.getEntries();
        final StringBuilder text = new StringBuilder();
        for (final Map.Entry<Property<?>, Comparable<?>> entry : entries.entrySet()) {
            if (text.length() > 0) {
                text.append(',');
            }
            text.append(entry.getKey().getName()).append('=').append(valueName(entry.getKey(), entry.getValue()));
        }
        return text.toString();
    }

    @SuppressWarnings("unchecked")
    public static <T extends Comparable<T>> String valueName(Property<T> property, Comparable<?> value) {
        return property.name((T) value);
    }

    /**
     * @return null if this game does not have the block
     */
    @Nullable
    static BlockState parse(String name, String properties) {
        final Identifier id = Identifier.tryParse(name);
        if (id == null || name.isEmpty()) {
            return null;
        }
        final Block block = McCompat.getBlock(id);
        if (!McCompat.getBlockId(block).equals(id)) {
            // The registry gives air for a block it does not know.
            return null;
        }
        BlockState state = block.getDefaultState();
        for (final String pair : properties.split(",")) {
            final int equals = pair.indexOf('=');
            final Property<?> property = equals > 0 ? block.getStateManager().getProperty(pair.substring(0, equals)) : null;
            if (property != null) {
                state = with(state, property, pair.substring(equals + 1));
            }
        }
        return state;
    }

    private static <T extends Comparable<T>> BlockState with(BlockState state, Property<T> property, String value) {
        return property.parse(value).map(parsed -> state.with(property, parsed)).orElse(state);
    }
}
