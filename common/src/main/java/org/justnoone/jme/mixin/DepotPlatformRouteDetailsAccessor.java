package org.justnoone.jme.mixin;

import org.mtr.core.data.Platform;
import org.mtr.core.data.Route;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * A stop of a depot's main route: the platform, its route and its index in that route.
 */
@Mixin(targets = "org.mtr.core.data.Depot$PlatformRouteDetails", remap = false)
public interface DepotPlatformRouteDetailsAccessor {

    @Accessor("platform")
    Platform jme$getPlatform();

    @Accessor("route")
    Route jme$getRoute();

    @Accessor("platformIndex")
    int jme$getPlatformIndex();
}
