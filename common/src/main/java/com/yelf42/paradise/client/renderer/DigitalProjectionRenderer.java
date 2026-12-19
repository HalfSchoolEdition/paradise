package com.yelf42.paradise.client.renderer;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Quaternionf;
import org.lwjgl.opengl.GL11;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.yelf42.paradise.blocks.DigitalSkyBlockEntity;
import com.yelf42.paradise.client.ModRenderTypes;
import com.yelf42.paradise.client.renderer.blockentity.DigitalSkyBlockEntityRenderer;
import com.yelf42.paradise.dimensions.settings.VisualSettings;
import com.yelf42.paradise.dimensions.settings.WeatherSettings;
import com.yelf42.paradise.dimensions.settings.ParadiseVisualSettingsManager;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

public final class DigitalProjectionRenderer {
    private static FrameContext frameContext;

    private static TextureTarget skyRenderTarget;
    private static TextureTarget weatherRenderTarget;
    private static int renderTargetWidth = -1;
    private static int renderTargetHeight = -1;

    private DigitalProjectionRenderer() {}

    public static void beginFrame(LevelRenderer renderer, Camera camera, float partialTick,Matrix4f projectionMatrix, VertexBuffer starBuffer) {
        frameContext = new FrameContext(renderer, camera, partialTick, new Matrix4f(projectionMatrix), starBuffer);
    }

    // Make sure the current data is valid then cache it
    private static CaptureContext getCaptureContext() {
        Minecraft minecraft = Minecraft.getInstance();

        if (frameContext == null || minecraft.level == null || minecraft.player == null) {
            return null;
        }

        int width = minecraft.getWindow().getWidth();
        int height = minecraft.getWindow().getHeight();

        if (width <= 0 || height <= 0) {
            return null;
        }

        if (skyRenderTarget == null || weatherRenderTarget == null || width != renderTargetWidth || height != renderTargetHeight) {
            resetRenderTargets(width, height);
        }

        return new CaptureContext(minecraft, width, height);
    }

    private static void resetRenderTargets(int width, int height) {
        clearRenderTargets();

        skyRenderTarget = new TextureTarget(width, height, true, Minecraft.ON_OSX);
        weatherRenderTarget = new TextureTarget(width, height, true, Minecraft.ON_OSX);

        renderTargetWidth = width;
        renderTargetHeight = height;
    }

    private static void clearRenderTargets() {
        if (skyRenderTarget != null) skyRenderTarget.destroyBuffers();
        if (weatherRenderTarget != null) weatherRenderTarget.destroyBuffers();

        skyRenderTarget = null;
        weatherRenderTarget = null;

        renderTargetWidth = -1;
        renderTargetHeight = -1;
    }

    public static int captureSky(VisualSettings visualSettings) {
        CaptureContext captureContext = getCaptureContext();
        if (captureContext == null) return 0;

        RenderTarget mainRenderTarget = captureContext.minecraft.getMainRenderTarget();
        Matrix4fStack modelViewStack = RenderSystem.getModelViewStack();
        modelViewStack.pushMatrix();

        float renderDistance = captureContext.minecraft.gameRenderer.getRenderDistance();
        
        ClientLevel level = captureContext.minecraft.level;
        Vec3 cameraPosition = frameContext.camera.getPosition();
        Matrix4f skyFrustum = new Matrix4f();

        try {
            modelViewStack.identity();
            RenderSystem.applyModelViewMatrix();

            // Switch to our Sky Render Target
            skyRenderTarget.bindWrite(true);

            // Clear Render Target
            GL11.glColorMask(true, true, true, true);
            RenderSystem.depthMask(true);
            RenderSystem.clearColor(0, 0, 0, 1);
            RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);

            // Set the Visual Settings as the default
            ParadiseVisualSettingsManager.setOverrideVisualSettings(visualSettings);

            // Capture Sky Render
            Runnable setupSkyFog = () -> FogRenderer.setupFog(
                frameContext.camera,
                FogRenderer.FogMode.FOG_SKY,
                renderDistance,
                hasSpecialFog(captureContext),
                frameContext.partialTick
            );
            frameContext.renderer.renderSky(
                skyFrustum,
                frameContext.projectionMatrix,
                frameContext.partialTick,
                frameContext.camera,
                false,
                setupSkyFog
            );

            PoseStack groundPose = new PoseStack();
            groundPose.mulPose(frameContext.camera.rotation().conjugate(new Quaternionf()));
            float groundY = (float) -cameraPosition.y;

            ParadiseSkyRenderer.renderHorizon(
                groundPose,
                visualSettings,
                level,
                groundY,
                frameContext.partialTick,
                frameContext.projectionMatrix,
                frameContext.starBuffer
            );
        } finally {
            modelViewStack.popMatrix();
            RenderSystem.applyModelViewMatrix();

            // Clear the Visual Settings override
            ParadiseVisualSettingsManager.clearOverrideVisualSettings();

            // TODO (HALF): Do I need this?
            // restoreWorldFog(captureContext.minecraft, frameContext);

            // Switch back to Main Render Target
            skyRenderTarget.unbindWrite();
            mainRenderTarget.bindWrite(true);
        }

        return skyRenderTarget.getColorTextureId();
    }

    public static int captureWeather(VisualSettings visualSettings) {
        CaptureContext captureContext = getCaptureContext();
        if (captureContext == null) return 0;

        RenderTarget mainRenderTarget = captureContext.minecraft.getMainRenderTarget();
        Matrix4fStack modelViewStack = RenderSystem.getModelViewStack();
        modelViewStack.pushMatrix();

        ClientLevel level = captureContext.minecraft.level;
        Vec3 cameraPosition = frameContext.camera.getPosition();
        WeatherSettings weatherSettings = visualSettings.weatherSettings().orElse(null);
        LightTexture lightTexture = captureContext.minecraft.gameRenderer.lightTexture();
        Quaternionf cameraRotation = frameContext.camera.rotation().conjugate(new Quaternionf());

        try {
            modelViewStack.identity();
            RenderSystem.applyModelViewMatrix();

            // Switch to our Weather Render Target
            weatherRenderTarget.bindWrite(true);

            // Clear Render Target
            GL11.glColorMask(true, true, true, true);
            RenderSystem.depthMask(true);
            RenderSystem.clearColor(0, 0, 0, 0);
            RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);

            // If the capture has no weather just return an empty texture
            if (weatherSettings == null) return weatherRenderTarget.getColorTextureId();

            // Set the Visual Settings as the default
            ParadiseVisualSettingsManager.setOverrideVisualSettings(visualSettings);

            // Create a depth buffer from the nearby skyblocks
            // renderDigitalSkyDepth(captureContext);
            weatherRenderTarget.copyDepthFrom(mainRenderTarget);

            // Capture weather render
            ParadiseWeatherRenderer.render(
                    lightTexture,
                    level,
                    frameContext.partialTick,
                    cameraPosition.x,
                    cameraPosition.y,
                    cameraPosition.z,
                    weatherSettings,
                    true
            );
        } finally {
            modelViewStack.popMatrix();
            RenderSystem.applyModelViewMatrix();

            // Clear the Visual Settings override
            ParadiseVisualSettingsManager.clearOverrideVisualSettings();

            // Restore clear colour
            RenderSystem.clearColor(0, 0, 0, 1);

            // Switch back to Main Render Target
            weatherRenderTarget.unbindWrite();
            mainRenderTarget.bindWrite(true);
        }

        return weatherRenderTarget.getColorTextureId();
    }

    // private static void renderDigitalSkyDepth(CaptureContext captureContext) {
    //     ClientLevel level = captureContext.minecraft.level;
        
    //     Vec3 cameraPosition = frameContext.camera.getPosition();
    //     Quaternionf cameraRotation = frameContext.camera.rotation().conjugate(new Quaternionf());

    //     int renderDistance = ParadiseWeatherRenderer.RENDER_RADIUS;
    //     int renderDistanceSq = renderDistance * renderDistance;
    //     int chunkRenderDistance = Mth.ceil((double) renderDistance / SectionPos.SECTION_SIZE);

    //     int centerChunkX = SectionPos.blockToSectionCoord(Mth.floor(cameraPosition.x));
    //     int centerChunkZ = SectionPos.blockToSectionCoord(Mth.floor(cameraPosition.z));

    //     RenderSystem.enableDepthTest();
    //     RenderSystem.depthFunc(GL11.GL_LEQUAL);
    //     RenderSystem.depthMask(true);

    //     RenderSystem.disableBlend();
    //     RenderSystem.disableCull();

    //     GL11.glColorMask(false, false, false, false);

    //     RenderSystem.setShader(GameRenderer::getPositionShader);

    //     BufferBuilder buffer = null;

    //     try {
    //         // Go through all chunks within weather render distance
    //         for (int chunkX = centerChunkX - chunkRenderDistance; chunkX <= centerChunkX + chunkRenderDistance; chunkX++) {
    //             for (int chunkZ = centerChunkZ - chunkRenderDistance; chunkZ <= centerChunkZ + chunkRenderDistance; chunkZ++) {

    //                 // Check if the chunk is available
    //                 LevelChunk chunk = level.getChunkSource().getChunk(chunkX, chunkZ, false);
    //                 if (chunk != null) {

    //                     // Go through block entities and check if they are valid sky blocks
    //                     for (var blockEntity : chunk.getBlockEntities().values()) {
    //                         if (blockEntity instanceof DigitalSkyBlockEntity skyBlock && !skyBlock.isRemoved()) {
                                
    //                             // Check if the sky block is within the weather render distance
    //                             BlockPos pos = skyBlock.getBlockPos();
    //                             if (pos.distToCenterSqr(cameraPosition) <= renderDistanceSq) {

    //                                 // Check for all directions if the face should be rendered
    //                                 var state = skyBlock.getBlockState();
    //                                 for (Direction direction : Direction.values()) {
    //                                     if (Block.shouldRenderFace(state, level, pos, direction, pos.relative(direction))) {
                                            
    //                                         // Allocate a buffer if at least once sky block is found
    //                                         if (buffer == null) {
    //                                             buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
    //                                         }
                                            
    //                                         // Render the face into the depth buffer
    //                                         addDigitalSkyFace(buffer, pos, direction, cameraPosition, cameraRotation);
    //                                     }
    //                                 }
    //                             }
    //                         }
    //                     }
    //                 }
    //             }
    //         }

    //         if (buffer != null) {
    //             BufferUploader.drawWithShader(buffer.buildOrThrow());
    //         }
    //     } finally {
    //         GL11.glColorMask(true, true, true, true);

    //         RenderSystem.depthMask(false);
    //         RenderSystem.depthFunc(GL11.GL_GREATER);

    //         RenderSystem.enableDepthTest();
    //         RenderSystem.enableCull();
    //     }
    // }

    // private static void addDigitalSkyFace(BufferBuilder buffer, BlockPos pos, Direction direction, Vec3 cameraPosition, Quaternionf cameraRotation) {
    //     float[][] vertices = DigitalSkyBlockEntityRenderer.directionToFace(direction);
    //     float x = (float) (pos.getX() - cameraPosition.x);
    //     float y = (float) (pos.getY() - cameraPosition.y);
    //     float z = (float) (pos.getZ() - cameraPosition.z);

    //     Vector3f vertexPos = new Vector3f();
    //     for (float[] vertex : vertices) {
    //         vertexPos.set(x + vertex[0], y + vertex[1], z + vertex[2]);

    //         cameraRotation.transform(vertexPos);
    //         buffer.addVertex(vertexPos.x, vertexPos.y, vertexPos.z);
    //     }
    // }

    // private static void restoreWorldFog(Minecraft minecraft, FrameContext context) {
    //     if (minecraft.level == null) return;

    //     float renderDistance = minecraft.gameRenderer.getRenderDistance();
    //     Vec3 cameraPosition = frameContext.camera.getPosition();

    //     FogRenderer.setupColor(frameContext.camera, frameContext.partialTick, minecraft.level,
    //             minecraft.options.getEffectiveRenderDistance(),
    //             minecraft.gameRenderer.getDarkenWorldAmount(frameContext.partialTick));

    //     FogRenderer.levelFogColor();

    //     FogRenderer.setupFog(frameContext.camera, FogRenderer.FogMode.FOG_SKY,
    //             renderDistance, hasSpecialFog(), frameContext.partialTick);
    // }

    private static void endRenderBatches(RenderBuffers renderBuffers, List<RenderType> renderTypes) {
        for (var renderType : renderTypes) {
            renderBuffers.bufferSource().endBatch(renderType);
        }
    }

    public static void endFrame(RenderBuffers renderBuffers) {
        // List<RenderType> skyRenderTypes = ModRenderTypes.consumeDigitalProjectionSky();
        List<RenderType> weatherRenderTypes = ModRenderTypes.consumeDigitalProjectionWeather();

        try {
            // endRenderBatches(renderBuffers, skyRenderTypes);
            endRenderBatches(renderBuffers, weatherRenderTypes);
        } finally {
            frameContext = null;
            ParadiseVisualSettingsManager.clearOverrideVisualSettings();
        }
    }

    // I don't think this is needed but for consistency ill support it
    private static boolean hasSpecialFog(CaptureContext captureContext) {
        if (captureContext.minecraft.gui.getBossOverlay().shouldCreateWorldFog()) return true;

        Vec3 cameraPosition = frameContext.camera.getPosition();
        BlockPos blockPos = BlockPos.containing(cameraPosition);
        return captureContext.minecraft.level.effects().isFoggyAt(blockPos.getX(), blockPos.getZ());
    }

    private record FrameContext(
            LevelRenderer renderer,
            Camera camera,
            float partialTick,
            Matrix4f projectionMatrix,
            VertexBuffer starBuffer
    ) {}

    private record CaptureContext(
            Minecraft minecraft,
            int width,
            int height
    ) {}
}
