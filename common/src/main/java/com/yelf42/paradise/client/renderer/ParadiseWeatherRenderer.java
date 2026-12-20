package com.yelf42.paradise.client.renderer;

import org.lwjgl.opengl.GL11;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.yelf42.paradise.dimensions.settings.Vec2f;
import com.yelf42.paradise.dimensions.settings.WeatherSettings;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import com.yelf42.paradise.client.renderer.ParadiseWeatherRenderer;

public final class ParadiseWeatherRenderer {

    private static final int RENDER_RADIUS = 10;
    private static final int HEIGHT_CACHE_MISS = Integer.MIN_VALUE;
    private static final double COLUMN_WIDTH = 1.0D;
    private static final double UV_SCALE = 0.2D;
    private static final double SIMPLE_CLIPPING_THRESHOLD = 0.25D;
    private static final double CLIP_SAMPLE_SPACING = 0.5D;
    private static final int CLIP_REFINEMENT_ITERATIONS = 8;

    private static final Long2IntOpenHashMap HEIGHT_CACHE = new Long2IntOpenHashMap(1024);
    private static final BlockPos.MutableBlockPos LIGHT_POS = new BlockPos.MutableBlockPos();

    static {
        HEIGHT_CACHE.defaultReturnValue(HEIGHT_CACHE_MISS);
    }

    public static void render(LightTexture lightTexture, ClientLevel level, float partialTick, double cameraX, double cameraY, double cameraZ, WeatherSettings settings) {
        render(lightTexture, level, partialTick, cameraX, cameraY, cameraZ, settings, false);
    }

    public static void render(LightTexture lightTexture, ClientLevel level, float partialTick, double cameraX, double cameraY, double cameraZ, WeatherSettings settings, boolean isProjection) {
        if (settings.type().getTexture() == null) return;

        Vec2f fallDirection = settings.fallDirection();
        Vec2f uvDrift = settings.uvDrift();

        double fallX = fallDirection.x();
        double fallZ = fallDirection.y();

        double uvDriftX = uvDrift.x();
        double uvDriftY = uvDrift.y();
        double fallSpeed = settings.fallSpeed();

        double verticalSpan = RENDER_RADIUS * 2.0D;
        double topY = cameraY + RENDER_RADIUS;

        int centerX = Mth.floor(cameraX + fallX * cameraY);
        int centerZ = Mth.floor(cameraZ + fallZ * cameraY);

        double time = (double) level.getGameTime() + (double) partialTick;

        double driftX = fallX * verticalSpan;
        double driftZ = fallZ * verticalSpan;

        double driftLength = Math.sqrt(driftX * driftX + driftZ * driftZ);

        boolean simpleClipping = driftLength <= SIMPLE_CLIPPING_THRESHOLD;
        int depthFn = GL11.GL_LEQUAL;
        if (isProjection) {
            depthFn = GL11.GL_GREATER;
        }

        HEIGHT_CACHE.clear();

        lightTexture.turnOnLightLayer();

        try {
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(depthFn);
            RenderSystem.enableBlend();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();

            RenderSystem.defaultBlendFunc();
            if (isProjection) {
                // Projecting the weather requires using premultiplied alpha
                RenderSystem.blendFuncSeparate(
                        GL11.GL_SRC_ALPHA,
                        GL11.GL_ONE_MINUS_SRC_ALPHA,
                        GL11.GL_ONE,
                        GL11.GL_ONE_MINUS_SRC_ALPHA
                );
            }

            RenderSystem.setShader(GameRenderer::getParticleShader);
            RenderSystem.setShaderTexture(0, settings.type().getTexture());
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

            BufferBuilder builder = null;

            for (int x = centerX - RENDER_RADIUS; x <= centerX + RENDER_RADIUS; x++) {
                for (int z = centerZ - RENDER_RADIUS; z <= centerZ + RENDER_RADIUS; z++) {

                    double columnX = x + 0.5D;
                    double columnZ = z + 0.5D;

                    double cameraColumnX = columnX - fallX * cameraY;
                    double cameraColumnZ = columnZ - fallZ * cameraY;

                    double relativeX = cameraColumnX - cameraX;
                    double relativeZ = cameraColumnZ - cameraZ;

                    double distance = Math.sqrt(relativeX * relativeX + relativeZ * relativeZ);

                    double distanceRatio = distance / RENDER_RADIUS;
                    double alpha = (1.0D - distanceRatio * distanceRatio) * 0.5D + 0.5D;

                    alpha = clamp(alpha);

                    int vertexAlpha = (int) Math.floor(alpha * 255.0D);

                    if (vertexAlpha <= 0) {
                        continue;
                    }

                    double widthX;
                    double widthZ;

                    if (distance > 0.001D) {
                        widthX = relativeZ / distance;
                        widthZ = -relativeX / distance;
                    } else {
                        widthX = 1.0D;
                        widthZ = 0.0D;
                    }

                    double topX = columnX - fallX * topY;
                    double topZ = columnZ - fallZ * topY;

                    double clipLeft;
                    double clipRight;

                    if (isProjection) {
                        clipLeft = 1.0D;
                        clipRight = 1.0D;
                    } else if (simpleClipping) {
                        int surfaceY = getSurfaceHeight(level, Mth.floor(cameraColumnX), Mth.floor(cameraColumnZ));

                        double clip = clamp((topY - surfaceY) / verticalSpan);

                        clipLeft = clip;
                        clipRight = clip;
                    } else {
                        double halfWidth = COLUMN_WIDTH * 0.5D;

                        double topLeftX = topX - widthX * halfWidth;
                        double topLeftZ = topZ - widthZ * halfWidth;

                        double topRightX = topX + widthX * halfWidth;
                        double topRightZ = topZ + widthZ * halfWidth;

                        clipLeft = getEdgeClipFraction(level, topLeftX, topLeftZ, topY, verticalSpan, driftX, driftZ);
                        clipRight = getEdgeClipFraction(level, topRightX, topRightZ, topY, verticalSpan, driftX, driftZ);
                    }

                    if (clipLeft <= 0.001D && clipRight <= 0.001D) {
                        continue;
                    }

                    int lightX = Mth.floor(cameraColumnX);
                    int lightZ = Mth.floor(cameraColumnZ);

                    int surfaceY = getSurfaceHeight(level, lightX, lightZ);

                    int lightY = Math.max(surfaceY, Mth.floor(cameraY));

                    LIGHT_POS.set(lightX, lightY, lightZ);

                    int packedLight = LevelRenderer.getLightColor(level, LIGHT_POS);

                    double uInitial = hash01(x, z, 0);
                    double uVelocity = signedHash(x, z, 1) * uvDriftX;

                    double vInitial = hash01(x, z, 2);
                    double vVelocity = signedHash(x, z, 3) * uvDriftY;

                    double scroll = fract(time * fallSpeed);
                    double uOffset = fract(uInitial + time * uVelocity);
                    double vOffset = fract(vInitial + scroll + time * vVelocity);

                    if (builder == null) {
                        builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
                    }

                    renderColumn(builder, cameraX, cameraY, cameraZ, topX, topZ, topY, verticalSpan, driftX, driftZ, widthX, widthZ, clipLeft, clipRight, uOffset, vOffset, vertexAlpha, packedLight);
                }
            }

            if (builder != null) {
                BufferUploader.drawWithShader(builder.buildOrThrow());
            }
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            lightTexture.turnOffLightLayer();
        }
    }

    public static boolean isWithinRenderDistance(Camera camera, BlockPos blockPos, double error) {
        if (camera == null) return true;

        Vec3 cameraPos = camera.getPosition();
        Vec3 blockCenter = Vec3.atCenterOf(blockPos);
        return Math.abs(blockCenter.x - cameraPos.x) <= RENDER_RADIUS + error
                && Math.abs(blockCenter.y - cameraPos.y) <= RENDER_RADIUS + error
                && Math.abs(blockCenter.z - cameraPos.z) <= RENDER_RADIUS + error;
    }

    // /**
    //  * Returns a stable key for the rain lattice column associated with a
    //  * Digital Sky source block and face.
    //  */
    // public static long getSkyBlockColumnKey(BlockPos source, WeatherSettings settings,
    //                                         net.minecraft.core.Direction face) {
    //     double fallX = settings.fallDirection().x();
    //     double fallZ = settings.fallDirection().y();

    //     int gridX = Mth.floor(source.getX() + fallX * source.getY() + 0.5D);
    //     int gridZ = Mth.floor(source.getZ() + fallZ * source.getY() + 0.5D);

    //     long positionKey = BlockPos.asLong(gridX, source.getY(), gridZ);
    //     long faceAndSettings = ((long) face.ordinal() << 32) ^ settings.hashCode();
    //     long key = positionKey ^ faceAndSettings;

    //     key = (key ^ (key >>> 30)) * 0xbf58476d1ce4e5b9L;
    //     key = (key ^ (key >>> 27)) * 0x94d049bb133111ebL;
    //     return key ^ (key >>> 31);
    // }

    // /**
    //  * Draws the part of an existing world-grid rain column below an exposed
    //  * Digital Sky underside.
    //  */
    // public static void renderSkyBlockContinuation(LightTexture lightTexture, ClientLevel level,
    //                                                float partialTick,
    //                                                double cameraX, double cameraY, double cameraZ,
    //                                                BlockPos source, WeatherSettings settings,
    //                                                net.minecraft.core.Direction face) {
    //     if (settings.type().getTexture() == null) return;

    //     double fallX = settings.fallDirection().x();
    //     double fallZ = settings.fallDirection().y();

    //     int gridX = Mth.floor(source.getX() + fallX * source.getY() + 0.5D);
    //     int gridZ = Mth.floor(source.getZ() + fallZ * source.getY() + 0.5D);

    //     double columnX = gridX + 0.5D + face.getStepX() * 0.5D;
    //     double columnZ = gridZ + 0.5D + face.getStepZ() * 0.5D;

    //     double sourceTopY = face == net.minecraft.core.Direction.DOWN
    //             ? source.getY() - 0.001D
    //             : source.getY() + 0.5D;

    //     double bottomY = cameraY - RENDER_RADIUS;
    //     double topY = Math.min(sourceTopY, cameraY + RENDER_RADIUS);
    //     if (topY <= bottomY + 0.05D) return;

    //     double verticalSpan = topY - bottomY;
    //     double topX = columnX - fallX * topY;
    //     double topZ = columnZ - fallZ * topY;
    //     double driftX = fallX * verticalSpan;
    //     double driftZ = fallZ * verticalSpan;

    //     int sourceColumnSurfaceY = getSurfaceHeightBelowSource(level, source);
    //     double clip = getLeakEdgeClipFraction(level, topX, topZ, topY,
    //             verticalSpan, driftX, driftZ, source, sourceColumnSurfaceY);
    //     if (clip <= 0.001D) return;

    //     double cameraColumnX = columnX - fallX * cameraY;
    //     double cameraColumnZ = columnZ - fallZ * cameraY;
    //     double relativeX = cameraColumnX - cameraX;
    //     double relativeZ = cameraColumnZ - cameraZ;

    //     double distance = Math.sqrt(relativeX * relativeX + relativeZ * relativeZ);
    //     double distanceRatio = distance / RENDER_RADIUS;
    //     int alpha = (int) Math.floor(clamp(
    //             (1.0D - distanceRatio * distanceRatio) * 0.5D + 0.5D) * 255.0D);
    //     if (alpha <= 0) return;

    //     double widthX = distance > 0.001D ? relativeZ / distance : 1.0D;
    //     double widthY = 0.0D;
    //     double widthZ = distance > 0.001D ? -relativeX / distance : 0.0D;

    //     double time = (double) level.getGameTime() + partialTick;
    //     double uInitial = hash01(gridX, gridZ, 0);
    //     double uVelocity = signedHash(gridX, gridZ, 1) * settings.uvDrift().x();
    //     double vInitial = hash01(gridX, gridZ, 2);
    //     double vVelocity = signedHash(gridX, gridZ, 3) * settings.uvDrift().y();

    //     double scroll = fract(time * settings.fallSpeed());
    //     double uOffset = fract(uInitial + time * uVelocity);
    //     double vOffset = fract(vInitial + scroll + time * vVelocity);

    //     int lightX = Mth.floor(cameraColumnX);
    //     int lightZ = Mth.floor(cameraColumnZ);
    //     LIGHT_POS.set(lightX, Math.max(getSurfaceHeight(level, lightX, lightZ),
    //             Mth.floor(cameraY)), lightZ);
    //     int packedLight = LevelRenderer.getLightColor(level, LIGHT_POS);

    //     lightTexture.turnOnLightLayer();
    //     try {
    //         RenderSystem.enableDepthTest();
    //         RenderSystem.enableBlend();
    //         RenderSystem.defaultBlendFunc();
    //         RenderSystem.depthMask(false);
    //         RenderSystem.disableCull();
    //         RenderSystem.setShader(GameRenderer::getParticleShader);
    //         RenderSystem.setShaderTexture(0, settings.type().getTexture());
    //         RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

    //         BufferBuilder builder = Tesselator.getInstance().begin(
    //                 VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);

    //         renderColumn(builder, cameraX, cameraY, cameraZ,
    //                 topX, topZ, topY, verticalSpan, driftX, driftZ,
    //                 widthX, widthY, widthZ, clip, clip,
    //                 uOffset, vOffset, alpha, packedLight, null);

    //         BufferUploader.drawWithShader(builder.buildOrThrow());
    //     } finally {
    //         RenderSystem.depthMask(true);
    //         RenderSystem.enableDepthTest();
    //         RenderSystem.enableCull();
    //         RenderSystem.disableBlend();
    //         RenderSystem.defaultBlendFunc();
    //         RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    //         lightTexture.turnOffLightLayer();
    //     }
    // }

    // /**
    //  * Finds the first motion-blocking surface along a leak trajectory.
    //  * The source block itself is deliberately excluded.
    //  */
    // private static double getLeakEdgeClipFraction(ClientLevel level,
    //                                                double startX, double startZ,
    //                                                double topY, double verticalSpan,
    //                                                double driftX, double driftZ,
    //                                                BlockPos source, int sourceColumnSurfaceY) {
    //     double driftLength = Math.sqrt(driftX * driftX + driftZ * driftZ);
    //     int intervals = Math.max(1, (int) Math.ceil(driftLength / CLIP_SAMPLE_SPACING));

    //     if (intersectsLeakSurface(level, startX, startZ, topY,
    //             verticalSpan, driftX, driftZ, 0.0D, source, sourceColumnSurfaceY)) {
    //         return 0.0D;
    //     }

    //     double previousProgress = 0.0D;
    //     for (int i = 1; i <= intervals; i++) {
    //         double progress = i / (double) intervals;

    //         if (intersectsLeakSurface(level, startX, startZ, topY,
    //                 verticalSpan, driftX, driftZ, progress, source, sourceColumnSurfaceY)) {
    //             double low = previousProgress;
    //             double high = progress;

    //             for (int iteration = 0; iteration < CLIP_REFINEMENT_ITERATIONS; iteration++) {
    //                 double middle = (low + high) * 0.5D;
    //                 if (intersectsLeakSurface(level, startX, startZ, topY,
    //                         verticalSpan, driftX, driftZ, middle, source, sourceColumnSurfaceY)) {
    //                     high = middle;
    //                 } else {
    //                     low = middle;
    //                 }
    //             }

    //             return high;
    //         }

    //         previousProgress = progress;
    //     }

    //     return 1.0D;
    // }

    // private static boolean intersectsLeakSurface(ClientLevel level,
    //                                                double startX, double startZ,
    //                                                double topY, double verticalSpan,
    //                                                double driftX, double driftZ,
    //                                                double progress, BlockPos source,
    //                                                int sourceColumnSurfaceY) {
    //     double sampleX = startX + driftX * progress;
    //     double sampleZ = startZ + driftZ * progress;
    //     double sampleY = topY - verticalSpan * progress;

    //     int blockX = Mth.floor(sampleX);
    //     int blockZ = Mth.floor(sampleZ);

    //     int surfaceY = blockX == source.getX() && blockZ == source.getZ()
    //             ? sourceColumnSurfaceY
    //             : level.getHeight(Heightmap.Types.MOTION_BLOCKING, blockX, blockZ);

    //     return sampleY <= surfaceY;
    // }

    // /**
    //  * Searches below the source block using the same motion/fluid predicate
    //  * as MOTION_BLOCKING.
    //  */
    // private static int getSurfaceHeightBelowSource(ClientLevel level, BlockPos source) {
    //     BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(
    //             source.getX(), source.getY() - 1, source.getZ());

    //     for (int y = source.getY() - 1; y >= level.getMinBuildHeight(); y--) {
    //         cursor.set(source.getX(), y, source.getZ());
    //         var state = level.getBlockState(cursor);

    //         if (state.blocksMotion() || !state.getFluidState().isEmpty()) {
    //             return y + 1;
    //         }
    //     }

    //     return level.getMinBuildHeight();
    // }

    private static double getEdgeClipFraction(ClientLevel level, double startX, double startZ, double topY, double verticalSpan, double driftX, double driftZ) {
        double driftLength = Math.sqrt(driftX * driftX + driftZ * driftZ);

        int intervals = Math.max(1, (int) Math.ceil(driftLength / CLIP_SAMPLE_SPACING));

        if (intersectsSurface(level, startX, startZ, topY, verticalSpan, driftX, driftZ, 0.0D)) {
            return 0.0D;
        }

        double previousProgress = 0.0D;

        for (int i = 1; i <= intervals; i++) {
            double progress = i / (double) intervals;

            if (intersectsSurface(level, startX, startZ, topY, verticalSpan, driftX, driftZ, progress)) {
                double low = previousProgress;
                double high = progress;

                for (int iteration = 0; iteration < CLIP_REFINEMENT_ITERATIONS; iteration++) {
                    double middle = (low + high) * 0.5D;

                    if (intersectsSurface(level, startX, startZ, topY, verticalSpan, driftX, driftZ, middle)) {
                        high = middle;
                    } else {
                        low = middle;
                    }
                }

                return high;
            }

            previousProgress = progress;
        }

        return 1.0D;
    }

    private static boolean intersectsSurface(ClientLevel level, double startX, double startZ, double topY, double verticalSpan, double driftX, double driftZ, double progress) {
        double sampleX = startX + driftX * progress;
        double sampleZ = startZ + driftZ * progress;
        double sampleY = topY - verticalSpan * progress;

        int surfaceY = getSurfaceHeight(level, Mth.floor(sampleX), Mth.floor(sampleZ));

        return sampleY <= surfaceY;
    }

    private static int getSurfaceHeight(ClientLevel level, int x, int z) {
        long key = BlockPos.asLong(x, 0, z);

        int cachedHeight = ParadiseWeatherRenderer.HEIGHT_CACHE.get(key);

        if (cachedHeight != HEIGHT_CACHE_MISS) {
            return cachedHeight;
        }

        int height = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);

        ParadiseWeatherRenderer.HEIGHT_CACHE.put(key, height);

        return height;
    }

    private static void renderColumn(BufferBuilder builder, double cameraX, double cameraY, double cameraZ, double topX, double topZ, double topY, double verticalSpan, double driftX, double driftZ, double widthX, double widthZ, double clipLeft, double clipRight, double uOffset, double vOffset, int alpha, int packedLight) {
        double halfWidth = COLUMN_WIDTH * 0.5D;

        double topLeftX = topX - widthX * halfWidth;
        double topLeftZ = topZ - widthZ * halfWidth;

        double topRightX = topX + widthX * halfWidth;
        double topRightZ = topZ + widthZ * halfWidth;

        double bottomLeftX = topLeftX + driftX * clipLeft;
        double bottomLeftZ = topLeftZ + driftZ * clipLeft;
        double bottomLeftY = topY - verticalSpan * clipLeft;

        double bottomRightX = topRightX + driftX * clipRight;
        double bottomRightZ = topRightZ + driftZ * clipRight;
        double bottomRightY = topY - verticalSpan * clipRight;

        double vTop = topY * UV_SCALE + vOffset;
        double vBottomLeft = bottomLeftY * UV_SCALE + vOffset;
        double vBottomRight = bottomRightY * UV_SCALE + vOffset;

        // Top-left
        addVertex(builder, topLeftX - cameraX, topY - cameraY, topLeftZ - cameraZ, uOffset, vTop, alpha, packedLight);

        // Top-right
        addVertex(builder, topRightX - cameraX, topY - cameraY, topRightZ - cameraZ, 1.0D + uOffset, vTop, alpha, packedLight);

        // Bottom-right
        addVertex(builder, bottomRightX - cameraX, bottomRightY - cameraY, bottomRightZ - cameraZ, 1.0D + uOffset, vBottomRight, alpha, packedLight);

        // Bottom-left
        addVertex(builder, bottomLeftX - cameraX, bottomLeftY - cameraY, bottomLeftZ - cameraZ, uOffset, vBottomLeft, alpha, packedLight);
    }

    private static void addVertex(BufferBuilder builder, double x, double y, double z, double u, double v, int alpha, int packedLight) {
        builder.addVertex((float) x, (float) y, (float) z).setUv((float) u, (float) v).setColor(255, 255, 255, alpha).setLight(packedLight);
    }

    private static double hash01(int x, int z, int salt) {
        long value = (long) x * 3129871L ^ (long) z * 116129781L ^ (long) salt * 42317861L;

        value ^= value >>> 30;
        value *= 0xBF58476D1CE4E5B9L;
        value ^= value >>> 27;
        value *= 0x94D049BB133111EBL;
        value ^= value >>> 31;

        return (value >>> 11) * 0x1.0p-53;
    }

    private static double signedHash(int x, int z, int salt) {
        return hash01(x, z, salt) * 2.0D - 1.0D;
    }

    private static double fract(double value) {
        return value - Math.floor(value);
    }

    private static double clamp(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }
}
