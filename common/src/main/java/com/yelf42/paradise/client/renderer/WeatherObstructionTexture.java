package com.yelf42.paradise.client.renderer;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;

import com.mojang.blaze3d.systems.RenderSystem;
import com.yelf42.paradise.blocks.DigitalSkyBlock;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Client-side 3D occupancy volume used by the projected-weather shader.
 *
 * The volume is chunk-aligned and spans the full dimension height. Unloaded
 * chunks are conservatively marked occupied so weather never leaks through
 * terrain the client has not received.
 */
public final class WeatherObstructionTexture {
    private static final int CHUNK_RADIUS = 7;
    private static final int CHUNK_DIAMETER = CHUNK_RADIUS * 2 + 1;
    private static final int WIDTH = CHUNK_DIAMETER * 16;

    private static final Map<Long, ChunkSnapshot> CHUNKS = new HashMap<>();
    private static final Set<Long> DIRTY_CHUNKS = new HashSet<>();
    private static final Set<BlockPos> SKY_BLOCKS = new HashSet<>();

    private static ClientLevel cachedLevel;
    private static int originX;
    private static int originZ;
    private static int minY;
    private static int height;
    private static byte[] volume;
    private static int textureId;
    private static boolean dirty = true;

    private WeatherObstructionTexture() {}

    public static void markChunkDirty(long chunkKey) {
        DIRTY_CHUNKS.add(chunkKey);
    }

    public static void bind(ClientLevel level, double cameraX, double cameraZ) {
        RenderSystem.assertOnRenderThreadOrInit();

        int centerChunkX = Mth.floor(cameraX) >> 4;
        int centerChunkZ = Mth.floor(cameraZ) >> 4;
        int nextOriginX = (centerChunkX - CHUNK_RADIUS) << 4;
        int nextOriginZ = (centerChunkZ - CHUNK_RADIUS) << 4;
        int nextMinY = level.getMinBuildHeight();
        int nextHeight = level.getMaxBuildHeight() - nextMinY;

        boolean rebuild = level != cachedLevel
                || nextOriginX != originX
                || nextOriginZ != originZ
                || nextMinY != minY
                || nextHeight != height
                || volume == null;

        if (!rebuild && !dirty && DIRTY_CHUNKS.isEmpty()) {
            GL13.glActiveTexture(GL13.GL_TEXTURE1);
            GL11.glBindTexture(GL12.GL_TEXTURE_3D, textureId);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            return;
        }

        if (rebuild) {
            cachedLevel = level;
            originX = nextOriginX;
            originZ = nextOriginZ;
            minY = nextMinY;
            height = nextHeight;
            CHUNKS.clear();
            DIRTY_CHUNKS.clear();
            SKY_BLOCKS.clear();
            volume = new byte[WIDTH * height * WIDTH];
            dirty = true;
        }

        boolean changed = rebuild;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        for (int chunkX = centerChunkX - CHUNK_RADIUS; chunkX <= centerChunkX + CHUNK_RADIUS; chunkX++) {
            for (int chunkZ = centerChunkZ - CHUNK_RADIUS; chunkZ <= centerChunkZ + CHUNK_RADIUS; chunkZ++) {
                long key = net.minecraft.world.level.ChunkPos.asLong(chunkX, chunkZ);
                LevelChunk chunk = level.getChunkSource().getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);

                if (chunk == null) {
                    ChunkSnapshot removed = CHUNKS.remove(key);
                    if (removed != null) {
                        SKY_BLOCKS.removeAll(removed.skyBlocks);
                        changed = true;
                    }
                    DIRTY_CHUNKS.remove(key);
                    continue;
                }

                ChunkSnapshot previous = CHUNKS.get(key);
                boolean needsScan = previous == null
                        || previous.chunk != chunk
                        || DIRTY_CHUNKS.remove(key);

                if (needsScan) {
                    if (previous != null) {
                        SKY_BLOCKS.removeAll(previous.skyBlocks);
                    }

                    byte[] occupied = new byte[16 * height * 16];
                    Set<BlockPos> chunkSkyBlocks = new HashSet<>();

                    for (int localZ = 0; localZ < 16; localZ++) {
                        for (int localY = 0; localY < height; localY++) {
                            int worldY = minY + localY;

                            for (int localX = 0; localX < 16; localX++) {
                                cursor.set((chunkX << 4) + localX, worldY, (chunkZ << 4) + localZ);
                                var state = chunk.getBlockState(cursor);
                                if (state.getBlock() instanceof DigitalSkyBlock) {
                                    chunkSkyBlocks.add(cursor.immutable());
                                }
                                if (state.blocksMotion() || !state.getFluidState().isEmpty()) {
                                    occupied[localX + 16 * (localY + height * localZ)] = (byte) 0xFF;
                                }
                            }
                        }
                    }

                    ChunkSnapshot snapshot = new ChunkSnapshot(chunk, occupied, chunkSkyBlocks);
                    CHUNKS.put(key, snapshot);
                    SKY_BLOCKS.addAll(chunkSkyBlocks);
                    changed = true;
                }
            }
        }

        if (changed || dirty) {
            rebuildVolume(centerChunkX, centerChunkZ);
            upload();
            dirty = false;
        }

        // Sampler1 is assigned texture unit 1 by the shader JSON. Bind the
        // 3D target directly; RenderSystem's texture slots are 2D-only.
        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, textureId);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
    }

    private static void rebuildVolume(int centerChunkX, int centerChunkZ) {
        // Unknown/unloaded chunks remain opaque.
        java.util.Arrays.fill(volume, (byte) 0xFF);

        int firstChunkX = centerChunkX - CHUNK_RADIUS;
        int firstChunkZ = centerChunkZ - CHUNK_RADIUS;

        for (int chunkX = firstChunkX; chunkX < firstChunkX + CHUNK_DIAMETER; chunkX++) {
            for (int chunkZ = firstChunkZ; chunkZ < firstChunkZ + CHUNK_DIAMETER; chunkZ++) {
                long key = net.minecraft.world.level.ChunkPos.asLong(chunkX, chunkZ);
                ChunkSnapshot snapshot = CHUNKS.get(key);
                if (snapshot == null) continue;

                int destinationX = (chunkX - firstChunkX) * 16;
                int destinationZ = (chunkZ - firstChunkZ) * 16;

                for (int localZ = 0; localZ < 16; localZ++) {
                    for (int localY = 0; localY < height; localY++) {
                        int sourceIndex = 16 * (localY + height * localZ);
                        int destinationIndex = destinationX + WIDTH * (localY + height * (destinationZ + localZ));
                        System.arraycopy(snapshot.occupied, sourceIndex, volume, destinationIndex, 16);
                    }
                }
            }
        }
    }

    private static void upload() {
        if (textureId == 0) {
            textureId = GL11.glGenTextures();
        }

        ByteBuffer pixels = BufferUtils.createByteBuffer(volume.length);
        pixels.put(volume).flip();

        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, textureId);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL12.GL_TEXTURE_WRAP_R, GL12.GL_CLAMP_TO_EDGE);
        GL12.glTexImage3D(
                GL12.GL_TEXTURE_3D,
                0,
                GL30_R8,
                WIDTH,
                height,
                WIDTH,
                0,
                GL11.GL_RED,
                GL11.GL_UNSIGNED_BYTE,
                pixels
        );
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
    }

    private static final int GL30_R8 = 0x8229;

    /**
     * Digital Sky blocks discovered while building the current obstruction
     * volume. The returned set is a snapshot so callers cannot mutate the cache.
     */
    public static Set<BlockPos> skyBlocks() {
        return Set.copyOf(SKY_BLOCKS);
    }

    public static float originX() { return originX; }
    public static float originY() { return minY; }
    public static float originZ() { return originZ; }
    public static float width() { return WIDTH; }
    public static float height() { return height; }

    public static void clear() {
        RenderSystem.assertOnRenderThreadOrInit();
        if (textureId != 0) {
            GL11.glDeleteTextures(textureId);
            textureId = 0;
        }
        cachedLevel = null;
        CHUNKS.clear();
        DIRTY_CHUNKS.clear();
        SKY_BLOCKS.clear();
        volume = null;
        dirty = true;
    }

    private record ChunkSnapshot(LevelChunk chunk, byte[] occupied, Set<BlockPos> skyBlocks) {}
}
