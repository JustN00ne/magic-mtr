package org.justnoone.jme.block;

import org.justnoone.jme.util.CrossingAngle;
import org.mtr.mapping.holder.BlockPos;
import org.mtr.mapping.holder.BlockState;
import org.mtr.mapping.holder.BlockView;
import org.mtr.mapping.holder.ItemPlacementContext;
import org.mtr.mapping.holder.Property;
import org.mtr.mapping.holder.ShapeContext;
import org.mtr.mapping.holder.VoxelShape;
import org.mtr.mapping.holder.VoxelShapes;
import org.mtr.mapping.mapper.BlockEntityExtension;
import org.mtr.mapping.mapper.BlockExtension;
import org.mtr.mapping.mapper.BlockHelper;
import org.mtr.mapping.mapper.BlockWithEntity;
import org.mtr.mapping.tool.HolderBase;

import java.util.List;

/**
 * Dutch street and station furniture from Szandor13's NL Deco pack: bus shelters, bus stop signs, timetable boards and
 * station signs. The front faces the player who places it, in 22.5° steps like the level crossings. Station signs show
 * the name of the MTR station they stand in, bus stop signs the bus and tram lines of the platform next to them (see
 * {@code RenderNlDeco}). Like MTR's eye candy, they are only models:
 * players walk through them, because most are far wider than their block and open in the middle.
 */
public class BlockNlDeco extends BlockExtension implements BlockWithEntity {

    // The same direction properties as the level crossing (see BlockCrossingLights#getFrontYaw).
    private static final Property<net.minecraft.util.math.Direction> FACING_PROPERTY = Property.cast(BlockCrossingLights.FACING);
    private static final Property<Boolean> DIAGONAL_PROPERTY = Property.cast(BlockCrossingLights.DIAGONAL);
    private static final Property<Integer> HALF_DIAGONAL_PROPERTY = Property.cast(BlockCrossingLights.HALF_DIAGONAL);

    public final Type type;

    public BlockNlDeco(Type type) {
        super(BlockHelper.createBlockSettings(true, true).nonOpaque());
        this.type = type;
    }

    @Override
    public BlockState getPlacementState2(ItemPlacementContext context) {
        final int step = CrossingAngle.stepFacing(context.getPlayerYaw());
        final net.minecraft.util.math.Direction front = net.minecraft.util.math.Direction.fromRotation(CrossingAngle.quarterTurns(step) * 90);
        return super.getPlacementState2(context).with(FACING_PROPERTY, front).with(DIAGONAL_PROPERTY, CrossingAngle.isDiagonal(step)).with(HALF_DIAGONAL_PROPERTY, CrossingAngle.halfDiagonal(step));
    }

    @Override
    public void addBlockProperties(List<HolderBase<?>> properties) {
        properties.add(BlockCrossingLights.FACING);
        properties.add(BlockCrossingLights.DIAGONAL);
        properties.add(BlockCrossingLights.HALF_DIAGONAL);
    }

    @Override
    public VoxelShape getCollisionShape2(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return VoxelShapes.empty();
    }

    @Override
    public BlockEntityExtension createBlockEntity(BlockPos pos, BlockState state) {
        return new BlockEntity(pos, state);
    }

    /**
     * Only there to draw the object.
     */
    public static class BlockEntity extends BlockEntityExtension {

        private static final long NAME_REFRESH_NANOS = 1_000_000_000L;

        private List<String> signLines = java.util.Collections.emptyList();
        private long signLinesNanos;
        private boolean signLinesRead;

        /**
         * Client only: the platform a bus stop sign stands next to (0 if there is none) and the name of its stop, looked
         * up again every second.
         */
        public long stopPlatformId;
        public long stopStationId;
        public String stopName = "";
        private long stopNanos;
        private boolean stopRead;

        public boolean isStopOutdated() {
            final long now = System.nanoTime();
            if (stopRead && now - stopNanos < NAME_REFRESH_NANOS) {
                return false;
            }
            stopRead = true;
            stopNanos = now;
            return true;
        }

        public BlockEntity(BlockPos pos, BlockState state) {
            super(ModBlocks.NL_DECO_BLOCK_ENTITY.get(), pos, state);
        }

        /**
         * Client only: the lines of the station sign, read again every second so the sign follows a renamed station.
         */
        public List<String> getSignLines(java.util.function.Supplier<List<String>> reader) {
            final long now = System.nanoTime();
            if (!signLinesRead || now - signLinesNanos >= NAME_REFRESH_NANOS) {
                signLinesRead = true;
                signLinesNanos = now;
                signLines = reader.get();
            }
            return signLines;
        }
    }

    /**
     * How a station sign is mounted: how high the middle of its board is in its block.
     */
    public enum Mount {
        /**
         * On its own two posts.
         */
        STANDING(2.78125F),
        /**
         * Placed right under a ceiling.
         */
        HANGING(2.78125F + 1 - 3.5625F),
        /**
         * Placed against a wall.
         */
        WALL(0.5F);

        public final float boardCentreY;

        Mount(float boardCentreY) {
            this.boardCentreY = boardCentreY;
        }
    }

    public enum Type {
        BUS_SHELTER("nl_bus_shelter"),
        BUS_SHELTER_UTRECHT("nl_bus_shelter_utrecht"),
        BUS_SHELTER_LARGE("nl_bus_shelter_large"),
        BUS_SHELTER_LARGE_AD("nl_bus_shelter_large_ad"),
        BUS_SHELTER_LARGE_RNET("nl_bus_shelter_large_rnet"),
        BUS_SIGN("nl_bus_sign", "nl_bus_sign", null, 0),
        BUS_SIGN_FRONT("nl_bus_sign_front", "nl_bus_sign", null, 0),
        BUS_SIGN_SIDE("nl_bus_sign_side", "nl_bus_sign", null, 0),
        SCHEDULE_SIGN("nl_schedule_sign"),
        SCHEDULE_SIGN_OVG("nl_schedule_sign_ovg", "nl_schedule_sign", "nl_schedule_sign_ovg", null, 0),
        STATION_SIGN_STANDING(Mount.STANDING, "", 0xFFFFFF),
        STATION_SIGN_HANGING(Mount.HANGING, "", 0xFFFFFF),
        STATION_SIGN_WALL(Mount.WALL, "", 0xFFFFFF),
        STATION_SIGN_STANDING_RNET(Mount.STANDING, "_rnet", 0xFFFFFF),
        STATION_SIGN_HANGING_RNET(Mount.HANGING, "_rnet", 0xFFFFFF),
        STATION_SIGN_WALL_RNET(Mount.WALL, "_rnet", 0xFFFFFF),
        // White is hard to read on the light grey boards.
        STATION_SIGN_STANDING_MRW(Mount.STANDING, "_mrw", 0x1A1A1A),
        STATION_SIGN_HANGING_MRW(Mount.HANGING, "_mrw", 0x1A1A1A),
        STATION_SIGN_WALL_MRW(Mount.WALL, "_mrw", 0x1A1A1A),
        STATION_SIGN_STANDING_OVG(Mount.STANDING, "_ovg", 0xFFFFFF),
        STATION_SIGN_HANGING_OVG(Mount.HANGING, "_ovg", 0xFFFFFF),
        STATION_SIGN_WALL_OVG(Mount.WALL, "_ovg", 0xFFFFFF);

        public final String id;
        /**
         * The model ({@code models/obj}) and texture ({@code textures/block}), made by {@code tools/convert_dutch.py}.
         */
        public final String model;
        public final String texture;
        /**
         * Null if this is not a station sign.
         */
        public final Mount mount;
        public final int textColor;

        /**
         * Whether this is a bus and tram stop sign, which shows the lines that stop next to it.
         */
        public boolean isStopSign() {
            return this == BUS_SIGN || this == BUS_SIGN_FRONT || this == BUS_SIGN_SIDE;
        }

        Type(String id) {
            this(id, id, id, null, 0);
        }

        Type(String id, String texture, Mount mount, int textColor) {
            this(id, id, texture, mount, textColor);
        }

        Type(Mount mount, String operator, int textColor) {
            // The blue NS signs have their own model, with the white square in the corner.
            this("nl_station_sign_" + mount.name().toLowerCase(java.util.Locale.ROOT) + operator,
                    "nl_station_sign_" + mount.name().toLowerCase(java.util.Locale.ROOT) + (operator.isEmpty() ? "_ns" : ""),
                    "nl_station_sign" + operator, mount, textColor);
        }

        Type(String id, String model, String texture, Mount mount, int textColor) {
            this.id = id;
            this.model = model;
            this.texture = texture;
            this.mount = mount;
            this.textColor = textColor;
        }
    }
}
