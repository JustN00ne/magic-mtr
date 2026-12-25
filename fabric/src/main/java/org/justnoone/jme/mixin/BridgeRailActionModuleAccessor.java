package org.justnoone.jme.mixin;

import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.mod.data.RailAction;
import org.mtr.mod.data.RailActionModule;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * MTR's queue of things being built along rails, for the Bridge Creator.
 */
@Mixin(value = RailActionModule.class, remap = false)
public interface BridgeRailActionModuleAccessor {

    @Accessor(value = "railActions", remap = false)
    ObjectArrayList<RailAction> jme$getRailActions();

    @Invoker(value = "broadcastUpdate", remap = false)
    void jme$broadcastUpdate();
}
