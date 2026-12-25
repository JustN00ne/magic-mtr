package org.justnoone.jme.block;

/**
 * A Dutch level crossing light: a striped post with two lamps to each side, for the left of the road or a path. It works exactly like the other level
 * crossings ({@link BlockCrossingLights}).
 */
public class BlockDutchCrossingLight extends BlockCrossingLights {

    @Override
    protected int getDefaultBell() {
        return CrossingSignal.BELL_NONE;
    }

    @Override
    protected String getObjectName() {
        return "Dutch crossing light";
    }

    @Override
    protected double getModelHeight() {
        return 4.4;
    }
}
