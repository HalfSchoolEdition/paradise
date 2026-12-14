package com.yelf42.paradise.client.renderer;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.yelf42.paradise.dimensions.settings.Vec2f;
import com.yelf42.paradise.dimensions.settings.WeatherSettings;
import com.yelf42.paradise.dimensions.settings.WeatherType;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;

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

    public static void render(LightTexture lightTexture, ClientLevel level, float partialTick,
                              double cameraX, double cameraY, double cameraZ, WeatherSettings settings) {
        render(lightTexture, level, partialTick, cameraX, cameraY, cameraZ, settings, null);
    }

    /** Optional view rotation and projection for off-screen captures. */
    public static void render(LightTexture lightTexture, ClientLevel level, float partialTick,
                              double cameraX, double cameraY, double cameraZ, WeatherSettings settings,
                              org.joml.Quaternionf viewRotation) {
        render(lightTexture, level, partialTick, cameraX, cameraY, cameraZ, settings, viewRotation, null);
    }

    public static void render(LightTexture lightTexture, ClientLevel level, float partialTick,
                              double cameraX, double cameraY, double cameraZ, WeatherSettings settings,
                              org.joml.Quaternionf viewRotation, org.joml.Matrix4f projectionMatrix) {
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

        HEIGHT_CACHE.clear();

        lightTexture.turnOnLightLayer();

        try {
            // Both ordinary and captured precipitation use real scene depth.
            // A captured pass supplies the main world's copied depth attachment,
            // so world geometry—not a heightmap approximation—occludes its rain.
            RenderSystem.enableDepthTest();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();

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

                    // Match Paradise's original per-column billboard orientation:
                    // each rain strip faces the camera from its own horizontal position.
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

                    // Captured rain belongs to the sky aperture, not the
                    // surrounding world's heightmap. The world-space pass is
                    // responsible for occlusion and terrain clipping.
                    if (viewRotation != null) {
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

                    // Cull rain columns wholly outside the captured view. The depth
                    // test remains responsible for occlusion by nearer world blocks.
                    if (viewRotation != null && projectionMatrix != null
                            && isOutsideFrustum(cameraX, cameraY, cameraZ, topX, topZ, topY,
                            verticalSpan, driftX, driftZ, widthX, widthZ,
                            clipLeft, clipRight, viewRotation, projectionMatrix)) {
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

                    renderColumn(builder, cameraX, cameraY, cameraZ, topX, topZ, topY, verticalSpan, driftX, driftZ, widthX, widthZ, clipLeft, clipRight, uOffset, vOffset, vertexAlpha, packedLight, viewRotation);
                }
            }

            if (builder != null) {
                BufferUploader.drawWithShader(builder.buildOrThrow());
            }
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

            lightTexture.turnOffLightLayer();
        }
    }


    /**
     * Renders precipitation physically spilling from the underside of one Digital Sky block.
     * Unlike captured-sky weather, these columns begin at the block's lower face and are
     * clipped against the real world's terrain.
     */
    public static void renderLeak(LightTexture lightTexture, ClientLevel level, float partialTick,
                                  double cameraX, double cameraY, double cameraZ,
                                  BlockPos source, WeatherSettings settings) {
        if (settings.type().getTexture() == null || cameraY >= source.getY()) return;

        double sourceX = source.getX() + 0.5D;
        double sourceZ = source.getZ() + 0.5D;
        double cameraDx = cameraX - sourceX;
        double cameraDz = cameraZ - sourceZ;
        if (cameraDx * cameraDx + cameraDz * cameraDz > 32.0D * 32.0D) return;

        double fallX = settings.fallDirection().x();
        double fallZ = settings.fallDirection().y();
        double uvDriftX = settings.uvDrift().x();
        double uvDriftY = settings.uvDrift().y();
        double topY = source.getY() - 0.01D;
        double time = (double) level.getGameTime() + partialTick;

        // Trace all the way to the bottom of the dimension. The first real
        // MOTION_BLOCKING surface encountered along the wind-drifted path
        // determines where this leak ends. In particular, do not use the
        // heightmap value at the source column: it includes the Digital Sky
        // block from which this precipitation is supposed to emerge.
        double verticalSpan = topY - level.getMinBuildHeight();
        if (verticalSpan <= 0.05D) return;
        int sourceColumnSurfaceY = getSurfaceHeightBelowSource(level, source);

        double driftX = fallX * verticalSpan;
        double driftZ = fallZ * verticalSpan;

        lightTexture.turnOnLightLayer();
        try {
            RenderSystem.enableDepthTest();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.setShader(GameRenderer::getParticleShader);
            RenderSystem.setShaderTexture(0, settings.type().getTexture());
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

            // Paradise's regular renderer emits one rain column per world
            // grid cell. Keep the leak at the same density instead of creating
            // a 3x3 bundle of overlapping strips beneath every sky block.
            double startX = source.getX() + 0.5D;
            double startZ = source.getZ() + 0.5D;
            double clip = getLeakEdgeClipFraction(level, startX, startZ,
                    topY, verticalSpan, driftX, driftZ, source, sourceColumnSurfaceY);

            BufferBuilder builder = null;
            if (clip > 0.001D) {
                // Use the same per-column seed salts as normal Paradise rain.
                // This keeps the texture phase continuous with the weather
                // renderer instead of visibly restarting at the block edge.
                int seedX = source.getX();
                int seedZ = source.getZ();
                double uInitial = hash01(seedX, seedZ, 0);
                double uVelocity = signedHash(seedX, seedZ, 1) * uvDriftX;
                double vInitial = hash01(seedX, seedZ, 2);
                double vVelocity = signedHash(seedX, seedZ, 3) * uvDriftY;
                double scroll = fract(time * settings.fallSpeed());
                double uOffset = fract(uInitial + time * uVelocity);
                double vOffset = fract(vInitial + scroll + time * vVelocity);

                double relativeX = startX - fallX * cameraY - cameraX;
                double relativeZ = startZ - fallZ * cameraY - cameraZ;
                double distance = Math.sqrt(relativeX * relativeX + relativeZ * relativeZ);
                double widthX = distance > 0.001D ? relativeZ / distance : 1.0D;
                double widthZ = distance > 0.001D ? -relativeX / distance : 0.0D;

                LIGHT_POS.set(Mth.floor(startX), Mth.floor(topY), Mth.floor(startZ));
                int packedLight = LevelRenderer.getLightColor(level, LIGHT_POS);

                builder = Tesselator.getInstance().begin(
                        VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
                renderLeakColumn(builder, cameraX, cameraY, cameraZ,
                        startX, startZ, topY, verticalSpan, driftX, driftZ,
                        widthX, widthZ, COLUMN_WIDTH, clip, uOffset, vOffset,
                        220, packedLight);
            }
            if (builder != null) {
                BufferUploader.drawWithShader(builder.buildOrThrow());
            }
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            lightTexture.turnOffLightLayer();
        }
    }

    /**
     * Finds the first motion-blocking surface along a leak trajectory.
     * The source block itself is deliberately excluded, but blocks in every
     * other column (including adjacent Digital Sky blocks) remain occluders.
     */
    private static double getLeakEdgeClipFraction(ClientLevel level,
                                                   double startX, double startZ,
                                                   double topY, double verticalSpan,
                                                   double driftX, double driftZ,
                                                   BlockPos source, int sourceColumnSurfaceY) {
        double driftLength = Math.sqrt(driftX * driftX + driftZ * driftZ);
        int intervals = Math.max(1, (int) Math.ceil(driftLength / CLIP_SAMPLE_SPACING));

        if (intersectsLeakSurface(level, startX, startZ, topY,
                verticalSpan, driftX, driftZ, 0.0D, source, sourceColumnSurfaceY)) {
            return 0.0D;
        }

        double previousProgress = 0.0D;
        for (int i = 1; i <= intervals; i++) {
            double progress = i / (double) intervals;
            if (intersectsLeakSurface(level, startX, startZ, topY,
                    verticalSpan, driftX, driftZ, progress, source, sourceColumnSurfaceY)) {
                double low = previousProgress;
                double high = progress;
                for (int iteration = 0; iteration < CLIP_REFINEMENT_ITERATIONS; iteration++) {
                    double middle = (low + high) * 0.5D;
                    if (intersectsLeakSurface(level, startX, startZ, topY,
                            verticalSpan, driftX, driftZ, middle, source, sourceColumnSurfaceY)) {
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

    private static boolean intersectsLeakSurface(ClientLevel level,
                                                   double startX, double startZ,
                                                   double topY, double verticalSpan,
                                                   double driftX, double driftZ,
                                                   double progress, BlockPos source, int sourceColumnSurfaceY) {
        double sampleX = startX + driftX * progress;
        double sampleZ = startZ + driftZ * progress;
        double sampleY = topY - verticalSpan * progress;
        int blockX = Mth.floor(sampleX);
        int blockZ = Mth.floor(sampleZ);

        int surfaceY = blockX == source.getX() && blockZ == source.getZ()
                ? sourceColumnSurfaceY
                : level.getHeight(Heightmap.Types.MOTION_BLOCKING, blockX, blockZ);

        return sampleY <= surfaceY;
    }

    /**
     * Heightmaps include the source Digital Sky block. Search below it using
     * the same motion/fluid predicate as MOTION_BLOCKING so the leak can leave
     * its source column and still stop on the first actual world surface.
     */
    private static int getSurfaceHeightBelowSource(ClientLevel level, BlockPos source) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(source.getX(), source.getY() - 1, source.getZ());
        for (int y = source.getY() - 1; y >= level.getMinBuildHeight(); y--) {
            cursor.set(source.getX(), y, source.getZ());
            var state = level.getBlockState(cursor);
            if (state.blocksMotion() || !state.getFluidState().isEmpty()) {
                return y + 1;
            }
        }
        return level.getMinBuildHeight();
    }

    private static void renderLeakColumn(BufferBuilder builder,
                                         double cameraX, double cameraY, double cameraZ,
                                         double topX, double topZ, double topY,
                                         double verticalSpan, double driftX, double driftZ,
                                         double widthX, double widthZ, double width,
                                         double clip, double uOffset, double vOffset,
                                         int alpha, int packedLight) {
        double halfWidth = width * 0.5D;
        double leftX = topX - widthX * halfWidth;
        double leftZ = topZ - widthZ * halfWidth;
        double rightX = topX + widthX * halfWidth;
        double rightZ = topZ + widthZ * halfWidth;

        double bottomY = topY - verticalSpan * clip;
        double bottomLeftX = leftX + driftX * clip;
        double bottomLeftZ = leftZ + driftZ * clip;
        double bottomRightX = rightX + driftX * clip;
        double bottomRightZ = rightZ + driftZ * clip;

        double vTop = topY * UV_SCALE + vOffset;
        double vBottom = bottomY * UV_SCALE + vOffset;

        addVertex(builder, leftX - cameraX, topY - cameraY, leftZ - cameraZ,
                uOffset, vTop, alpha, packedLight, null);
        addVertex(builder, rightX - cameraX, topY - cameraY, rightZ - cameraZ,
                1.0D + uOffset, vTop, alpha, packedLight, null);
        addVertex(builder, bottomRightX - cameraX, bottomY - cameraY, bottomRightZ - cameraZ,
                1.0D + uOffset, vBottom, alpha, packedLight, null);
        addVertex(builder, bottomLeftX - cameraX, bottomY - cameraY, bottomLeftZ - cameraZ,
                uOffset, vBottom, alpha, packedLight, null);
    }


    private static boolean isOutsideFrustum(double cameraX, double cameraY, double cameraZ,
                                            double topX, double topZ, double topY,
                                            double verticalSpan, double driftX, double driftZ,
                                            double widthX, double widthZ,
                                            double clipLeft, double clipRight,
                                            org.joml.Quaternionf viewRotation,
                                            org.joml.Matrix4f projectionMatrix) {
        double halfWidth = COLUMN_WIDTH * 0.5D;
        double leftX = topX - widthX * halfWidth;
        double leftZ = topZ - widthZ * halfWidth;
        double rightX = topX + widthX * halfWidth;
        double rightZ = topZ + widthZ * halfWidth;

        double[][] corners = {
                {leftX - cameraX, topY - cameraY, leftZ - cameraZ},
                {rightX - cameraX, topY - cameraY, rightZ - cameraZ},
                {leftX + driftX * clipLeft - cameraX, topY - verticalSpan * clipLeft - cameraY,
                        leftZ + driftZ * clipLeft - cameraZ},
                {rightX + driftX * clipRight - cameraX, topY - verticalSpan * clipRight - cameraY,
                        rightZ + driftZ * clipRight - cameraZ}
        };

        boolean left = true, right = true, bottom = true, top = true, behind = true;
        for (double[] corner : corners) {
            org.joml.Vector3f view = viewRotation.transform(
                    new org.joml.Vector3f((float) corner[0], (float) corner[1], (float) corner[2]));
            org.joml.Vector4f clip = projectionMatrix.transform(
                    new org.joml.Vector4f(view.x, view.y, view.z, 1.0F));
            left &= clip.x < -clip.w;
            right &= clip.x > clip.w;
            bottom &= clip.y < -clip.w;
            top &= clip.y > clip.w;
            behind &= clip.w <= 0.0F;
        }
        return left || right || bottom || top || behind;
    }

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

    private static void renderColumn(BufferBuilder builder, double cameraX, double cameraY, double cameraZ, double topX, double topZ, double topY, double verticalSpan, double driftX, double driftZ, double widthX, double widthZ, double clipLeft, double clipRight, double uOffset, double vOffset, int alpha, int packedLight, org.joml.Quaternionf viewRotation) {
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
        addVertex(builder, topLeftX - cameraX, topY - cameraY, topLeftZ - cameraZ, uOffset, vTop, alpha, packedLight, viewRotation);

        // Top-right
        addVertex(builder, topRightX - cameraX, topY - cameraY, topRightZ - cameraZ, 1.0D + uOffset, vTop, alpha, packedLight, viewRotation);

        // Bottom-right
        addVertex(builder, bottomRightX - cameraX, bottomRightY - cameraY, bottomRightZ - cameraZ, 1.0D + uOffset, vBottomRight, alpha, packedLight, viewRotation);

        // Bottom-left
        addVertex(builder, bottomLeftX - cameraX, bottomLeftY - cameraY, bottomLeftZ - cameraZ, uOffset, vBottomLeft, alpha, packedLight, viewRotation);
    }

    private static void addVertex(BufferBuilder builder, double x, double y, double z, double u, double v,
                                  int alpha, int packedLight, org.joml.Quaternionf viewRotation) {
        if (viewRotation != null) {
            org.joml.Vector3f position = viewRotation.transform(
                    new org.joml.Vector3f((float) x, (float) y, (float) z)
            );
            x = position.x;
            y = position.y;
            z = position.z;
        }
        builder.addVertex((float) x, (float) y, (float) z)
                .setUv((float) u, (float) v)
                .setColor(255, 255, 255, alpha)
                .setLight(packedLight);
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
