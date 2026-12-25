package org.justnoone.jme.mixin;

import org.mtr.mod.data.RailType;
import org.mtr.mod.item.ItemRailModifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = ItemRailModifier.class, remap = false)
public interface UniversalRailModifierAccessor {

    @Accessor(value = "railType", remap = false)
    RailType jme$getRailType();

    @Accessor(value = "isOneWay", remap = false)
    boolean jme$isOneWay();
}
