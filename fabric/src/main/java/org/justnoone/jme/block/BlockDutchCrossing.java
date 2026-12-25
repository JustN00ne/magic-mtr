package org.justnoone.jme.block;

import org.mtr.mapping.holder.BlockState;
import org.mtr.mapping.holder.ItemPlacementContext;
import org.mtr.mapping.holder.Property;
import org.mtr.mapping.tool.HolderBase;

import java.util.List;

/**
 * The Dutch level crossing (AHOB): lights, crosses and a barrier on one post. It is a level crossing
 * ({@link BlockCrossingLights}) whose own barriers go down when the crossing's timeline closes the gates.
 */
public class BlockDutchCrossing extends BlockCrossingLights {

    /**
     * Which barriers it has, as seen from the road in front of it, chosen in the crossing's screen. A Dutch crossing
     * stands to the right of the road with one barrier over the right half of it, which is to its left; a second one on
     * the same post closes a foot or cycle path beside the road.
     */
    public static final int BARRIERS_LEFT = 0;
    public static final int BARRIERS_RIGHT = 1;
    public static final int BARRIERS_BOTH = 2;
    public static final int BARRIERS_NONE = 3;

    private static final Property<Boolean> LOWERED_PROPERTY = Property.cast(BlockCrossingGate.LOWERED);

    public static boolean hasLeftBarrier(int barriers) {
        return barriers == BARRIERS_BOTH || barriers == BARRIERS_LEFT;
    }

    public static boolean hasRightBarrier(int barriers) {
        return barriers == BARRIERS_BOTH || barriers == BARRIERS_RIGHT;
    }

    @Override
    public BlockState getPlacementState2(ItemPlacementContext context) {
        // A boolean property defaults to its first value (true).
        return super.getPlacementState2(context).with(LOWERED_PROPERTY, false);
    }

    @Override
    public void addBlockProperties(List<HolderBase<?>> properties) {
        super.addBlockProperties(properties);
        properties.add(BlockCrossingGate.LOWERED);
    }

    @Override
    protected int getDefaultBell() {
        return CrossingSignal.BELL_DUTCH_ELECTRONIC;
    }

    @Override
    protected String getObjectName() {
        return "Dutch level crossing";
    }

    @Override
    protected double getModelHeight() {
        return 4.4;
    }
}
