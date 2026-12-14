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
import net.minecraft.client.renderer.LightTexture;
import com.yelf42.paradise.mixin.LevelRendererWeatherAccessor;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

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
    private static int targetWidth = -1;
    private static int targetHeight = -1;

    private DigitalSkyPortalRenderer() {}

    public static void beginFrame(LevelRenderer renderer, Camera camera, float partialTick,
                                  Matrix4f projectionMatrix) {
        frameContext = new FrameContext(renderer, camera, partialTick, new Matrix4f(projectionMatrix));
    }

    public static VisualSettings activeSettings() {
        return activeSettings;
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

            Matrix4f skyRotation = new Matrix4f().rotation(context.camera.rotation().conjugate(new Quaternionf()));
            var modelViewStack = RenderSystem.getModelViewStack();
            modelViewStack.pushMatrix();
            try {
                modelViewStack.set(skyRotation);
                RenderSystem.applyModelViewMatrix();
                RenderSystem.setShader(GameRenderer::getPositionShader);
                context.renderer.renderSky(
                        skyRotation,
                        context.projectionMatrix,
                        context.partialTick,
                        context.camera,
                        false,
                        () -> FogRenderer.setupFog(context.camera, FogRenderer.FogMode.FOG_SKY,
                                renderDistance, hasSpecialFog, context.partialTick)
                );
                RenderSystem.depthMask(false);
                ((LevelRendererWeatherAccessor)(Object)context.renderer).paradise$renderSnowAndRain(
                        minecraft.gameRenderer.lightTexture(),
                        context.partialTick,
                        cameraPosition.x, cameraPosition.y, cameraPosition.z
                );
                RenderSystem.depthMask(true);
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

        return target.getColorTextureId();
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
