package org.justnoone.jme.mixin;

import org.mtr.core.simulation.Simulator;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.UUID;

/** The vehicle each player is riding (player UUID to vehicle ID), kept by MTR Core. Read on the simulator thread only. */
@Mixin(value = Simulator.class, remap = false)
public interface SimulatorRidingAccessor {

    @Accessor("ridingVehicleIds")
    Object2LongOpenHashMap<UUID> jme$getRidingVehicleIds();
}
