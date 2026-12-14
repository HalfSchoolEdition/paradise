package com.yelf42.paradise.client.renderer;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.yelf42.paradise.dimensions.settings.VisualSettings;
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
import org.lwjgl.opengl.GL30;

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
    private static TextureTarget worldDepthSnapshot;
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
        worldDepthSnapshot = new TextureTarget(width, height, true, Minecraft.ON_OSX);
        targetWidth = width;
        targetHeight = height;
    }

    private static void destroyTargets() {
        if (skyTarget != null) skyTarget.destroyBuffers();
        if (weatherTarget != null) weatherTarget.destroyBuffers();
        if (worldDepthSnapshot != null) worldDepthSnapshot.destroyBuffers();
        skyTarget = null;
        weatherTarget = null;
        worldDepthSnapshot = null;
        targetWidth = -1;
        targetHeight = -1;
    }

    /** Called once before the queued portal RenderTypes are flushed. */
    private static void snapshotWorldDepth(RenderTarget mainTarget, int width, int height) {
        ensureTargets(width, height);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, mainTarget.frameBufferId);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, worldDepthSnapshot.frameBufferId);
        GL30.glBlitFramebuffer(0, 0, width, height,
                0, 0, width, height, GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
        mainTarget.bindWrite(true);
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
     * rain against the immutable pre-portal depth snapshot when weather exists.
     */
    private static int captureWeather(VisualSettings settings, FrameContext context,
                                      int width, int height) {
        weatherTarget.bindWrite(true);
        RenderSystem.clearColor(0.0F, 0.0F, 0.0F, 0.0F);
        RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT, Minecraft.ON_OSX);

        try {
            var weatherSettings = settings.weatherSettings();
            if (weatherSettings.isEmpty()) {
                return weatherTarget.getColorTextureId();
            }

            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, worldDepthSnapshot.frameBufferId);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, weatherTarget.frameBufferId);
            GL30.glBlitFramebuffer(0, 0, width, height,
                    0, 0, width, height, GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
            weatherTarget.bindWrite(true);

            Minecraft minecraft = Minecraft.getInstance();
            Vec3 cameraPosition = context.camera.getPosition();
            var modelViewStack = RenderSystem.getModelViewStack();
            modelViewStack.pushMatrix();
            try {
                modelViewStack.identity();
                RenderSystem.applyModelViewMatrix();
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
                    // Snapshot once before any portal batch writes to main depth.
                    snapshotWorldDepth(minecraft.getMainRenderTarget(), width, height);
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
