package org.justnoone.jme.mixin;

import org.mtr.core.data.PathData;
import org.mtr.core.data.Siding;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * The siding's three path parts (the way out, the route, the way back) and its lap time, used to send a looping train
 * back to the depot ({@link org.justnoone.jme.rail.DepotRecall}).
 */
@Mixin(value = Siding.class, remap = false)
public interface SidingRecallAccessor {

    @Accessor("pathSidingToMainRoute")
    ObjectArrayList<PathData> jme$getPathSidingToMainRoute();

    @Accessor("pathMainRoute")
    ObjectArrayList<PathData> jme$getPathMainRoute();

    @Accessor("pathMainRouteToSiding")
    ObjectArrayList<PathData> jme$getPathMainRouteToSiding();

    @Accessor("defaultPathData")
    PathData jme$getDefaultPathData();

    @Accessor("timeOffsetForRepeating")
    double jme$getTimeOffsetForRepeating();
}
