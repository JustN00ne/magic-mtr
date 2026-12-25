package org.justnoone.jme.mixin;

import org.mtr.libraries.it.unimi.dsi.fastutil.ints.IntAVLTreeSet;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.mod.render.RenderSignalBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * What MTR's signals know about the rail node next to them ({@code RenderSignalBase.getAspectState}), for MAGIC's train
 * signals, which work the same way.
 */
@Mixin(value = RenderSignalBase.AspectState.class, remap = false)
public interface SignalAspectStateAccessor {

    @Accessor("occupiedColors")
    IntAVLTreeSet jme$getOccupiedColors();

    @Accessor("nodeBlocked")
    boolean jme$getNodeBlocked();

    @Accessor("railIds")
    ObjectArrayList<String> jme$getRailIds();
}
