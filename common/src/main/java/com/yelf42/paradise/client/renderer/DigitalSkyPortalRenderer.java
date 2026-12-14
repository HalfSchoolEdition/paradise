package com.yelf42.paradise.client.renderer;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.yelf42.paradise.blocks.DigitalSkyBlockEntity;
import com.yelf42.paradise.dimensions.settings.VisualSettings;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderBuffers;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.lwjgl.opengl.GL11;

import java.util.List;

/**
 * Per-frame sky and weather captures used by Digital Sky block faces.
 * World depth is snapshotted once before any portal batch is flushed.
 */
public final class DigitalSkyPortalRenderer {
    private static FrameContext frameContext;
    private static VisualSettings activeSettings;
    private static TextureTarget skyTarget;
    private static TextureTarget weatherTarget;
    private static int targetWidth = -1;
    private static int targetHeight = -1;
    private static int activeWeatherTexture;

    private DigitalSkyPortalRenderer() {}

    public static void beginFrame(LevelRenderer renderer, Camera camera, float partialTick,
                                  Matrix4f projectionMatrix) {
        frameContext = new FrameContext(renderer, camera, partialTick, new Matrix4f(projectionMatrix));
        activeWeatherTexture = 0;
    }

    public static VisualSettings activeSettings() {
        return activeSettings;
    }

    public static int activeWeatherTexture() {
        return activeWeatherTexture;
    }

    private static void ensureTargets(int width, int height) {
        if (skyTarget != null && width == targetWidth && height == targetHeight) return;

        destroyTargets();
        skyTarget = new TextureTarget(width, height, true, Minecraft.ON_OSX);
        weatherTarget = new TextureTarget(width, height, true, Minecraft.ON_OSX);
        targetWidth = width;
        targetHeight = height;
    }

    private static void destroyTargets() {
        if (skyTarget != null) skyTarget.destroyBuffers();
        if (weatherTarget != null) weatherTarget.destroyBuffers();
        skyTarget = null;
        weatherTarget = null;
        targetWidth = -1;
        targetHeight = -1;
    }

    public static int capture(VisualSettings settings) {
        Minecraft minecraft = Minecraft.getInstance();
        FrameContext context = frameContext;
        if (context == null || minecraft.level == null || minecraft.player == null) {
            activeWeatherTexture = 0;
            return skyTarget == null ? 0 : skyTarget.getColorTextureId();
        }

        int width = minecraft.getWindow().getWidth();
        int height = minecraft.getWindow().getHeight();
        if (width <= 0 || height <= 0) {
            activeWeatherTexture = 0;
            return 0;
        }

        ensureTargets(width, height);
        RenderTarget mainTarget = minecraft.getMainRenderTarget();

        try {
            skyTarget.bindWrite(true);
            RenderSystem.clearColor(0, 0, 0, 1);
            RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);

            activeSettings = settings;
            float renderDistance = minecraft.gameRenderer.getRenderDistance();
            Vec3 cameraPosition = context.camera.getPosition();
            boolean hasSpecialFog = minecraft.level.effects().isFoggyAt(
                    Mth.floor(cameraPosition.x), Mth.floor(cameraPosition.z))
                    || minecraft.gui.getBossOverlay().shouldCreateWorldFog();

            FogRenderer.setupColor(context.camera, context.partialTick, minecraft.level,
                    minecraft.options.getEffectiveRenderDistance(),
                    minecraft.gameRenderer.getDarkenWorldAmount(context.partialTick));
            FogRenderer.levelFogColor();
            FogRenderer.setupFog(context.camera, FogRenderer.FogMode.FOG_SKY,
                    renderDistance, hasSpecialFog, context.partialTick);

            Matrix4f skyFrustum = new Matrix4f();
            var modelViewStack = RenderSystem.getModelViewStack();
            modelViewStack.pushMatrix();
            try {
                modelViewStack.identity();
                RenderSystem.applyModelViewMatrix();
                RenderSystem.setShader(GameRenderer::getPositionShader);
                context.renderer.renderSky(
                        skyFrustum, context.projectionMatrix, context.partialTick,
                        context.camera, false,
                        () -> FogRenderer.setupFog(context.camera, FogRenderer.FogMode.FOG_SKY,
                                renderDistance, hasSpecialFog, context.partialTick)
                );

                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                RenderSystem.disableCull();
                var lowerSkyPose = new com.mojang.blaze3d.vertex.PoseStack();
                lowerSkyPose.mulPose(context.camera.rotation().conjugate(new Quaternionf()));
                ParadiseSkyRenderer.renderLowerSky(lowerSkyPose, context.partialTick,
                        minecraft.level, (float) cameraPosition.y, settings);
                RenderSystem.enableCull();
                RenderSystem.disableBlend();
            } finally {
                modelViewStack.popMatrix();
                RenderSystem.applyModelViewMatrix();
            }
        } finally {
            activeSettings = null;
            restoreWorldFog(minecraft, context);
            skyTarget.unbindWrite();
            mainTarget.bindWrite(true);
        }

        activeWeatherTexture = captureWeather(settings, context, width, height);
        return skyTarget.getColorTextureId();
    }

    /**
     * Clears every preset's target to prevent stale precipitation, then renders
     * rain into an isolated texture. The portal face provides the world-depth
     * test when that texture is composited, so geometry behind the aperture
     * cannot incorrectly occlude its sky contents.
     */
    private static int captureWeather(VisualSettings settings, FrameContext context,
                                      int width, int height) {
        weatherTarget.bindWrite(true);
        RenderSystem.depthMask(true);
        GL11.glColorMask(true, true, true, true);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.clearColor(0.0F, 0.0F, 0.0F, 0.0F);
        RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);

        try {
            var weatherSettings = settings.weatherSettings();
            if (weatherSettings.isEmpty()) {
                return weatherTarget.getColorTextureId();
            }

            Minecraft minecraft = Minecraft.getInstance();
            Vec3 cameraPosition = context.camera.getPosition();
            var modelViewStack = RenderSystem.getModelViewStack();
            modelViewStack.pushMatrix();
            try {
                modelViewStack.identity();
                RenderSystem.applyModelViewMatrix();
                captureApertureDepth(minecraft.level, context.camera,
                        context.camera.rotation().conjugate(new Quaternionf()));
                ParadiseWeatherRenderer.render(
                        minecraft.gameRenderer.lightTexture(), minecraft.level,
                        context.partialTick, cameraPosition.x, cameraPosition.y, cameraPosition.z,
                        weatherSettings.get(),
                        context.camera.rotation().conjugate(new Quaternionf()),
                        context.projectionMatrix
                );
            } finally {
                modelViewStack.popMatrix();
                RenderSystem.applyModelViewMatrix();
            }
        } finally {
            weatherTarget.unbindWrite();
            Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
            RenderSystem.clearColor(0.0F, 0.0F, 0.0F, 1.0F);
        }

        return weatherTarget.getColorTextureId();
    }

    /**
     * Builds a screen-space depth mask from the actual exposed faces of loaded
     * Digital Sky blocks. The nearest face wins at each pixel through the
     * ordinary depth test. Captured rain then uses GL_GREATER, retaining only
     * fragments behind that nearest aperture face.
     */
    private static void captureApertureDepth(ClientLevel level, Camera camera, Quaternionf viewRotation) {
        Minecraft minecraft = Minecraft.getInstance();
        Vec3 cameraPosition = camera.getPosition();
        int renderDistance = minecraft.options.getEffectiveRenderDistance();
        int centerChunkX = Mth.floor(cameraPosition.x) >> 4;
        int centerChunkZ = Mth.floor(cameraPosition.z) >> 4;

        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.disableCull();
        GL11.glColorMask(false, false, false, false);
        RenderSystem.setShader(GameRenderer::getPositionShader);

        BufferBuilder builder = null;
        try {
            for (int chunkX = centerChunkX - renderDistance; chunkX <= centerChunkX + renderDistance; chunkX++) {
                for (int chunkZ = centerChunkZ - renderDistance; chunkZ <= centerChunkZ + renderDistance; chunkZ++) {
                    LevelChunk chunk = level.getChunkSource().getChunk(chunkX, chunkZ, false);
                    if (chunk == null) continue;

                    for (var blockEntity : chunk.getBlockEntities().values()) {
                        if (!(blockEntity instanceof DigitalSkyBlockEntity skyBlock) || skyBlock.isRemoved()) continue;
                        BlockPos pos = skyBlock.getBlockPos();
                        var state = skyBlock.getBlockState();

                        for (Direction direction : Direction.values()) {
                            if (!Block.shouldRenderFace(state, level, pos, direction, pos.relative(direction))) continue;
                            if (builder == null) {
                                builder = Tesselator.getInstance().begin(
                                        VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
                            }
                            addApertureFace(builder, pos, direction, cameraPosition, viewRotation);
                        }
                    }
                }
            }

            if (builder != null) {
                BufferUploader.drawWithShader(builder.buildOrThrow());
            }
        } finally {
            GL11.glColorMask(true, true, true, true);
            RenderSystem.depthMask(false);
            RenderSystem.depthFunc(GL11.GL_GREATER);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
        }
    }

    private static void addApertureFace(BufferBuilder builder, BlockPos pos, Direction direction,
                                        Vec3 cameraPosition, Quaternionf viewRotation) {
        float[][] vertices = switch (direction) {
            case SOUTH -> new float[][]{{0,0,1},{1,0,1},{1,1,1},{0,1,1}};
            case NORTH -> new float[][]{{1,0,0},{0,0,0},{0,1,0},{1,1,0}};
            case EAST  -> new float[][]{{1,0,1},{1,0,0},{1,1,0},{1,1,1}};
            case WEST  -> new float[][]{{0,0,0},{0,0,1},{0,1,1},{0,1,0}};
            case UP    -> new float[][]{{0,1,1},{1,1,1},{1,1,0},{0,1,0}};
            case DOWN  -> new float[][]{{0,0,0},{1,0,0},{1,0,1},{0,0,1}};
        };

        for (float[] vertex : vertices) {
            org.joml.Vector3f relative = new org.joml.Vector3f(
                    (float) (pos.getX() + vertex[0] - cameraPosition.x),
                    (float) (pos.getY() + vertex[1] - cameraPosition.y),
                    (float) (pos.getZ() + vertex[2] - cameraPosition.z));
            viewRotation.transform(relative);
            builder.addVertex(relative.x, relative.y, relative.z);
        }
    }

    private static void restoreWorldFog(Minecraft minecraft, FrameContext context) {
        if (minecraft.level == null) return;
        float renderDistance = minecraft.gameRenderer.getRenderDistance();
        Vec3 cameraPosition = context.camera.getPosition();
        boolean hasSpecialFog = minecraft.level.effects().isFoggyAt(
                Mth.floor(cameraPosition.x), Mth.floor(cameraPosition.z))
                || minecraft.gui.getBossOverlay().shouldCreateWorldFog();

        FogRenderer.setupColor(context.camera, context.partialTick, minecraft.level,
                minecraft.options.getEffectiveRenderDistance(),
                minecraft.gameRenderer.getDarkenWorldAmount(context.partialTick));
        FogRenderer.levelFogColor();
        FogRenderer.setupFog(context.camera, FogRenderer.FogMode.FOG_SKY,
                renderDistance, hasSpecialFog, context.partialTick);
    }

    public static void endFrame(RenderBuffers renderBuffers) {
        List<net.minecraft.client.renderer.RenderType> portalTypes =
                com.yelf42.paradise.client.ModRenderTypes.takeDigitalSkyPortalTypes();
        try {
            if (!portalTypes.isEmpty()) {
                Minecraft minecraft = Minecraft.getInstance();
                int width = minecraft.getWindow().getWidth();
                int height = minecraft.getWindow().getHeight();
                if (width > 0 && height > 0 && minecraft.level != null) {
                    ensureTargets(width, height);
                    for (var renderType : portalTypes) {
                        renderBuffers.bufferSource().endBatch(renderType);
                    }
                }
            }
        } finally {
            frameContext = null;
            activeSettings = null;
        }
    }

    private record FrameContext(LevelRenderer renderer, Camera camera, float partialTick,
                                Matrix4f projectionMatrix) {}
}
