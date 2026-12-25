package org.justnoone.jme.passengers.nav;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.fluid.FluidState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockView;
import net.minecraft.world.Heightmap;
import net.minecraft.world.chunk.WorldChunk;
import org.justnoone.jme.block.BlockStationEntrance;
import org.justnoone.jme.passengers.config.CrowdConfig;

import java.util.ArrayList;
import java.util.List;

/**
 * The loaded chunks around a station, so its graph can be built away from the game's thread. It is taken on the client
 * thread and holds the chunks themselves, not a copy: a block changed meanwhile may be seen before or after the change.
 * Block entities are never given out, because looking one up can create it.
 */
public final class ChunkSnapshot implements BlockView {

    private final int minChunkX;
    private final int minChunkZ;
    private final int sizeX;
    private final int sizeZ;
    private final WorldChunk[] chunks;
    private final List<BlockPos> entranceSigns = new ArrayList<>();
    private final List<BlockPos> entranceMarkers = new ArrayList<>();
    private final List<long[]> missingChunks = new ArrayList<>();

    public ChunkSnapshot(ClientWorld world, NavGraph.Bounds bounds) {
        minChunkX = bounds.minX >> 4;
        minChunkZ = bounds.minZ >> 4;
        sizeX = (bounds.maxX >> 4) - minChunkX + 1;
        sizeZ = (bounds.maxZ >> 4) - minChunkZ + 1;
        chunks = new WorldChunk[sizeX * sizeZ];
        final List<String> signs = CrowdConfig.get().entranceBlocks;

        for (int i = 0; i < chunks.length; i++) {
            final int chunkX = minChunkX + i % sizeX;
            final int chunkZ = minChunkZ + i / sizeX;
            if (!world.isChunkLoaded(chunkX, chunkZ)) {
                missingChunks.add(new long[]{chunkX, chunkZ});
                continue;
            }
            final WorldChunk chunk = world.getChunk(chunkX, chunkZ);
            chunks[i] = chunk;
            for (final BlockPos pos : chunk.getBlockEntities().keySet()) {
                if (!bounds.contains(pos.getX(), pos.getY(), pos.getZ())) {
                    continue;
                }
                final net.minecraft.block.Block block = chunk.getBlockState(pos).getBlock();
                if (block instanceof BlockStationEntrance) {
                    entranceMarkers.add(pos.toImmutable());
                } else if (BlockRules.isEntranceSign(block, signs)) {
                    entranceSigns.add(pos.toImmutable());
                }
            }
        }
    }

    /** Blocks that name a station's entrance, such as MTR's station name above the street door. */
    public List<BlockPos> entranceSigns() {
        return entranceSigns;
    }

    /** Station Entrance blocks. */
    public List<BlockPos> entranceMarkers() {
        return entranceMarkers;
    }

    /** Whether Station Entrance blocks were placed or removed since {@code known} were read (in loaded chunks). */
    public static boolean entranceMarkersChanged(ClientWorld world, NavGraph.Bounds bounds, java.util.Collection<BlockPos> known) {
        int found = 0;
        for (int chunkX = bounds.minX >> 4; chunkX <= bounds.maxX >> 4; chunkX++) {
            for (int chunkZ = bounds.minZ >> 4; chunkZ <= bounds.maxZ >> 4; chunkZ++) {
                if (!world.isChunkLoaded(chunkX, chunkZ)) {
                    continue;
                }
                for (final net.minecraft.block.entity.BlockEntity blockEntity : world.getChunk(chunkX, chunkZ).getBlockEntities().values()) {
                    if (blockEntity instanceof BlockStationEntrance.BlockEntity && bounds.contains(blockEntity.getPos().getX(), blockEntity.getPos().getY(), blockEntity.getPos().getZ())) {
                        if (!known.contains(blockEntity.getPos())) {
                            return true;
                        }
                        found++;
                    }
                }
            }
        }
        int expected = 0;
        for (final BlockPos pos : known) {
            if (world.isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4)) {
                expected++;
            }
        }
        return found != expected;
    }

    /** Chunks of the area that were not loaded: {x, z}. */
    public List<long[]> missingChunks() {
        return missingChunks;
    }

    private WorldChunk chunkAt(int x, int z) {
        final int cx = (x >> 4) - minChunkX;
        final int cz = (z >> 4) - minChunkZ;
        return cx < 0 || cz < 0 || cx >= sizeX || cz >= sizeZ ? null : chunks[cz * sizeX + cx];
    }

    /** Whether nothing solid is above the feet of someone standing at this block. */
    public boolean openSky(int x, int y, int z) {
        final WorldChunk chunk = chunkAt(x, z);
        if (chunk == null) {
            return false;
        }
        int top = chunk.sampleHeightmap(Heightmap.Type.MOTION_BLOCKING, x & 15, z & 15);
        // The invisible Station Entrance block covers nobody.
        while (top > y && chunk.getBlockState(new BlockPos(x, top - 1, z)).getBlock() instanceof BlockStationEntrance) {
            top--;
        }
        return top <= y;
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        final WorldChunk chunk = chunkAt(pos.getX(), pos.getZ());
        return chunk == null ? Blocks.AIR.getDefaultState() : chunk.getBlockState(pos);
    }

    @Override
    public FluidState getFluidState(BlockPos pos) {
        return getBlockState(pos).getFluidState();
    }

    @Override
    public BlockEntity getBlockEntity(BlockPos pos) {
        return null;
    }

    // Part of BlockView only from Minecraft 1.17, so no @Override. The chunks check the real limits themselves.
    public int getHeight() {
        return 4064;
    }

    public int getBottomY() {
        return -2032;
    }
}
