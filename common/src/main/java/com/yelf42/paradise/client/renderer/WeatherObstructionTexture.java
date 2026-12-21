package com.yelf42.paradise.client.renderer;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Collections;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;

import com.mojang.blaze3d.systems.RenderSystem;
import com.yelf42.paradise.blocks.DigitalSkyBlock;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Client-side 3D occupancy volume used by the projected-weather shader.
 *
 * The texture is a fixed-size, chunk-aligned ring buffer. Moving the camera
 * shifts the logical world origin while retaining the texture slots occupied
 * by chunks that remain in range. Only newly-entered or dirty chunks are
 * scanned and uploaded.
 */
public final class WeatherObstructionTexture {
    private static final int CHUNK_RADIUS = 7;
    private static final int CHUNK_DIAMETER = CHUNK_RADIUS * 2 + 1;
    private static final int WIDTH = CHUNK_DIAMETER * 16;

    private static final Map<Long, ChunkSnapshot> CHUNKS = new HashMap<>();
    private static final Set<Long> DIRTY_CHUNKS = ConcurrentHashMap.newKeySet();
    private static final Set<Long> INITIALIZED_EMPTY_CHUNKS = new HashSet<>();
    private static final Set<BlockPos> SKY_BLOCKS = new HashSet<>();
    private static final Set<BlockPos> SKY_BLOCKS_VIEW = Collections.unmodifiableSet(SKY_BLOCKS);

    private static ClientLevel cachedLevel;
    private static int originChunkX;
    private static int originChunkZ;
    private static int ringOffsetX;
    private static int ringOffsetZ;
    private static int minY;
    private static int height;
    private static int textureId;
    private static ByteBuffer chunkUploadBuffer;

    private WeatherObstructionTexture() {}

    public static void markChunkDirty(long chunkKey) {
        DIRTY_CHUNKS.add(chunkKey);
    }

    public static void bind(ClientLevel level, double cameraX, double cameraZ) {
        RenderSystem.assertOnRenderThreadOrInit();

        int centerChunkX = Mth.floor(cameraX) >> 4;
        int centerChunkZ = Mth.floor(cameraZ) >> 4;
        int nextOriginChunkX = centerChunkX - CHUNK_RADIUS;
        int nextOriginChunkZ = centerChunkZ - CHUNK_RADIUS;
        int nextMinY = level.getMinBuildHeight();
        int nextHeight = level.getMaxBuildHeight() - nextMinY;

        boolean reset = level != cachedLevel || nextMinY != minY || nextHeight != height
                || textureId == 0 || height == 0;

        if (reset) {
            cachedLevel = level;
            originChunkX = nextOriginChunkX;
            originChunkZ = nextOriginChunkZ;
            ringOffsetX = 0;
            ringOffsetZ = 0;
            minY = nextMinY;
            height = nextHeight;
            CHUNKS.clear();
            DIRTY_CHUNKS.clear();
            INITIALIZED_EMPTY_CHUNKS.clear();
            SKY_BLOCKS.clear();
            allocateTexture();
        } else {
            int shiftX = nextOriginChunkX - originChunkX;
            int shiftZ = nextOriginChunkZ - originChunkZ;

            if (Math.abs(shiftX) >= CHUNK_DIAMETER || Math.abs(shiftZ) >= CHUNK_DIAMETER) {
                // The old and new windows do not overlap. Reinitialize once;
                // ordinary one/few-chunk movement never takes this path.
                originChunkX = nextOriginChunkX;
                originChunkZ = nextOriginChunkZ;
                ringOffsetX = 0;
                ringOffsetZ = 0;
                CHUNKS.clear();
                DIRTY_CHUNKS.clear();
                INITIALIZED_EMPTY_CHUNKS.clear();
                SKY_BLOCKS.clear();
                allocateTexture();
            } else if (shiftX != 0 || shiftZ != 0) {
                // Keep overlapping chunks in the same physical texture slots.
                ringOffsetX = Math.floorMod(ringOffsetX + shiftX, CHUNK_DIAMETER);
                ringOffsetZ = Math.floorMod(ringOffsetZ + shiftZ, CHUNK_DIAMETER);
                originChunkX = nextOriginChunkX;
                originChunkZ = nextOriginChunkZ;
                discardChunksOutsideWindow();
            }
        }

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        for (int chunkX = originChunkX; chunkX < originChunkX + CHUNK_DIAMETER; chunkX++) {
            for (int chunkZ = originChunkZ; chunkZ < originChunkZ + CHUNK_DIAMETER; chunkZ++) {
                long key = ChunkPos.asLong(chunkX, chunkZ);
                LevelChunk chunk = level.getChunkSource().getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
                ChunkSnapshot previous = CHUNKS.get(key);
                // Remove first: using || here would short-circuit and leave dirty
                // entries behind whenever the chunk is new or has been replaced.
                boolean explicitlyDirty = DIRTY_CHUNKS.remove(key);

                if (chunk == null) {
                    if (previous != null) {
                        CHUNKS.remove(key);
                        SKY_BLOCKS.removeAll(previous.skyBlocks);
                        INITIALIZED_EMPTY_CHUNKS.add(key);
                        uploadOpaqueChunk(chunkX, chunkZ);
                    } else if (INITIALIZED_EMPTY_CHUNKS.add(key) && !reset) {
                        // A newly-entered unloaded chunk must overwrite the
                        // previous occupant of this ring-buffer slot.
                        uploadOpaqueChunk(chunkX, chunkZ);
                    }
                    continue;
                }

                INITIALIZED_EMPTY_CHUNKS.remove(key);
                boolean needsScan = previous == null || previous.chunk != chunk || explicitlyDirty;
                if (!needsScan) continue;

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
                uploadChunk(chunkX, chunkZ, occupied);
            }
        }

        // Changes outside the active window cannot affect this texture. Prune
        // them every frame so world-wide server edits do not grow this set forever.
        DIRTY_CHUNKS.removeIf(key -> !isInWindow(ChunkPos.getX(key), ChunkPos.getZ(key)));

        // Sampler1 is assigned texture unit 1 by the shader JSON. Bind the
        // 3D target directly; RenderSystem's texture slots are 2D-only.
        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, textureId);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
    }

    private static void discardChunksOutsideWindow() {
        Iterator<Map.Entry<Long, ChunkSnapshot>> iterator = CHUNKS.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Long, ChunkSnapshot> entry = iterator.next();
            int chunkX = ChunkPos.getX(entry.getKey());
            int chunkZ = ChunkPos.getZ(entry.getKey());
            if (!isInWindow(chunkX, chunkZ)) {
                SKY_BLOCKS.removeAll(entry.getValue().skyBlocks);
                iterator.remove();
            }
        }

        DIRTY_CHUNKS.removeIf(key -> !isInWindow(ChunkPos.getX(key), ChunkPos.getZ(key)));
        INITIALIZED_EMPTY_CHUNKS.removeIf(key -> !isInWindow(ChunkPos.getX(key), ChunkPos.getZ(key)));
    }

    private static boolean isInWindow(int chunkX, int chunkZ) {
        return chunkX >= originChunkX && chunkX < originChunkX + CHUNK_DIAMETER
                && chunkZ >= originChunkZ && chunkZ < originChunkZ + CHUNK_DIAMETER;
    }

    private static void allocateTexture() {
        if (textureId == 0) textureId = GL11.glGenTextures();

        ByteBuffer opaque = BufferUtils.createByteBuffer(WIDTH * height * WIDTH);
        for (int i = 0; i < WIDTH * height * WIDTH; i++) opaque.put((byte) 0xFF);
        opaque.flip();

        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, textureId);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL12.GL_TEXTURE_WRAP_R, GL12.GL_CLAMP_TO_EDGE);
        GL12.glTexImage3D(GL12.GL_TEXTURE_3D, 0, GL30_R8, WIDTH, height, WIDTH, 0,
                GL11.GL_RED, GL11.GL_UNSIGNED_BYTE, opaque);
        chunkUploadBuffer = BufferUtils.createByteBuffer(16 * height * 16);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
    }

    private static void uploadChunk(int chunkX, int chunkZ, byte[] occupied) {
        chunkUploadBuffer.clear();
        chunkUploadBuffer.put(occupied).flip();
        uploadChunkBuffer(chunkX, chunkZ);
    }

    private static void uploadOpaqueChunk(int chunkX, int chunkZ) {
        chunkUploadBuffer.clear();
        for (int i = 0; i < 16 * height * 16; i++) chunkUploadBuffer.put((byte) 0xFF);
        chunkUploadBuffer.flip();
        uploadChunkBuffer(chunkX, chunkZ);
    }

    private static void uploadChunkBuffer(int chunkX, int chunkZ) {
        int textureX = Math.floorMod(chunkX - originChunkX + ringOffsetX, CHUNK_DIAMETER) * 16;
        int textureZ = Math.floorMod(chunkZ - originChunkZ + ringOffsetZ, CHUNK_DIAMETER) * 16;

        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, textureId);
        GL12.glTexSubImage3D(GL12.GL_TEXTURE_3D, 0, textureX, 0, textureZ,
                16, height, 16, GL11.GL_RED, GL11.GL_UNSIGNED_BYTE, chunkUploadBuffer);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
    }

    private static final int GL30_R8 = 0x8229;

    /** Digital Sky blocks discovered in the currently cached chunk window. */
    public static Set<BlockPos> skyBlocks() {
        return SKY_BLOCKS_VIEW;
    }

    public static float originX() { return originChunkX * 16.0F; }
    public static float originY() { return minY; }
    public static float originZ() { return originChunkZ * 16.0F; }
    public static float width() { return WIDTH; }
    public static float height() { return height; }
    public static int textureOffsetX() { return ringOffsetX * 16; }
    public static int textureOffsetZ() { return ringOffsetZ * 16; }

    public static void clear() {
        RenderSystem.assertOnRenderThreadOrInit();
        if (textureId != 0) {
            GL11.glDeleteTextures(textureId);
            textureId = 0;
        }
        cachedLevel = null;
        originChunkX = 0;
        originChunkZ = 0;
        ringOffsetX = 0;
        ringOffsetZ = 0;
        minY = 0;
        height = 0;
        chunkUploadBuffer = null;
        CHUNKS.clear();
        DIRTY_CHUNKS.clear();
        INITIALIZED_EMPTY_CHUNKS.clear();
        SKY_BLOCKS.clear();
    }

    private record ChunkSnapshot(LevelChunk chunk, byte[] occupied, Set<BlockPos> skyBlocks) {}
}
