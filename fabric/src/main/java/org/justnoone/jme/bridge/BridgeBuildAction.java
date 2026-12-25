/*
 * MAGIC Bridge Creator. Licence notices: THIRD_PARTY_NOTICES (in the jar).
 */
package org.justnoone.jme.bridge;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.HorizontalConnectingBlock;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.WallBlock;
import net.minecraft.block.enums.SlabType;
import net.minecraft.state.property.DirectionProperty;
import net.minecraft.state.property.Property;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import org.justnoone.jme.compat.McCompat;
import org.justnoone.jme.mixin.BridgeRailActionModuleAccessor;
import org.mtr.core.data.Rail;
import org.mtr.core.tool.Vector;
import org.mtr.mapping.holder.ServerPlayerEntity;
import org.mtr.mapping.holder.ServerWorld;
import org.mtr.mapping.holder.Text;
import org.mtr.mapping.mapper.TextHelper;
import org.mtr.mod.Init;
import org.mtr.mod.block.BlockNode;
import org.mtr.mod.data.RailAction;
import org.mtr.mod.data.RailActionType;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Builds one section along a rail, a little every tick, in MTR's own queue of rail actions (so MTR's list of them shows
 * it, and it can be cancelled there).
 * <p>
 * The section is set down at every place it repeats at. Between two that touch, more are put in where the rail turns or
 * climbs so much that blocks would only meet at their edges, and corners are filled in.
 */
public final class BridgeBuildAction extends RailAction {

    private static final int COLOR = 0xFF47FEC4;
    private static final long MILLIS_PER_TICK = 2;
    private static final double SHORTEST_SPAN = 0.05;
    /**
     * Places further apart than this do not touch: nothing is put between them.
     */
    private static final double TOUCHING = 1.5;
    /**
     * How much repetitions may be stretched: their layers must still touch.
     */
    private static final double MAX_STRETCH = 1.4;
    private static final int MAX_PILLAR = 384;
    private static final int PILLAR_BLOCKS_PER_STEP = 16;

    private final net.minecraft.server.world.ServerWorld world;
    private final UUID playerId;
    private final String playerName;
    private final BridgeSection section;
    private final List<BridgeMix> mixes;
    private final Rail rail;
    private final boolean reversed;
    private final double length;
    private final long seed = new Random().nextLong();
    private final Map<BlockPos, BlockState> placed = new HashMap<>();
    private final ArrayDeque<Span> spans = new ArrayDeque<>();
    private final double middleRow;
    /**
     * Where the section goes next.
     */
    private final ArrayDeque<Place> places = new ArrayDeque<>();
    @Nullable
    private Setting current;
    @Nullable
    private Setting previous;
    /**
     * Columns of the lowest row on their way down to the ground, and all there were (at y = 0).
     */
    private final ArrayDeque<Pillar> pillars = new ArrayDeque<>();
    private final Set<BlockPos> pillarsDone = new HashSet<>();
    private int spansDone;
    private int spansTotal;

    private BridgeBuildAction(ServerWorld serverWorld, ServerPlayerEntity player, Rail rail, BridgeSection section, List<BridgeMix> mixes, boolean reversed) {
        super(serverWorld, player, RailActionType.BRIDGE, rail, 0, 0, null);
        world = (net.minecraft.server.world.ServerWorld) serverWorld.data;
        playerId = player.getUuid();
        playerName = player.getName().getString();
        this.section = section;
        this.mixes = mixes;
        this.rail = rail;
        this.reversed = reversed;
        length = rail.railMath.getLength();
        middleRow = (section.getHeight() - 1) / 2.0 + 1;

        final List<Place> repeats = new ArrayList<>();
        final double period = section.gap + section.getThickness();
        final double stretch = section.fit ? stretch(length - section.start, period) : 1;
        // One more when stretched: the last repetition ends with the first layer, as every other one does.
        final double end = section.fit ? length + 0.001 : length;
        for (int i = 0; i == 0 || section.start + i * period * stretch < end; i++) {
            for (int slice = 0; slice < section.getThickness(); slice++) {
                final double exact = section.start + (i * period + (section.forwards ? slice : -slice)) * stretch;
                final double at = section.fit && Math.abs(exact - length) < 0.001 ? length : exact;
                if (at >= 0 && at <= length) {
                    repeats.add(new Place(at, slice));
                }
            }
        }
        repeats.sort(Comparator.comparingDouble(place -> place.distance));
        for (int i = 1; i < repeats.size(); i++) {
            spans.add(new Span(repeats.get(i - 1), repeats.get(i)));
        }
        if (repeats.size() == 1) {
            places.add(repeats.get(0));
        }
        spansTotal = Math.max(1, spans.size());
    }

    /**
     * How much to stretch repetitions so that a whole number of them fills the distance.
     */
    static double stretch(double distance, double period) {
        if (distance <= 0 || period <= 0) {
            return 1;
        }
        final int count = Math.max(1, (int) Math.round(distance / period));
        final double stretch = distance / (count * period);
        return stretch > MAX_STRETCH ? distance / ((count + 1) * period) : stretch;
    }

    /**
     * Queues the sections of a design for a rail.
     *
     * @param reversed whether distances count from the rail's second end
     */
    static void queue(ServerWorld serverWorld, ServerPlayerEntity player, Rail rail, BridgeDesign design, boolean reversed) {
        Init.getRailActionModule(serverWorld, module -> {
            final BridgeRailActionModuleAccessor accessor = (BridgeRailActionModuleAccessor) module;
            for (final BridgeSection section : design.sections) {
                if (!section.isBlank()) {
                    accessor.jme$getRailActions().add(new BridgeBuildAction(serverWorld, player, rail, section, design.mixes, reversed));
                }
            }
            accessor.jme$broadcastUpdate();
        });
    }

    @Override
    public boolean build() {
        final long startMillis = System.currentTimeMillis();
        // At least one row a tick. A large section takes many: it is never set down in one go.
        while (step()) {
            if (System.currentTimeMillis() - startMillis >= MILLIS_PER_TICK) {
                showProgress(Math.min(99, 100 * spansDone / spansTotal));
                return false;
            }
        }
        showProgress(100);
        return true;
    }

    /**
     * Builds one row, or decides what comes next.
     *
     * @return false when everything is built
     */
    private boolean step() {
        if (!pillars.isEmpty()) {
            if (pillars.peekFirst().build()) {
                pillars.removeFirst();
            }
            return true;
        }
        if (current != null) {
            current.nextRow();
            if (current.row == section.getHeight()) {
                previous = current;
                current = null;
            }
            return true;
        }
        if (!places.isEmpty()) {
            final Place place = places.pollFirst();
            // Most places end one span and start the next.
            if (previous == null || previous.place != place) {
                current = new Setting(place);
            }
            return true;
        }
        final Span span = spans.pollFirst();
        if (span == null) {
            return false;
        }
        spansDone++;
        places.addLast(span.from);
        if (span.to.distance - span.from.distance > SHORTEST_SPAN && needsMore(span)) {
            final Place middle = new Place((span.from.distance + span.to.distance) / 2, span.from.slice);
            spans.addFirst(new Span(middle, span.to));
            spans.addFirst(new Span(span.from, middle));
            spansTotal += 2;
        } else {
            places.addLast(span.to);
        }
        return true;
    }

    /**
     * A section being set down at a place, from the top row to the bottom one.
     */
    private final class Setting {

        private final Place place;
        private final Vector centre;
        private final double[] along;
        private final BlockPos[][] cells = new BlockPos[section.getHeight()][section.getWidth()];
        /**
         * The place before, if this one touches it.
         */
        private final BlockPos[][] before;
        /**
         * With {@link BridgeSection#ground}: the columns that have begun, and those that have reached the ground.
         */
        private final boolean[] begun = new boolean[section.getWidth()];
        private final boolean[] grounded = new boolean[section.getWidth()];
        private int row;

        private Setting(Place place) {
            this.place = place;
            centre = rail.railMath.getPosition(place.distance, reversed);
            along = direction(place.distance);
            before = previous != null && place.distance > previous.place.distance && centre.distanceTo(previous.centre) <= TOUCHING ? previous.cells : null;
        }

        private void nextRow() {
            final int columns = section.getWidth();
            final double sideX = along[1];
            final double sideZ = -along[0];
            BlockState besideState = null;
            for (int column = 0; column < columns; column++) {
                final BridgeCell cell = section.get(place.slice, row, column);
                final BlockState chosen = choose(cell, place, row, column);
                final double sideways = column - (columns - 1) / 2.0 + section.shift;
                final double x = centre.x + sideX * sideways;
                final double y = centre.y + middleRow - row;
                final double z = centre.z + sideZ * sideways;
                if (section.ground && begun[column] && !grounded[column] && row > section.getHeight() / 2 + 1) {
                    grounded[column] = isGround(new BlockPos((int) Math.floor(x), (int) Math.floor(y) - 1, (int) Math.floor(z)));
                }
                if (chosen == null || grounded[column] && !cell.replaces) {
                    besideState = null;
                    continue;
                }
                begun[column] = true;
                final Placement placement = fit(turn(chosen, along), x, y, z);
                final BlockPos now = placement.pos;
                cells[row][column] = now;
                put(now, placement.state, cell.replaces);
                final boolean lowest = section.ground && row == section.getHeight() - 1;
                if (lowest) {
                    startPillar(now, placement.state);
                }
                final BlockPos beside = column > 0 ? cells[row][column - 1] : null;
                if (beside != null && Math.abs(now.getX() - beside.getX()) == 1 && Math.abs(now.getZ() - beside.getZ()) == 1) {
                    fillCorner(beside, now, besideState, section.get(place.slice, row, column - 1).replaces, along, lowest);
                }
                besideState = placement.state;
                final BlockPos last = before == null ? null : before[row][column];
                if (last != null) {
                    final int dx = Math.abs(now.getX() - last.getX());
                    final int dy = Math.abs(now.getY() - last.getY());
                    final int dz = Math.abs(now.getZ() - last.getZ());
                    if (dx + dy + dz == 2 && dx <= 1 && dy <= 1 && dz <= 1) {
                        fillCorner(last, now, placement.state, cell.replaces, along, lowest);
                    }
                }
            }
            row++;
        }
    }

    /**
     * The cell's block. A mix gives the same block each time the same place is set down.
     */
    @Nullable
    private BlockState choose(BridgeCell cell, Place place, int row, int column) {
        if (cell.mix < 0) {
            return cell.state;
        }
        if (cell.mix >= mixes.size()) {
            return null;
        }
        final long cellSeed = seed ^ Double.doubleToLongBits(place.distance) * 31 ^ (row * 1009L + column) * 0x9E3779B97F4A7C15L ^ place.slice;
        return mixes.get(cell.mix).pick(new Random(cellSeed));
    }

    /**
     * Whether blocks of the two places would not touch.
     */
    private boolean needsMore(Span span) {
        final Vector from = rail.railMath.getPosition(span.from.distance, reversed);
        final Vector to = rail.railMath.getPosition(span.to.distance, reversed);
        final double apart = from.distanceTo(to);
        if (apart <= 0 || apart > TOUCHING) {
            return false;
        }
        if (Math.abs(Math.floor(to.y + middleRow) - Math.floor(from.y + middleRow)) > 1 || Math.abs(to.y - from.y) >= 0.5 && hasSlab(span.from.slice)) {
            return true;
        }
        final double[] fromAlong = direction(span.from.distance);
        final double[] toAlong = direction(span.to.distance);
        for (int column = 0; column < section.getWidth(); column++) {
            final double sideways = column - (section.getWidth() - 1) / 2.0 + section.shift;
            if (Math.abs(Math.floor(to.x + toAlong[1] * sideways) - Math.floor(from.x + fromAlong[1] * sideways)) > 1
                    || Math.abs(Math.floor(to.z - toAlong[0] * sideways) - Math.floor(from.z - fromAlong[0] * sideways)) > 1) {
                return true;
            }
        }
        return false;
    }

    private boolean hasSlab(int slice) {
        for (int row = 0; row < section.getHeight(); row++) {
            for (int column = 0; column < section.getWidth(); column++) {
                final BridgeCell cell = section.get(slice, row, column);
                if (cell.state != null && cell.state.getBlock() instanceof SlabBlock) {
                    return true;
                }
                if (cell.mix >= 0 && cell.mix < mixes.size() && mixes.get(cell.mix).entries.stream().anyMatch(entry -> entry.state != null && entry.state.getBlock() instanceof SlabBlock)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * The rail's horizontal direction {x, z}, taken over a few metres.
     */
    private double[] direction(double distance) {
        final double reach = Math.max(0.5, Math.min(2, section.gap + 1));
        final Vector before = rail.railMath.getPosition(Math.max(0, distance - reach), reversed);
        final Vector after = rail.railMath.getPosition(Math.min(length, distance + reach), reversed);
        final double x = after.x - before.x;
        final double z = after.z - before.z;
        final double size = Math.sqrt(x * x + z * z);
        return size > 1.0E-6 ? new double[]{x / size, z / size} : new double[]{0, 1};
    }

    /**
     * Turns a block of the drawing to the rail: in the drawing north is along the rail and east is to the right.
     */
    private static BlockState turn(BlockState state, double[] along) {
        BlockState turned = state;
        for (final Property<?> property : state.getProperties()) {
            if (property instanceof DirectionProperty) {
                final DirectionProperty directionProperty = (DirectionProperty) property;
                final Direction direction = state.get(directionProperty);
                if (direction.getAxis() != Direction.Axis.Y) {
                    final Direction newDirection = turn(direction, along);
                    if (directionProperty.getValues().contains(newDirection)) {
                        turned = turned.with(directionProperty, newDirection);
                    }
                }
            } else if (property.getType() == Direction.Axis.class) {
                @SuppressWarnings("unchecked") final Property<Direction.Axis> axisProperty = (Property<Direction.Axis>) property;
                final Direction.Axis axis = state.get(axisProperty);
                if (axis != Direction.Axis.Y) {
                    final Direction.Axis newAxis = turn(axis == Direction.Axis.X ? Direction.EAST : Direction.NORTH, along).getAxis();
                    if (axisProperty.getValues().contains(newAxis)) {
                        turned = turned.with(axisProperty, newAxis);
                    }
                }
            }
        }
        return turned;
    }

    private static Direction turn(Direction direction, double[] along) {
        final double x;
        final double z;
        switch (direction) {
            case EAST:
                x = along[1];
                z = -along[0];
                break;
            case WEST:
                x = -along[1];
                z = along[0];
                break;
            case SOUTH:
                x = -along[0];
                z = -along[1];
                break;
            default:
                x = along[0];
                z = along[1];
        }
        if (Math.abs(x) >= Math.abs(z)) {
            return x >= 0 ? Direction.EAST : Direction.WEST;
        }
        return z >= 0 ? Direction.SOUTH : Direction.NORTH;
    }

    /**
     * The block position for a point, with slabs following the rail in half blocks.
     */
    private static Placement fit(BlockState state, double x, double y, double z) {
        final BlockPos above = new BlockPos((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
        final BlockPos below = above.down();
        if (!(state.getBlock() instanceof SlabBlock)) {
            return new Placement(below, state);
        }
        final boolean upperHalf = y - Math.floor(y) >= 0.5;
        if (state.get(SlabBlock.TYPE) == SlabType.BOTTOM) {
            // Half a block lower than a top slab in the same cell.
            return new Placement(below, state.with(SlabBlock.TYPE, upperHalf ? SlabType.TOP : SlabType.BOTTOM));
        }
        return upperHalf ? new Placement(above, state.with(SlabBlock.TYPE, SlabType.BOTTOM)) : new Placement(below, state);
    }

    private void put(BlockPos pos, BlockState state, boolean replaces) {
        if (state.equals(placed.get(pos))) {
            return;
        }
        final BlockState existing = world.getBlockState(pos);
        // Nodes, and anything with contents or settings of its own, are never built over.
        if (world.getBlockEntity(pos) != null || existing.getBlock() instanceof BlockNode || !replaces && !placed.containsKey(pos) && !(section.ground ? !isGround(pos) : existing.isAir())) {
            return;
        }
        // Fences, panes and walls join the blocks that are already there; the others join them by themselves.
        world.setBlockState(pos, state.getBlock() instanceof HorizontalConnectingBlock || state.getBlock() instanceof WallBlock ? Block.postProcessState(state, world, pos) : state);
        placed.put(pos, state);
    }

    private void fillCorner(BlockPos from, BlockPos to, BlockState state, boolean replaces, double[] along, boolean lowest) {
        final int dx = Integer.compare(to.getX(), from.getX());
        final int dz = Integer.compare(to.getZ(), from.getZ());
        if (dx == 0 && dz == 0) {
            return;
        }
        final boolean alongX = dz == 0 || dx != 0 && Math.abs(along[0]) >= Math.abs(along[1]);
        final BlockPos corner = alongX ? from.add(dx, 0, 0) : from.add(0, 0, dz);
        if (!placed.containsKey(corner)) {
            put(corner, state, replaces);
        }
        if (lowest) {
            startPillar(corner, state);
        }
    }

    /**
     * Whether a pillar stands on the block: not on air, water, plants or trees, nor on what this section built itself.
     */
    private boolean isGround(BlockPos pos) {
        final BlockState state = world.getBlockState(pos);
        return !state.isAir() && !placed.containsKey(pos) && !McCompat.isTree(state) && !state.getCollisionShape(world, pos).isEmpty();
    }

    private void startPillar(BlockPos top, BlockState state) {
        if (pillarsDone.add(new BlockPos(top.getX(), 0, top.getZ()))) {
            pillars.addLast(new Pillar(top.down(), state));
        }
    }

    /**
     * A block of the lowest row repeated down to the ground. Where there is no ground, nothing is built.
     */
    private final class Pillar {
        private final BlockPos top;
        private final BlockState state;
        private int depth = -1;
        private int done;

        private Pillar(BlockPos top, BlockState state) {
            this.top = top;
            this.state = state;
        }

        /**
         * @return whether it is finished
         */
        private boolean build() {
            if (depth < 0) {
                depth = 0;
                final int bottom = Math.max(McCompat.getBottomY(world), top.getY() - MAX_PILLAR);
                while (!isGround(top.down(depth))) {
                    depth++;
                    if (top.getY() - depth < bottom) {
                        return true;
                    }
                }
            }
            for (int i = 0; i < PILLAR_BLOCKS_PER_STEP && done < depth; i++) {
                put(top.down(done++), state, false);
            }
            return done >= depth;
        }
    }

    private void showProgress(int percentage) {
        final net.minecraft.entity.player.PlayerEntity player = world.getPlayerByUuid(playerId);
        if (player != null) {
            player.sendMessage(Text.cast(TextHelper.literal("MAGIC Bridge Creator: " + percentage + "%")).data, true);
        }
    }

    @Override
    public String getDescription() {
        return playerName + ": " + section.name + " (" + Math.round(length * 10) / 10.0 + " m)";
    }

    @Override
    public int getColor() {
        return COLOR;
    }

    private static final class Place {
        private final double distance;
        private final int slice;

        private Place(double distance, int slice) {
            this.distance = distance;
            this.slice = slice;
        }
    }

    private static final class Span {
        private final Place from;
        private final Place to;

        private Span(Place from, Place to) {
            this.from = from;
            this.to = to;
        }
    }

    private static final class Placement {
        private final BlockPos pos;
        private final BlockState state;

        private Placement(BlockPos pos, BlockState state) {
            this.pos = pos;
            this.state = state;
        }
    }
}
