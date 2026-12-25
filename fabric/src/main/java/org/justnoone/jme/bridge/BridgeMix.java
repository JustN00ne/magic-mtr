/*
 * MAGIC Bridge Creator. Licence notices: THIRD_PARTY_NOTICES (in the jar).
 */
package org.justnoone.jme.bridge;

import net.minecraft.block.BlockState;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Blocks to choose from at random, each with a weight.
 */
public final class BridgeMix {

    public String name;
    public final List<Entry> entries = new ArrayList<>();

    public BridgeMix(String name) {
        this.name = name;
    }

    public BridgeMix copy() {
        final BridgeMix copy = new BridgeMix(name);
        entries.forEach(entry -> copy.entries.add(new Entry(entry.state, entry.weight)));
        return copy;
    }

    @Nullable
    public BlockState pick(Random random) {
        long total = 0;
        for (final Entry entry : entries) {
            total += entry.state == null ? 0 : entry.weight;
        }
        if (total <= 0) {
            return null;
        }
        long left = (long) (random.nextDouble() * total);
        for (final Entry entry : entries) {
            if (entry.state != null && entry.weight > 0) {
                left -= entry.weight;
                if (left < 0) {
                    return entry.state;
                }
            }
        }
        return null;
    }

    /**
     * The block that stands for the mix in the editor: the most common one.
     */
    @Nullable
    public BlockState mainState() {
        Entry best = null;
        for (final Entry entry : entries) {
            if (entry.state != null && (best == null || entry.weight > best.weight)) {
                best = entry;
            }
        }
        return best == null ? null : best.state;
    }

    public static final class Entry {
        /**
         * Null for a block this game does not have.
         */
        @Nullable
        public BlockState state;
        public int weight;

        public Entry(@Nullable BlockState state, int weight) {
            this.state = state;
            this.weight = Math.max(0, Math.min(1_000_000, weight));
        }
    }
}
