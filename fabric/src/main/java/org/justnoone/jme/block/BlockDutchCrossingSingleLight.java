package org.justnoone.jme.block;

/**
 * A Dutch level crossing light with one flashing lamp to each side, for foot and cycle paths. It works like
 * {@link BlockDutchCrossingLight}.
 */
public class BlockDutchCrossingSingleLight extends BlockDutchCrossingLight {

    @Override
    protected String getObjectName() {
        return "Dutch crossing single light";
    }
}
