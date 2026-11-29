package org.justnoone.jme.block;

import org.justnoone.jme.rail.CarStopMarkerRegistry;
import org.mtr.mapping.holder.BlockState;
import org.mtr.mapping.holder.BooleanProperty;
import org.mtr.mapping.holder.ItemPlacementContext;
import org.mtr.mapping.holder.Property;
import org.mtr.mapping.tool.HolderBase;

import java.util.List;

/**
 * The German Ne 5 stop board (Haltetafel): a white H on black. With a rule other than "every train" it has a white plate
 * under the board giving the longest train that stops there ({@code 130 m}) or a car count; the plate is part of the
 * model, shown by the {@link #PLATE} state, which the server sets when the rule is saved.
 */
public class BlockCarStopMarkerGerman extends BlockCarStopMarker {

    public static final BooleanProperty PLATE = BooleanProperty.of("plate");
    private static final Property<Boolean> PLATE_PROPERTY = Property.cast(PLATE);

    public BlockCarStopMarkerGerman() {
        super(CarStopMarkerRegistry.Style.DE);
    }

    @Override
    public BlockState getPlacementState2(ItemPlacementContext context) {
        return super.getPlacementState2(context).with(PLATE_PROPERTY, false);
    }

    @Override
    public void addBlockProperties(List<HolderBase<?>> properties) {
        super.addBlockProperties(properties);
        properties.add(PLATE);
    }

    /**
     * Shows or hides the plate of a German board at the position (does nothing for other blocks).
     */
    public static void setPlate(net.minecraft.world.World world, net.minecraft.util.math.BlockPos pos, boolean plate) {
        final net.minecraft.block.BlockState state = world.getBlockState(pos);
        final net.minecraft.state.property.BooleanProperty property = PLATE.data;
        if (state.contains(property) && state.get(property) != plate) {
            world.setBlockState(pos, state.with(property, plate), 3);
        }
    }
}
