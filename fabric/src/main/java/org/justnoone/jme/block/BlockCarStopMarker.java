package org.justnoone.jme.block;

import org.justnoone.jme.network.MagicRouteStateSync;
import org.justnoone.jme.rail.CarStopMarkerRegistry;
import org.mtr.mapping.holder.BlockPos;
import org.mtr.mapping.holder.BlockState;
import org.mtr.mapping.holder.DirectionProperty;
import org.mtr.mapping.holder.ItemPlacementContext;
import org.mtr.mapping.holder.PlayerEntity;
import org.mtr.mapping.holder.Property;
import org.mtr.mapping.holder.World;
import org.mtr.mapping.mapper.BlockEntityExtension;
import org.mtr.mapping.mapper.BlockExtension;
import org.mtr.mapping.mapper.BlockHelper;
import org.mtr.mapping.mapper.BlockWithEntity;
import org.mtr.mapping.tool.HolderBase;
import org.mtr.mod.Init;

import java.util.List;

/**
 * A car stop marker: a board next to a platform saying where trains of a given length stop. Sneak + right-click it with
 * MTR's brush to set its rule (a car count, a range of car counts or S); it then links itself to the closest MTR platform. One block per
 * {@link CarStopMarkerRegistry.Style}: the British board, and the Dutch Intercity and Sprinter diamonds. See
 * {@link CarStopMarkerRegistry}.
 */
public class BlockCarStopMarker extends BlockExtension implements BlockWithEntity {

    public static final DirectionProperty FACING = new DirectionProperty(net.minecraft.state.property.DirectionProperty.of("facing", net.minecraft.util.math.Direction.NORTH, net.minecraft.util.math.Direction.EAST, net.minecraft.util.math.Direction.SOUTH, net.minecraft.util.math.Direction.WEST));
    // Vanilla enum: BlockState#with hands the value to Minecraft unwrapped (see BlockAxleCounter).
    private static final Property<net.minecraft.util.math.Direction> FACING_PROPERTY = Property.cast(FACING);

    public final CarStopMarkerRegistry.Style style;

    public BlockCarStopMarker(CarStopMarkerRegistry.Style style) {
        super(BlockHelper.createBlockSettings(true, true).nonOpaque());
        this.style = style;
    }

    @Override
    public BlockState getPlacementState2(ItemPlacementContext context) {
        // The board faces the player who places it.
        final net.minecraft.util.math.Direction front = net.minecraft.util.math.Direction.fromRotation(context.getPlayerYaw() + 180);
        return super.getPlacementState2(context).with(FACING_PROPERTY, front);
    }

    @Override
    public void addBlockProperties(List<HolderBase<?>> properties) {
        properties.add(FACING);
    }

    @Override
    public void onBreak2(World world, BlockPos pos, BlockState state, PlayerEntity player) {
        super.onBreak2(world, pos, state, player);
        if (!world.isClient()) {
            CarStopMarkerRegistry.remove(Init.getWorldId(world), pos.getX(), pos.getY(), pos.getZ());
            MagicRouteStateSync.broadcast(((net.minecraft.server.world.ServerWorld) world.data).getServer());
        }
    }

    @Override
    public BlockEntityExtension createBlockEntity(BlockPos pos, BlockState state) {
        return new BlockEntity(pos, state);
    }

    /**
     * Only there to draw the board's rule; the rule itself is in {@link CarStopMarkerRegistry}.
     */
    public static class BlockEntity extends BlockEntityExtension {

        public BlockEntity(BlockPos pos, BlockState state) {
            super(ModBlocks.CAR_STOP_MARKER_BLOCK_ENTITY.get(), pos, state);
        }
    }
}
