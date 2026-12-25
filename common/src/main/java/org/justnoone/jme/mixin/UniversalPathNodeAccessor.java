package org.justnoone.jme.mixin;

import org.mtr.core.data.Position;
import org.mtr.core.tool.Angle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "org.mtr.core.path.SidingPathFinder$PositionAndAngle", remap = false)
public interface UniversalPathNodeAccessor {

    @Accessor(value = "position", remap = false)
    Position jme$getPosition();

    @Accessor(value = "angle", remap = false)
    Angle jme$getAngle();
}
