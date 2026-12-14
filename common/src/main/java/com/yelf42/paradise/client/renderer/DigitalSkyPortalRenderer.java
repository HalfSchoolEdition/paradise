package com.yelf42.paradise.client.renderer;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.yelf42.paradise.dimensions.settings.VisualSettings;
import com.yelf42.paradise.client.renderer.ParadiseSkyRenderer;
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

import java.util.HashMap;
import java.util.Map;

/**
 * Per-frame context and off-screen sky capture used by Digital Sky block faces.
 *
 * Each settings value gets a separate RenderType. When that type is flushed,
 * this class renders the sky into a texture using that exact settings value.
 */
public final class DigitalSkyPortalRenderer {
    private static FrameContext frameContext;
    private static VisualSettings activeSettings;
    private static TextureTarget target;
    private static final Map<VisualSettings, TextureTarget> weatherTargets = new HashMap<>();
    private static int targetWidth = -1;
    private static int targetHeight = -1;
    private static int activeWeatherTexture;

    private DigitalSkyPortalRenderer() {}

    public static void beginFrame(LevelRenderer renderer, Camera camera, float partialTick,
                                  Matrix4f projectionMatrix) {
        frameContext = new FrameContext(renderer, camera, partialTick, new Matrix4f(projectionMatrix));
    }

    public static VisualSettings activeSettings() {
        return activeSettings;
    }

    /** Weather texture belonging to the most recently captured portal batch. */
    public static int activeWeatherTexture() {
        return activeWeatherTexture;
    }

    public static int capture(VisualSettings settings) {
        Minecraft minecraft = Minecraft.getInstance();
        FrameContext context = frameContext;
        if (context == null || minecraft.level == null || minecraft.player == null) {
            return target == null ? 0 : target.getColorTextureId();
        }

        int width = minecraft.getWindow().getWidth();
        int height = minecraft.getWindow().getHeight();
        if (width <= 0 || height <= 0) return 0;

        if (target == null || width != targetWidth || height != targetHeight) {
            if (target != null) target.destroyBuffers();
            for (TextureTarget weatherTarget : weatherTargets.values()) {
                weatherTarget.destroyBuffers();
            }
            weatherTargets.clear();
            target = new TextureTarget(width, height, true, Minecraft.ON_OSX);
            targetWidth = width;
            targetHeight = height;
        }

        RenderTarget mainTarget = minecraft.getMainRenderTarget();
        try {
            target.bindWrite(true);
            RenderSystem.clearColor(0, 0, 0, 1);
            RenderSystem.clear(16640, Minecraft.ON_OSX);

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

            // Paradise's renderSky mixin already applies the inverse camera
            // rotation to its sky geometry. Keep the global model-view matrix
            // neutral here so the camera orientation is applied exactly once.
            Matrix4f skyFrustum = new Matrix4f();
            var modelViewStack = RenderSystem.getModelViewStack();
            modelViewStack.pushMatrix();
            try {
                modelViewStack.identity();
                RenderSystem.applyModelViewMatrix();
                RenderSystem.setShader(GameRenderer::getPositionShader);
                context.renderer.renderSky(
                        skyFrustum,
                        context.projectionMatrix,
                        context.partialTick,
                        context.camera,
                        false,
                        () -> FogRenderer.setupFog(context.camera, FogRenderer.FogMode.FOG_SKY,
                                renderDistance, hasSpecialFog, context.partialTick)
                );

                // The lower horizon is emitted separately from renderSky() in the world renderer.
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                RenderSystem.disableCull();
                var lowerSkyPose = new com.mojang.blaze3d.vertex.PoseStack();
                lowerSkyPose.mulPose(context.camera.rotation().conjugate(new Quaternionf()));
                ParadiseSkyRenderer.renderLowerSky(
                        lowerSkyPose, context.partialTick, minecraft.level,
                        (float) cameraPosition.y, settings
                );

                // Precipitation belongs to the captured opening, not the surrounding
                // world. Drawing it into this target makes it visible only on the
                // Digital Sky block faces that sample this texture.
                settings.weatherSettings().ifPresent(weather ->
                        ParadiseWeatherRenderer.render(
                                minecraft.gameRenderer.lightTexture(),
                                minecraft.level,
                                context.partialTick,
                                cameraPosition.x, cameraPosition.y, cameraPosition.z,
                                weather,
                                context.camera.rotation().conjugate(new Quaternionf())
                        )
                );

                RenderSystem.enableCull();
                RenderSystem.disableBlend();
            } finally {
                modelViewStack.popMatrix();
                RenderSystem.applyModelViewMatrix();
            }
        } finally {
            activeSettings = null;
            restoreWorldFog(minecraft, context);
            target.unbindWrite();
            mainTarget.bindWrite(true);
        }

        activeWeatherTexture = captureWeather(settings, context, mainTarget, width, height);
        return target.getColorTextureId();
    }

    /**
     * Render the preset's rain as world-space geometry against a copy of the
     * opaque scene depth buffer. The resulting colour texture is composited
     * only by the portal face, so it cannot leak across the rest of the screen.
     */
    private static int captureWeather(VisualSettings settings, FrameContext context,
                                      RenderTarget mainTarget, int width, int height) {
        TextureTarget weatherTarget = weatherTargets.get(settings);
        if (weatherTarget == null) {
            weatherTarget = new TextureTarget(width, height, true, Minecraft.ON_OSX);
            weatherTargets.put(settings, weatherTarget);
        }

        weatherTarget.bindWrite(true);
        RenderSystem.clearColor(0.0F, 0.0F, 0.0F, 0.0F);
        RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT, Minecraft.ON_OSX);

        // Preserve the world depth as it existed before the portal surface is
        // drawn. Rain behind terrain or other opaque geometry then fails the
        // ordinary depth test, while rain in the portal's open view survives.
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, mainTarget.frameBufferId);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, weatherTarget.frameBufferId);
        GL30.glBlitFramebuffer(0, 0, width, height,
                0, 0, width, height, GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);

        weatherTarget.bindWrite(true);
        try {
            settings.weatherSettings().ifPresent(weather -> {
                Minecraft minecraft = Minecraft.getInstance();
                Vec3 cameraPosition = context.camera.getPosition();
                var modelViewStack = RenderSystem.getModelViewStack();
                modelViewStack.pushMatrix();
                try {
                    // Weather vertices are transformed from world-relative
                    // coordinates into camera space explicitly. Keep the
                    // model-view matrix neutral and retain the world's
                    // projection matrix.
                    modelViewStack.identity();
                    RenderSystem.applyModelViewMatrix();
                    ParadiseWeatherRenderer.render(
                            minecraft.gameRenderer.lightTexture(),
                            minecraft.level,
                            context.partialTick,
                            cameraPosition.x, cameraPosition.y, cameraPosition.z,
                            weather,
                            context.camera.rotation().conjugate(new Quaternionf())
                    );
                } finally {
                    modelViewStack.popMatrix();
                    RenderSystem.applyModelViewMatrix();
                }
            });
        } finally {
            weatherTarget.unbindWrite();
            mainTarget.bindWrite(true);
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
        try {
            for (var renderType : com.yelf42.paradise.client.ModRenderTypes.takeDigitalSkyPortalTypes()) {
                renderBuffers.bufferSource().endBatch(renderType);
            }
        } finally {
            frameContext = null;
            activeSettings = null;
        }
    }

    private record FrameContext(LevelRenderer renderer, Camera camera, float partialTick,
                                Matrix4f projectionMatrix) {}
}
