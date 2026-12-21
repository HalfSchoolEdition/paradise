package com.yelf42.paradise.client.renderer;

import org.lwjgl.opengl.GL11;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.yelf42.paradise.client.ModRenderTypes;
import com.yelf42.paradise.blocks.DigitalSkyBlock;
import com.yelf42.paradise.dimensions.settings.ParadiseVisualSettingsManager;
import com.yelf42.paradise.dimensions.settings.VisualSettings;
import com.yelf42.paradise.dimensions.settings.Vec2f;
import com.yelf42.paradise.dimensions.settings.WeatherSettings;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import com.yelf42.paradise.client.renderer.ParadiseWeatherRenderer;

public final class ParadiseWeatherRenderer {

    private static final int RENDER_RADIUS = 10;
    private static final int HEIGHT_CACHE_MISS = Integer.MIN_VALUE;
    private static final double COLUMN_WIDTH = 1.0D;
    private static final double UV_SCALE = 0.2D;

    private static final Long2IntOpenHashMap HEIGHT_CACHE = new Long2IntOpenHashMap(1024);
    private static final BlockPos.MutableBlockPos LIGHT_POS = new BlockPos.MutableBlockPos();

    static {
        HEIGHT_CACHE.defaultReturnValue(HEIGHT_CACHE_MISS);
    }

    /**
     * Main world-weather entry point. Renders dimension weather, then any
     * Digital Sky leakage sources using the same frame and obstruction volume.
     */
    public static void render(LightTexture lightTexture, ClientLevel level, float partialTick,
                              double cameraX, double cameraY, double cameraZ, VisualSettings visualSettings) {
        visualSettings.weatherSettings().ifPresent(settings ->
                renderInternal(lightTexture, level, partialTick, cameraX, cameraY, cameraZ, settings, false,
                        cameraY + RENDER_RADIUS, RENDER_RADIUS * 2.0D, null, null, false));

        renderSkyBlockLeakage(lightTexture, level, partialTick, cameraX, cameraY, cameraZ);
    }

    /**
     * Lower-level entry point for rendering a single weather configuration.
     */
    public static void render(LightTexture lightTexture, ClientLevel level, float partialTick,
                              double cameraX, double cameraY, double cameraZ, WeatherSettings settings) {
        renderInternal(lightTexture, level, partialTick, cameraX, cameraY, cameraZ, settings, false,
                cameraY + RENDER_RADIUS, RENDER_RADIUS * 2.0D, null, null, false);
    }

    public static void renderProjection(LightTexture lightTexture, ClientLevel level, float partialTick, double cameraX, double cameraY, double cameraZ, WeatherSettings settings) {
        renderProjection(lightTexture, level, partialTick, cameraX, cameraY, cameraZ, settings,
                null, cameraY + RENDER_RADIUS, RENDER_RADIUS * 2.0D);
    }

    /**
     * Renders projected weather with a source-specific top plane and vertical
     * travel distance. This allows each Digital Sky source to use its own height.
     */
    public static void renderProjection(LightTexture lightTexture, ClientLevel level, float partialTick,
                                        double cameraX, double cameraY, double cameraZ,
                                        WeatherSettings settings, double sourceTopY, double verticalSpan) {
        renderProjection(lightTexture, level, partialTick, cameraX, cameraY, cameraZ, settings,
                null, sourceTopY, verticalSpan);
    }

    public static void renderProjection(LightTexture lightTexture, ClientLevel level, float partialTick,
                                        double cameraX, double cameraY, double cameraZ,
                                        WeatherSettings settings, BlockPos sourceBlock,
                                        double sourceTopY, double verticalSpan) {
        renderProjection(lightTexture, level, partialTick, cameraX, cameraY, cameraZ,
                settings, sourceBlock, null, sourceTopY, verticalSpan);
    }

    /**
     * Renders a source from the centre of one exposed Digital Sky face.
     * The face position is the origin of the rain field; the source block is
     * excluded from obstruction tests so its own volume does not stop leakage.
     */
    public static void renderProjection(LightTexture lightTexture, ClientLevel level, float partialTick,
                                        double cameraX, double cameraY, double cameraZ,
                                        WeatherSettings settings, BlockPos sourceBlock, Direction sourceFace,
                                        double sourceTopY, double verticalSpan) {
        renderInternal(lightTexture, level, partialTick, cameraX, cameraY, cameraZ, settings, true,
                sourceTopY, verticalSpan, sourceBlock, sourceFace, false);
    }

    /**
     * Emits weather from every cached Digital Sky source whose exposed face
     * points into the configured precipitation direction and whose trajectory
     * can reach the current render region.
     */
    private static void renderSkyBlockLeakage(LightTexture lightTexture, ClientLevel level, float partialTick,
                                             double cameraX, double cameraY, double cameraZ) {
        WeatherObstructionTexture.bind(level, cameraX, cameraZ);

        double bottomY = cameraY - RENDER_RADIUS;
        for (BlockPos source : WeatherObstructionTexture.skyBlocks()) {
            var state = level.getBlockState(source);
            if (!(state.getBlock() instanceof DigitalSkyBlock)) continue;

            VisualSettings visual = ParadiseVisualSettingsManager.getVisualSettings(level, source);
            if (visual == null) continue;
            WeatherSettings weather = visual.weatherSettings().orElse(null);
            if (weather == null || weather.type().getTexture() == null) continue;

            Vec2f fall = weather.fallDirection();
            double fallX = fall.x();
            double fallZ = fall.y();

            for (Direction face : Direction.values()) {
                if (!DigitalSkyBlock.isFaceVisible(state, face)) continue;

                // Rain travels along (fallX, -1, fallZ). A face emits
                // only when that direction points out through its outward normal.
                double facing = face.getStepX() * fallX
                        - face.getStepY()
                        + face.getStepZ() * fallZ;
                if (facing <= 1.0e-5D) continue;

                double sourceX = source.getX() + 0.5D + face.getStepX() * 0.5D;
                // Side-face rain is defined from the top of the block so
                // trajectories can intersect the full one-block-tall opening.
                // The underside starts at its actual lower face.
                double sourceY = face.getAxis() == Direction.Axis.Y
                        ? source.getY() + (face == Direction.UP ? 1.0D : 0.0D)
                        : source.getY() + 1.0D;
                double sourceZ = source.getZ() + 0.5D + face.getStepZ() * 0.5D;
                if (sourceY <= bottomY + 0.05D) continue;

                double span = sourceY - bottomY;
                double endX = sourceX + fallX * span;
                double endZ = sourceZ + fallZ * span;
                if (!segmentIntersectsRenderRegion(sourceX, sourceY, sourceZ,
                        endX, bottomY, endZ, cameraX, cameraY, cameraZ)) continue;

                renderInternal(lightTexture, level, partialTick, cameraX, cameraY, cameraZ,
                        weather, true, sourceY, span, source, face, true);
            }

            // Sources with no visible face aligned with the precipitation
            // direction emit nothing for this weather configuration.
        }
    }

    private static double getSourceFaceHalfWidth(double topX, double topY, double topZ,
                                                   double fallX, double fallZ, double verticalSpan,
                                                   BlockPos source, Direction face,
                                                   double widthX, double widthZ, double maximum) {
        double low = 0.0D;
        double high = maximum;

        // The face intersection is linear in the billboard half-width. Find
        // the widest strip whose two edge trajectories both pass through the
        // one-block opening.
        for (int i = 0; i < 12; i++) {
            double candidate = (low + high) * 0.5D;
            double leftDrop = getSourceFaceDrop(
                    topX - widthX * candidate, topY, topZ - widthZ * candidate,
                    fallX, fallZ, verticalSpan, source, face
            );
            double rightDrop = getSourceFaceDrop(
                    topX + widthX * candidate, topY, topZ + widthZ * candidate,
                    fallX, fallZ, verticalSpan, source, face
            );

            if (Double.isFinite(leftDrop) && Double.isFinite(rightDrop)) {
                low = candidate;
            } else {
                high = candidate;
            }
        }

        return Math.max(0.0D, low - 0.001D);
    }

    /**
     * Returns how far below the shared top plane a trajectory crosses the
     * source face, or NaN when it misses. Side-face drops are in [0, 1].
     */
    private static double getSourceFaceDrop(double topX, double topY, double topZ,
                                            double fallX, double fallZ, double verticalSpan,
                                            BlockPos source, Direction face) {
        final double epsilon = 1.0e-4D;
        double drop;
        double hitX;
        double hitY;
        double hitZ;

        switch (face) {
            case UP, DOWN -> {
                double faceY = source.getY() + (face == Direction.UP ? 1.0D : 0.0D);
                drop = topY - faceY;
                if (drop < -epsilon || drop > verticalSpan + epsilon) return Double.NaN;
                hitX = topX + fallX * drop;
                hitZ = topZ + fallZ * drop;
                if (hitX >= source.getX() - epsilon && hitX <= source.getX() + 1.0D + epsilon
                        && hitZ >= source.getZ() - epsilon && hitZ <= source.getZ() + 1.0D + epsilon) {
                    return Math.max(0.0D, drop);
                }
                return Double.NaN;
            }
            case EAST, WEST -> {
                if (Math.abs(fallX) < 1.0e-8D) return Double.NaN;
                double faceX = source.getX() + (face == Direction.EAST ? 1.0D : 0.0D);
                drop = (faceX - topX) / fallX;
                if (drop < -epsilon || drop > verticalSpan + epsilon) return Double.NaN;
                hitY = topY - drop;
                hitZ = topZ + fallZ * drop;
                return hitY >= source.getY() - epsilon && hitY <= source.getY() + 1.0D + epsilon
                        && hitZ >= source.getZ() - epsilon && hitZ <= source.getZ() + 1.0D + epsilon
                        ? Math.max(0.0D, drop) : Double.NaN;
            }
            case NORTH, SOUTH -> {
                if (Math.abs(fallZ) < 1.0e-8D) return Double.NaN;
                double faceZ = source.getZ() + (face == Direction.SOUTH ? 1.0D : 0.0D);
                drop = (faceZ - topZ) / fallZ;
                if (drop < -epsilon || drop > verticalSpan + epsilon) return Double.NaN;
                hitX = topX + fallX * drop;
                hitY = topY - drop;
                return hitX >= source.getX() - epsilon && hitX <= source.getX() + 1.0D + epsilon
                        && hitY >= source.getY() - epsilon && hitY <= source.getY() + 1.0D + epsilon
                        ? Math.max(0.0D, drop) : Double.NaN;
            }
            default -> {
                return Double.NaN;
            }
        }
    }

    private static boolean segmentIntersectsRenderRegion(double x0, double y0, double z0,
                                                          double x1, double y1, double z1,
                                                          double cameraX, double cameraY, double cameraZ) {
        // The rain lattice extends RENDER_RADIUS around its centreline, so
        // sources outside the camera cube can still contribute to its edges.
        double minX = cameraX - 2.0D * RENDER_RADIUS;
        double maxX = cameraX + 2.0D * RENDER_RADIUS;
        double minY = cameraY - RENDER_RADIUS;
        double maxY = cameraY + RENDER_RADIUS;
        double minZ = cameraZ - 2.0D * RENDER_RADIUS;
        double maxZ = cameraZ + 2.0D * RENDER_RADIUS;

        double[] interval = {0.0D, 1.0D};
        return clipSegmentAxis(x0, x1 - x0, minX, maxX, interval)
                && clipSegmentAxis(y0, y1 - y0, minY, maxY, interval)
                && clipSegmentAxis(z0, z1 - z0, minZ, maxZ, interval);
    }

    private static boolean clipSegmentAxis(double origin, double delta,
                                           double minimum, double maximum, double[] interval) {
        if (Math.abs(delta) < 1.0e-9D) return origin >= minimum && origin <= maximum;
        double first = (minimum - origin) / delta;
        double second = (maximum - origin) / delta;
        if (first > second) {
            double swap = first;
            first = second;
            second = swap;
        }
        interval[0] = Math.max(interval[0], first);
        interval[1] = Math.min(interval[1], second);
        return interval[0] <= interval[1];
    }

    public static void render(LightTexture lightTexture, ClientLevel level, float partialTick, double cameraX, double cameraY, double cameraZ, WeatherSettings settings, boolean isProjection) {
        renderInternal(lightTexture, level, partialTick, cameraX, cameraY, cameraZ, settings, isProjection,
                cameraY + RENDER_RADIUS, RENDER_RADIUS * 2.0D, null, null, false);
    }

    private static void renderInternal(LightTexture lightTexture, ClientLevel level, float partialTick,
                                       double cameraX, double cameraY, double cameraZ,
                                       WeatherSettings settings, boolean isProjection,
                                       double topY, double verticalSpan, BlockPos sourceBlock,
                                       Direction sourceFace, boolean obstructionAlreadyBound) {
        if (settings.type().getTexture() == null) return;

        Vec2f fallDirection = settings.fallDirection();
        Vec2f uvDrift = settings.uvDrift();

        double fallX = fallDirection.x();
        double fallZ = fallDirection.y();

        double uvDriftX = uvDrift.x();
        double uvDriftY = uvDrift.y();
        double fallSpeed = settings.fallSpeed();

        double fieldCenterX = sourceBlock == null ? cameraX
                : sourceBlock.getX() + 0.5D + (sourceFace == null ? 0.0D : sourceFace.getStepX() * 0.5D);
        double fieldCenterZ = sourceBlock == null ? cameraZ
                : sourceBlock.getZ() + 0.5D + (sourceFace == null ? 0.0D : sourceFace.getStepZ() * 0.5D);
        double fieldHeight = sourceBlock == null ? cameraY : topY;
        int centerX = Mth.floor(fieldCenterX + fallX * fieldHeight);
        int centerZ = Mth.floor(fieldCenterZ + fallZ * fieldHeight);

        double time = (double) level.getGameTime() + (double) partialTick;

        double driftX = fallX * verticalSpan;
        double driftZ = fallZ * verticalSpan;

        int depthFn = GL11.GL_LEQUAL;
        if (isProjection) {
            // Captured digital-sky weather is composited behind the block face;
            // world-space leakage is ordinary visible weather in front of terrain.
            depthFn = sourceBlock == null ? GL11.GL_GREATER : GL11.GL_LEQUAL;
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

            if (isProjection) {
                RenderSystem.setShader(() -> ModRenderTypes.weatherMotionShader);
                if (!obstructionAlreadyBound) {
                    WeatherObstructionTexture.bind(level, cameraX, cameraZ);
                }

                ShaderInstance shader = ModRenderTypes.weatherMotionShader;
                shader.getUniform("CameraPosition").set((float) cameraX, (float) cameraY, (float) cameraZ);
                shader.getUniform("VolumeOrigin").set(
                        WeatherObstructionTexture.originX(),
                        WeatherObstructionTexture.originY(),
                        WeatherObstructionTexture.originZ()
                );
                shader.getUniform("VolumeSize").set(
                        WeatherObstructionTexture.width(),
                        WeatherObstructionTexture.height(),
                        WeatherObstructionTexture.width()
                );
                shader.getUniform("VolumeOffset").set(
                        WeatherObstructionTexture.textureOffsetX(),
                        WeatherObstructionTexture.textureOffsetZ()
                );
                shader.getUniform("FallDirection").set((float) fallX, (float) fallZ);
                shader.getUniform("TopY").set((float) topY);
                shader.getUniform("VerticalSpan").set((float) verticalSpan);
                shader.getUniform("SourceBlock").set(
                        sourceBlock == null ? -1000000 : sourceBlock.getX() - (int) WeatherObstructionTexture.originX(),
                        sourceBlock == null ? -1000000 : sourceBlock.getY() - (int) WeatherObstructionTexture.originY(),
                        sourceBlock == null ? -1000000 : sourceBlock.getZ() - (int) WeatherObstructionTexture.originZ()
                );
            } else {
                RenderSystem.setShader(GameRenderer::getParticleShader);
            }
            RenderSystem.setShaderTexture(0, settings.type().getTexture());
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

            BufferBuilder builder = null;

            for (int x = centerX - RENDER_RADIUS; x <= centerX + RENDER_RADIUS; x++) {
                for (int z = centerZ - RENDER_RADIUS; z <= centerZ + RENDER_RADIUS; z++) {

                    double columnX = x + 0.5D;
                    double columnZ = z + 0.5D;

                    double cameraColumnX = columnX - fallX * cameraY;
                    double cameraColumnZ = columnZ - fallZ * cameraY;

                    double referenceColumnX = sourceBlock == null ? cameraColumnX : columnX - fallX * topY;
                    double referenceColumnZ = sourceBlock == null ? cameraColumnZ : columnZ - fallZ * topY;
                    double relativeX = referenceColumnX - fieldCenterX;
                    double relativeZ = referenceColumnZ - fieldCenterZ;
                    double distance = Math.sqrt(relativeX * relativeX + relativeZ * relativeZ);

                    // Rain quads are billboards: their width axis is tangent
                    // to the camera-to-column direction, not radial around the
                    // Digital Sky source.
                    double viewX = cameraColumnX - cameraX;
                    double viewZ = cameraColumnZ - cameraZ;
                    double viewDistance = Math.sqrt(viewX * viewX + viewZ * viewZ);

                    double distanceRatio = distance / RENDER_RADIUS;
                    double alpha = (1.0D - distanceRatio * distanceRatio) * 0.5D + 0.5D;

                    alpha = clamp(alpha);

                    int vertexAlpha = (int) Math.floor(alpha * 255.0D);

                    if (vertexAlpha <= 0) {
                        continue;
                    }

                    double widthX;
                    double widthZ;

                    if (viewDistance > 0.001D) {
                        widthX = viewZ / viewDistance;
                        widthZ = -viewX / viewDistance;
                    } else {
                        widthX = 1.0D;
                        widthZ = 0.0D;
                    }

                    double topX = columnX - fallX * topY;
                    double topZ = columnZ - fallZ * topY;

                    // For a leakage source, keep only trajectories that
                    // actually pass through this particular one-block face.
                    // This prevents the source's 20-block weather field from
                    // appearing as a circular/radial emitter around the block.
                    if (sourceBlock != null && sourceFace != null
                            && !Double.isFinite(getSourceFaceDrop(topX, topY, topZ,
                                    fallX, fallZ, verticalSpan, sourceBlock, sourceFace))) {
                        continue;
                    }

                    double halfWidth = COLUMN_WIDTH * 0.5D;
                    double sourceDropLeft = 0.0D;
                    double sourceDropRight = 0.0D;
                    if (sourceBlock != null && sourceFace != null) {
                        // Keep the entire billboard inside the actual source
                        // opening. Testing only its centreline let the fixed
                        // one-block-wide quad extend beyond the face, making
                        // the source look like a radial emitter.
                        halfWidth = getSourceFaceHalfWidth(
                                topX, topY, topZ, fallX, fallZ, verticalSpan,
                                sourceBlock, sourceFace, widthX, widthZ, halfWidth
                        );
                        if (halfWidth <= 0.001D) continue;

                        // Start each edge exactly where its own trajectory
                        // exits the source face, not at the top of the block.
                        sourceDropLeft = getSourceFaceDrop(
                                topX - widthX * halfWidth, topY, topZ - widthZ * halfWidth,
                                fallX, fallZ, verticalSpan, sourceBlock, sourceFace
                        );
                        sourceDropRight = getSourceFaceDrop(
                                topX + widthX * halfWidth, topY, topZ + widthZ * halfWidth,
                                fallX, fallZ, verticalSpan, sourceBlock, sourceFace
                        );
                        if (!Double.isFinite(sourceDropLeft) || !Double.isFinite(sourceDropRight)) continue;
                    }

                    double clipLeft;
                    double clipRight;

                    double topLeftX = topX - widthX * halfWidth;
                    double topLeftZ = topZ - widthZ * halfWidth;

                    double topRightX = topX + widthX * halfWidth;
                    double topRightZ = topZ + widthZ * halfWidth;

                    if (isProjection) {
                        // The projection shader clips each vertex against the 3D
                        // occupancy texture, preserving the original quad until GPU clipping.
                        clipLeft = 1.0D;
                        clipRight = 1.0D;
                    } else {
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

                    renderColumn(builder, cameraX, cameraY, cameraZ, topX, topZ, topY, verticalSpan, driftX, driftZ, widthX, widthZ, halfWidth, sourceDropLeft, sourceDropRight, clipLeft, clipRight, uOffset, vOffset, vertexAlpha, packedLight);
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
        // Traverse every voxel crossed by the trajectory. A 3D DDA avoids the
        // heightmap's assumption that all obstructions are below one surface,
        // without oversampling the path at a fixed interval.
        double deltaX = driftX;
        double deltaY = -verticalSpan;
        double deltaZ = driftZ;

        int blockX = Mth.floor(startX);
        int blockY = Mth.floor(topY);
        int blockZ = Mth.floor(startZ);

        int stepX = Double.compare(deltaX, 0.0D);
        int stepY = Double.compare(deltaY, 0.0D);
        int stepZ = Double.compare(deltaZ, 0.0D);

        double tDeltaX = stepX == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0D / deltaX);
        double tDeltaY = stepY == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0D / deltaY);
        double tDeltaZ = stepZ == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0D / deltaZ);

        double tMaxX = firstVoxelBoundary(startX, blockX, stepX, deltaX);
        double tMaxY = firstVoxelBoundary(topY, blockY, stepY, deltaY);
        double tMaxZ = firstVoxelBoundary(startZ, blockZ, stepZ, deltaZ);

        double progress = 0.0D;

        while (progress <= 1.0D) {
            if (blockY < level.getMinBuildHeight()) {
                return progress;
            }

            if (blockY < level.getMaxBuildHeight()) {
                LIGHT_POS.set(blockX, blockY, blockZ);
                var state = level.getBlockState(LIGHT_POS);

                if (state.blocksMotion() || !state.getFluidState().isEmpty()) {
                    return progress;
                }
            }

            double nextProgress = Math.min(tMaxX, Math.min(tMaxY, tMaxZ));
            if (nextProgress > 1.0D || Double.isInfinite(nextProgress)) {
                break;
            }

            // Advance all tied axes together so corner crossings do not
            // introduce order-dependent gaps in the traversal.
            if (tMaxX <= nextProgress + 1.0E-10D) {
                blockX += stepX;
                tMaxX += tDeltaX;
            }
            if (tMaxY <= nextProgress + 1.0E-10D) {
                blockY += stepY;
                tMaxY += tDeltaY;
            }
            if (tMaxZ <= nextProgress + 1.0E-10D) {
                blockZ += stepZ;
                tMaxZ += tDeltaZ;
            }

            progress = nextProgress;
        }

        return 1.0D;
    }

    private static double firstVoxelBoundary(double coordinate, int blockCoordinate, int step, double delta) {
        if (step == 0) {
            return Double.POSITIVE_INFINITY;
        }

        double boundary = step > 0 ? blockCoordinate + 1.0D : blockCoordinate;
        return (boundary - coordinate) / delta;
    }

    private static int getSurfaceHeight(ClientLevel level, int x, int z) {
        long key = BlockPos.asLong(x, 0, z);
        int cachedHeight = HEIGHT_CACHE.get(key);

        if (cachedHeight != HEIGHT_CACHE_MISS) {
            return cachedHeight;
        }

        int height = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        HEIGHT_CACHE.put(key, height);
        return height;
    }

    private static void renderColumn(BufferBuilder builder, double cameraX, double cameraY, double cameraZ, double topX, double topZ, double topY, double verticalSpan, double driftX, double driftZ, double widthX, double widthZ, double halfWidth, double sourceDropLeft, double sourceDropRight, double clipLeft, double clipRight, double uOffset, double vOffset, int alpha, int packedLight) {
        float widthScale = (float) (halfWidth / (COLUMN_WIDTH * 0.5D));

        double fallX = verticalSpan > 1.0e-8D ? driftX / verticalSpan : 0.0D;
        double fallZ = verticalSpan > 1.0e-8D ? driftZ / verticalSpan : 0.0D;

        double leftTopY = topY - sourceDropLeft;
        double leftSpan = Math.max(0.0D, verticalSpan - sourceDropLeft);
        double topLeftX = topX - widthX * halfWidth + fallX * sourceDropLeft;
        double topLeftZ = topZ - widthZ * halfWidth + fallZ * sourceDropLeft;

        double rightTopY = topY - sourceDropRight;
        double rightSpan = Math.max(0.0D, verticalSpan - sourceDropRight);
        double topRightX = topX + widthX * halfWidth + fallX * sourceDropRight;
        double topRightZ = topZ + widthZ * halfWidth + fallZ * sourceDropRight;

        double leftDriftX = fallX * leftSpan;
        double leftDriftZ = fallZ * leftSpan;
        double rightDriftX = fallX * rightSpan;
        double rightDriftZ = fallZ * rightSpan;

        double bottomLeftX = topLeftX + leftDriftX * clipLeft;
        double bottomLeftZ = topLeftZ + leftDriftZ * clipLeft;
        double bottomLeftY = leftTopY - leftSpan * clipLeft;

        double bottomRightX = topRightX + rightDriftX * clipRight;
        double bottomRightZ = topRightZ + rightDriftZ * clipRight;
        double bottomRightY = rightTopY - rightSpan * clipRight;

        double vTopLeft = leftTopY * UV_SCALE + vOffset;
        double vTopRight = rightTopY * UV_SCALE + vOffset;
        double vBottomLeft = bottomLeftY * UV_SCALE + vOffset;
        double vBottomRight = bottomRightY * UV_SCALE + vOffset;
        float leftDropEncoding = (float) sourceDropLeft;
        float rightDropEncoding = (float) sourceDropRight;

        // Top-left
        addVertex(builder, topLeftX - cameraX, leftTopY - cameraY, topLeftZ - cameraZ, uOffset, vTopLeft, alpha, packedLight, widthScale, leftDropEncoding);

        // Top-right
        addVertex(builder, topRightX - cameraX, rightTopY - cameraY, topRightZ - cameraZ, 1.0D + uOffset, vTopRight, alpha, packedLight, widthScale, rightDropEncoding);

        // Bottom-right
        addVertex(builder, bottomRightX - cameraX, bottomRightY - cameraY, bottomRightZ - cameraZ, 1.0D + uOffset, vBottomRight, alpha, packedLight, widthScale, rightDropEncoding);

        // Bottom-left
        addVertex(builder, bottomLeftX - cameraX, bottomLeftY - cameraY, bottomLeftZ - cameraZ, uOffset, vBottomLeft, alpha, packedLight, widthScale, leftDropEncoding);
    }

    private static void addVertex(BufferBuilder builder, double x, double y, double z,
                                  double u, double v, int alpha, int packedLight,
                                  float widthScale, float sourceDrop) {
        // Red stores billboard half-width; green stores the edge's distance
        // from the source's top plane. The motion shader restores white colour.
        int encodedWidth = Mth.clamp(Math.round(widthScale * 255.0F), 1, 255);
        int encodedDrop = Mth.clamp(Math.round(sourceDrop * 255.0F), 0, 255);
        builder.addVertex((float) x, (float) y, (float) z).setUv((float) u, (float) v)
                .setColor(encodedWidth, encodedDrop, 255, alpha).setLight(packedLight);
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
