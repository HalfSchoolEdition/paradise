package com.yelf42.paradise.mixin;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.yelf42.paradise.Paradise;
import com.yelf42.paradise.client.ModRenderTypes;
import com.yelf42.paradise.client.renderer.ParadiseSkyRenderer;
import com.yelf42.paradise.client.renderer.DigitalSkyPortalRenderer;
import com.yelf42.paradise.client.renderer.ParadiseWeatherRenderer;
import com.yelf42.paradise.blocks.DigitalSkyBlockEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.core.Direction;
import net.minecraft.world.level.chunk.LevelChunk;
import com.yelf42.paradise.dimensions.settings.*;
import com.yelf42.paradise.registry.ModItems;
import com.yelf42.paradise.util.ParadiseDimensionUtil;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.*;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.Math;
import java.util.ArrayList;
import java.util.List;
import java.util.HashSet;
import java.util.Set;

@Mixin(LevelRenderer.class)
public class LevelRendererMixin {

    @Shadow
    private ClientLevel level;
    @Shadow
    private VertexBuffer starBuffer;
    @Final
    @Shadow
    private Minecraft minecraft;
    @Final
    @Shadow
    private static ResourceLocation FORCEFIELD_LOCATION;

    @Final
    @Shadow
    private RenderBuffers renderBuffers;
    @Shadow
    private Frustum cullingFrustum;

    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void shaderUniforms(DeltaTracker deltaTracker, boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer, LightTexture lightTexture, Matrix4f frustumMatrix, Matrix4f projectionMatrix, CallbackInfo ci) {
        float time = (float) level.getGameTime() / 20.0f;

        if (ModRenderTypes.hologramShader != null) {
            Uniform gameTime = ModRenderTypes.hologramShader.getUniform("GameTime");
            if (gameTime != null) gameTime.set(time);
        }

        if (ModRenderTypes.digitalTeleportShader != null) {
            Uniform gameTime2 = ModRenderTypes.digitalTeleportShader.getUniform("GameTime");
            if (gameTime2 != null) gameTime2.set(time);
        }

        if (ModRenderTypes.watcherShader != null) {
            Uniform gameTime3 = ModRenderTypes.watcherShader.getUniform("GameTime");
            if (gameTime3 != null) gameTime3.set(time);
        }

        DigitalSkyPortalRenderer.beginFrame((LevelRenderer)(Object)this, camera,
                deltaTracker.getGameTimeDeltaPartialTick(false), projectionMatrix);
    }

    @Unique
    private static final ResourceLocation PIXELIZE_TEXTURE_STAND_IN = Paradise.identifier("textures/environment/white.png");
    @Unique
    private static final List<Vector4f> CLIP_BUFFER = new ArrayList<>(16);
    @Unique
    private static final Vector4f[] CORNER_BUFFER = {
            new Vector4f(),new Vector4f(), new Vector4f(),new Vector4f(),
            new Vector4f(),new Vector4f(), new Vector4f(),new Vector4f()
    };
    @Unique
    private static final int[][] AABB_FACES = {
            {0,1,3,2},{4,5,7,6},{0,1,5,4},{2,3,7,6},{0,2,6,4},{1,3,7,5}
    };
    @Unique
    private static final float[][] CLIP_PLANES = {
            { 1,  0,  0,  1},
            {-1,  0,  0,  1},
            { 0,  1,  0,  1},
            { 0, -1,  0,  1},
            { 0,  0,  1,  1},
            { 0,  0, -1,  1},
    };

    @Inject(method = "renderLevel", at = @At("TAIL"))
    private void renderPixelizeQuads(DeltaTracker deltaTracker, boolean renderBlockOutline,
                                     Camera camera, GameRenderer gameRenderer, LightTexture lightTexture,
                                     Matrix4f frustumMatrix, Matrix4f projectionMatrix, CallbackInfo ci) {

        if (!ParadiseDimensionUtil.isParadiseDimension(level)) return;
        if (ModRenderTypes.pixelizeShader == null) return;

        MultiBufferSource.BufferSource bufferSource = this.renderBuffers.bufferSource();
        Matrix4f viewProj = new Matrix4f(projectionMatrix).mul(frustumMatrix);
        Minecraft mc = Minecraft.getInstance();
        Vec3 camPos = camera.getPosition();
        float partialTick = deltaTracker.getGameTimeDeltaPartialTick(false);
        RenderType renderType = ModRenderTypes.PIXELIZE.apply(PIXELIZE_TEXTURE_STAND_IN);

        for (Entity entity : this.level.entitiesForRendering()) {
            if (!cullingFrustum.isVisible(entity.getBoundingBox())) continue;
            if (entity == mc.player && mc.options.getCameraType().isFirstPerson()) continue;
            if (!(entity instanceof LivingEntity living)) continue;

            ItemStack offhand = living.getItemBySlot(EquipmentSlot.OFFHAND);
            ItemStack mainhand = living.getItemBySlot(EquipmentSlot.MAINHAND);
            if (!mainhand.is(ModItems.SCRAMBLER) && !offhand.is(ModItems.SCRAMBLER)) continue;

            AABB box = entity.getBoundingBox().inflate(0.3, 0.3, 0.3);
            double dx = Mth.lerp(partialTick, entity.xOld, entity.getX()) - entity.getX();
            double dy = Mth.lerp(partialTick, entity.yOld, entity.getY()) - entity.getY();
            double dz = Mth.lerp(partialTick, entity.zOld, entity.getZ()) - entity.getZ();

            CORNER_BUFFER[0].set((float)(box.minX+dx-camPos.x), (float)(box.minY+dy-camPos.y), (float)(box.minZ+dz-camPos.z), 1f);
            CORNER_BUFFER[1].set((float)(box.maxX+dx-camPos.x), (float)(box.minY+dy-camPos.y), (float)(box.minZ+dz-camPos.z), 1f);
            CORNER_BUFFER[2].set((float)(box.minX+dx-camPos.x), (float)(box.maxY+dy-camPos.y), (float)(box.minZ+dz-camPos.z), 1f);
            CORNER_BUFFER[3].set((float)(box.maxX+dx-camPos.x), (float)(box.maxY+dy-camPos.y), (float)(box.minZ+dz-camPos.z), 1f);
            CORNER_BUFFER[4].set((float)(box.minX+dx-camPos.x), (float)(box.minY+dy-camPos.y), (float)(box.maxZ+dz-camPos.z), 1f);
            CORNER_BUFFER[5].set((float)(box.maxX+dx-camPos.x), (float)(box.minY+dy-camPos.y), (float)(box.maxZ+dz-camPos.z), 1f);
            CORNER_BUFFER[6].set((float)(box.minX+dx-camPos.x), (float)(box.maxY+dy-camPos.y), (float)(box.maxZ+dz-camPos.z), 1f);
            CORNER_BUFFER[7].set((float)(box.maxX+dx-camPos.x), (float)(box.maxY+dy-camPos.y), (float)(box.maxZ+dz-camPos.z), 1f);

            for (Vector4f v : CORNER_BUFFER) viewProj.transform(v);

            float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE;
            float maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
            boolean anyValid = false;

            for (int[] face : AABB_FACES) {
                CLIP_BUFFER.clear();
                for (int idx : face) CLIP_BUFFER.add(CORNER_BUFFER[idx]);

                List<Vector4f> clipped = paradise$clipPolygon(CLIP_BUFFER);

                for (Vector4f v : clipped) {
                    if (v.w <= 0) continue;
                    float sx = v.x / v.w;
                    float sy = v.y / v.w;

                    minX = Math.min(minX, Math.max(-1f, sx));
                    minY = Math.min(minY, Math.max(-1f, sy));
                    maxX = Math.max(maxX, Math.min(1f, sx));
                    maxY = Math.max(maxY, Math.min(1f, sy));
                    anyValid = true;
                }
            }

            if (!anyValid) continue;
            if (minX > maxX || minY > maxY) continue;

            PoseStack poseStack = new PoseStack();
            PoseStack.Pose lastPose = poseStack.last();
            Matrix4f mat = lastPose.pose();

            float quadWidth  = maxX - minX;
            float quadHeight = maxY - minY;
            int encodedWidth  = (int)((quadWidth  / 2f) * 255);
            int encodedHeight = (int)((quadHeight / 2f) * 255);

            float threshold = 0.001f;
            int edgeMask = (minX > -1f + threshold ? 1 : 0)
                    | (maxX <  1f - threshold ? 2 : 0)
                    | (minY > -1f + threshold ? 4 : 0)
                    | (maxY <  1f - threshold ? 8 : 0);

            Window window = Minecraft.getInstance().getWindow();
            int screenMinX = (int)((minX * 0.5f + 0.5f) * window.getWidth());
            int screenMinY = (int)((minY * 0.5f + 0.5f) * window.getHeight());
            int screenMaxX = (int)((maxX * 0.5f + 0.5f) * window.getWidth());
            int screenMaxY = (int)((maxY * 0.5f + 0.5f) * window.getHeight());

            //Paradise.LOGGER.info("minX: {}, maxX: {}, minY: {}, maxY: {}, edgeMask: {}", minX, maxX, minY, maxY, edgeMask);
            //Paradise.LOGGER.info("quadW: {}, quadH: {}, encodedW: {}, encodedH: {}", quadWidth, quadHeight, encodedWidth, encodedHeight);

            VertexConsumer consumer = bufferSource.getBuffer(renderType);
            consumer.addVertex(mat, minX, minY, 0.0f).setColor(encodedWidth, encodedHeight, edgeMask, 0).setUv(0f, 1f).setUv1(screenMinX, screenMinY).setUv2(screenMaxX, screenMaxY).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(lastPose, 0, 1, 0);
            consumer.addVertex(mat, minX, maxY, 0.0f).setColor(encodedWidth, encodedHeight, edgeMask, 0).setUv(0f, 0f).setUv1(screenMinX, screenMinY).setUv2(screenMaxX, screenMaxY).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(lastPose, 0, 1, 0);
            consumer.addVertex(mat, maxX, maxY, 0.0f).setColor(encodedWidth, encodedHeight, edgeMask, 0).setUv(1f, 0f).setUv1(screenMinX, screenMinY).setUv2(screenMaxX, screenMaxY).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(lastPose, 0, 1, 0);
            consumer.addVertex(mat, maxX, minY, 0.0f).setColor(encodedWidth, encodedHeight, edgeMask, 0).setUv(1f, 1f).setUv1(screenMinX, screenMinY).setUv2(screenMaxX, screenMaxY).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(lastPose, 0, 1, 0);

            bufferSource.endBatch(renderType);
        }
    }

    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void paradise$flushDigitalSkyPortals(DeltaTracker deltaTracker, boolean renderBlockOutline,
                                                 Camera camera, GameRenderer gameRenderer, LightTexture lightTexture,
                                                 Matrix4f frustumMatrix, Matrix4f projectionMatrix, CallbackInfo ci) {
        DigitalSkyPortalRenderer.endFrame(this.renderBuffers);
    }

    @Unique
    private static List<Vector4f> paradise$clipPolygon(List<Vector4f> verts) {
        List<Vector4f> current = verts;
        for (float[] plane : CLIP_PLANES) {
            current = paradise$clipAgainstPlane(current, plane);
            if (current.isEmpty()) return current;
        }
        return current;
    }

    @Unique
    private static List<Vector4f> paradise$clipAgainstPlane(List<Vector4f> verts, float[] plane) {
        if (verts.isEmpty()) return verts;
        List<Vector4f> result = new ArrayList<>();

        for (int i = 0; i < verts.size(); i++) {
            Vector4f a = verts.get(i);
            Vector4f b = verts.get((i + 1) % verts.size());

            float da = plane[0]*a.x + plane[1]*a.y + plane[2]*a.z + plane[3]*a.w;
            float db = plane[0]*b.x + plane[1]*b.y + plane[2]*b.z + plane[3]*b.w;

            if (da >= 0) result.add(a);

            if ((da >= 0) != (db >= 0)) {
                float t = da / (da - db);
                result.add(new Vector4f(
                        a.x + t * (b.x - a.x),
                        a.y + t * (b.y - a.y),
                        a.z + t * (b.z - a.z),
                        a.w + t * (b.w - a.w)
                ));
            }
        }
        return result;
    }

    @Inject(method = "renderSnowAndRain", at = @At("HEAD"), cancellable = true)
    private void paradise$renderWeather(LightTexture lightTexture, float partialTick, double cameraX, double cameraY, double cameraZ, CallbackInfo ci) {
        if (level == null) {
            return;
        }

        ParadiseDimensionSettings dimensionSettings = ParadiseDimensionUtil.getSettings(level);
        // Continue the same world-grid rain columns below exposed Digital Sky blocks.
        paradise$renderSkyBlockRainContinuations(lightTexture, partialTick, cameraX, cameraY, cameraZ, dimensionSettings);

        VisualSettings blockSettings = DigitalSkyPortalRenderer.activeSettings();
        if (dimensionSettings == null && blockSettings == null) {
            return;
        }

        ci.cancel();

        var weatherSettings = blockSettings != null
                ? blockSettings.weatherSettings()
                : dimensionSettings.visualSettings().weatherSettings();

        weatherSettings.ifPresent(weather ->
                ParadiseWeatherRenderer.render(lightTexture, level, partialTick, cameraX, cameraY, cameraZ, weather)
        );
    }

    @Unique
    private void paradise$renderSkyBlockRainContinuations(LightTexture lightTexture, float partialTick,
                                                 double cameraX, double cameraY, double cameraZ,
                                                 ParadiseDimensionSettings dimensionSettings) {
        Set<Long> emittedColumns = new HashSet<>();
        int minChunkX = Mth.floor((cameraX - 32.0D) / 16.0D);
        int maxChunkX = Mth.floor((cameraX + 32.0D) / 16.0D);
        int minChunkZ = Mth.floor((cameraZ - 32.0D) / 16.0D);
        int maxChunkZ = Mth.floor((cameraZ + 32.0D) / 16.0D);

        for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                LevelChunk chunk = level.getChunkSource().getChunk(chunkX, chunkZ, false);
                if (chunk == null) continue;

                for (var blockEntity : chunk.getBlockEntities().values()) {
                    if (!(blockEntity instanceof DigitalSkyBlockEntity skyBlock) || skyBlock.isRemoved()) continue;

                    var pos = skyBlock.getBlockPos();
                    VisualSettings settings = skyBlock.getVisualSettings();
                    if (settings == null && dimensionSettings != null) {
                        settings = dimensionSettings.visualSettings();
                    }
                    if (settings == null) continue;

                    settings.weatherSettings().ifPresent(weather -> {
                        // The underside and side faces are independent openings.
                        // A covered underside must not suppress precipitation escaping
                        // through an exposed side.
                        if (Block.shouldRenderFace(skyBlock.getBlockState(), level,
                                pos, Direction.DOWN, pos.below())) {
                            paradise$emitSkyBlockWeatherFace(lightTexture, partialTick,
                                    cameraX, cameraY, cameraZ, pos, weather, Direction.DOWN, emittedColumns);
                        }

                        // Wind-driven precipitation can also escape through the
                        // side it is travelling toward. Keep the other sides closed.
                        Vec2f fall = weather.fallDirection();
                        for (Direction face : new Direction[]{Direction.NORTH, Direction.SOUTH,
                                Direction.WEST, Direction.EAST}) {
                            double outward = fall.x() * face.getStepX() + fall.y() * face.getStepZ();
                            if (outward <= 0.001D) continue;
                            if (!Block.shouldRenderFace(skyBlock.getBlockState(), level,
                                    pos, face, pos.relative(face))) continue;
                            paradise$emitSkyBlockWeatherFace(lightTexture, partialTick,
                                    cameraX, cameraY, cameraZ, pos, weather, face, emittedColumns);
                        }
                    });
                }
            }
        }
    }

    @Unique
    private void paradise$emitSkyBlockWeatherFace(LightTexture lightTexture, float partialTick,
                                                   double cameraX, double cameraY, double cameraZ,
                                                   net.minecraft.core.BlockPos pos,
                                                   WeatherSettings weather, Direction face,
                                                   Set<Long> emittedColumns) {
        long columnKey = ParadiseWeatherRenderer.getSkyBlockColumnKey(pos, weather, face);
        if (emittedColumns.add(columnKey)) {
            ParadiseWeatherRenderer.renderSkyBlockContinuation(lightTexture, level, partialTick,
                    cameraX, cameraY, cameraZ, pos, weather, face);
        }
    }

    @Inject(method = "renderSky", at = @At("HEAD"), cancellable = true)
    private void onRenderSky(Matrix4f frustumMatrix, Matrix4f projectionMatrix, float partialTick, Camera camera, boolean isFoggy, Runnable skyFogSetup, CallbackInfo ci) {
        if (!ParadiseDimensionUtil.isParadiseDimension(level)) return;
        skyFogSetup.run();
        ci.cancel();

        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);

        PoseStack poseStack = new PoseStack();
        poseStack.mulPose(camera.rotation().conjugate(new Quaternionf()));

        VisualSettings settings = DigitalSkyPortalRenderer.activeSettings();
        if (settings == null) {
            settings = ParadiseDimensionUtil.getSettings(level).visualSettings();
        }

        var backgroundColor = settings.fogSettings()
                .map(FogSettings::color)
                .orElse(settings.skySettings().skyColor());

        RenderSystem.clearColor(
                backgroundColor.r(),
                backgroundColor.g(),
                backgroundColor.b(),
                backgroundColor.a()
        );
        RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT, Minecraft.ON_OSX);

        Vec2f scrollDirection = settings.skySettings().scrollDirection();
        if (settings.skySettings().skyType() == SkyType.FISH) {
            float rotation = Vec2f.getYRotation(scrollDirection);
            poseStack.mulPose(new Quaternionf().rotateY(rotation));

            float cos = Mth.cos(rotation);
            float sin = Mth.sin(rotation);
            scrollDirection = new Vec2f(scrollDirection.x() * cos - scrollDirection.y() * sin, scrollDirection.x() * sin + scrollDirection.y() * cos);
        }

        if (settings.skySettings().skyType().getTexture() != null) {
            ParadiseSkyRenderer.renderFadingTexture(poseStack, partialTick, level, 48, false, 1.0f, settings.skySettings().skyType().getTexture(), scrollDirection, settings.fogSettings().isPresent());
        }

        ParadiseSkyRenderer.renderCelestialBodies(poseStack, settings);

        if (settings.skySettings().skyType() == SkyType.STARRY) {
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            this.starBuffer.bind();
            this.starBuffer.drawWithShader(poseStack.last().pose(), projectionMatrix, GameRenderer.getPositionShader());
            VertexBuffer.unbind();

            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        }


        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.clearColor(0.0f, 0.0f, 0.0f, 1.0f);

    }

    @Inject(method = "renderClouds", at = @At("HEAD"), cancellable = true)
    private void onRenderClouds(PoseStack poseStack, Matrix4f frustumMatrix, Matrix4f projectionMatrix, float partialTick, double camX, double camY, double camZ, CallbackInfo ci) {
        if (ParadiseDimensionUtil.isParadiseDimension(level)) {
            ci.cancel();
        }
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/LevelRenderer;renderSectionLayer(Lnet/minecraft/client/renderer/RenderType;DDDLorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V",
                    ordinal = 0))
    private void onAfterSolidChunks(DeltaTracker deltaTracker, boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer, LightTexture lightTexture, Matrix4f frustumMatrix, Matrix4f projectionMatrix, CallbackInfo ci) {

        if (level == null) return;

        if (ParadiseDimensionUtil.isParadiseDimension(level)) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableCull();

            PoseStack groundPose = new PoseStack();
            groundPose.mulPose(camera.rotation().conjugate(new Quaternionf()));
            float groundY = (float)(0.0 - camera.getPosition().y);
            float partialTick = deltaTracker.getGameTimeDeltaPartialTick(false);

            VisualSettings settings = ParadiseDimensionUtil.getSettings(level).visualSettings();

            Color4f skyColor = settings.fogSettings()
                    .map(FogSettings::color)
                    .orElse(settings.skySettings().skyColor());
            ParadiseSkyRenderer.renderSolidQuad(groundPose, groundY + 0.98F, skyColor, skyColor.darken(), settings.fogSettings());

            Vec2f scrollDirection = settings.skySettings().scrollDirection();
            if (settings.skySettings().skyType() == SkyType.FISH) {
                float rotation = Vec2f.getYRotation(scrollDirection);
                groundPose.mulPose(new Quaternionf().rotateY(rotation));

                float cos = Mth.cos(rotation);
                float sin = Mth.sin(rotation);
                scrollDirection = new Vec2f(scrollDirection.x() * cos - scrollDirection.y() * sin, scrollDirection.x() * sin + scrollDirection.y() * cos);
            }

            if (settings.skySettings().skyType().getTexture() != null) {

                RenderSystem.disableDepthTest();
                ParadiseSkyRenderer.renderFadingTexture(groundPose, partialTick, level, groundY, true, 0.7F, settings.skySettings().skyType().getTexture(), scrollDirection, settings.fogSettings().isPresent());
                RenderSystem.enableDepthTest();

            } else if (settings.skySettings().skyType() == SkyType.STARRY) {

                RenderSystem.depthMask(false);
                RenderSystem.depthFunc(GL11.GL_GEQUAL);
                RenderSystem.setShaderColor(0.8f, 0.8f, 0.8f, 0.8f);
                RenderSystem.enablePolygonOffset();
                RenderSystem.polygonOffset(1.0f, 1_000_000.0f);

                this.starBuffer.bind();
                this.starBuffer.drawWithShader(
                        new Matrix4f(groundPose.last().pose()).negateY(),
                        projectionMatrix,
                        GameRenderer.getPositionShader()
                );
                VertexBuffer.unbind();

                RenderSystem.setShaderColor(1f, 1f, 1f, 1f);

                RenderSystem.disablePolygonOffset();
                RenderSystem.polygonOffset(0f, 0f);
                RenderSystem.depthFunc(GL11.GL_LEQUAL);
                RenderSystem.depthMask(true);

            }

            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        }
    }

    @Unique
    private static boolean paradise$shouldHideSkyElements(Camera camera, boolean isFoggy) {
        if (isFoggy) {
            return true;
        }

        FogType fogType = camera.getFluidInCamera();

        if (fogType == FogType.LAVA || fogType == FogType.POWDER_SNOW) {
            return true;
        }

        Entity entity = camera.getEntity();

        return entity instanceof LivingEntity living
                && (living.hasEffect(MobEffects.BLINDNESS)
                || living.hasEffect(MobEffects.DARKNESS));
    }

        @Inject(method = "renderWorldBorder", at = @At("HEAD"), cancellable = true)
    private void onRenderWorldBorder(Camera camera, CallbackInfo ci) {
        if (level == null) return;
        if (!ParadiseDimensionUtil.isParadiseDimension(level)) return;
        ci.cancel();

        WorldBorder border = this.level.getWorldBorder();
        double camX = camera.getPosition().x;
        double camY = camera.getPosition().y;
        double camZ = camera.getPosition().z;

        double range = 6.0;
        double height = 6.0;

        if (camX >= border.getMinX() + range &&
                camX <= border.getMaxX() - range &&
                camZ >= border.getMinZ() + range &&
                camZ <= border.getMaxZ() - range) return;

        float time = (float)(Util.getMillis() % 3000L) / 3000.0F;
        float minY = (float)(camY - height / 2.0);
        float maxY = (float)(camY + height / 2.0);
        float vMin = minY * 0.25f + time * 2.0f;
        float vMax = maxY * 0.25f + time * 2.0f;

        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ZERO);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, FORCEFIELD_LOCATION);
        RenderSystem.depthMask(Minecraft.useShaderTransparency());
        RenderSystem.disableCull();

        BufferBuilder buffer = Tesselator.getInstance().begin(
                VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);

        // +X wall — U from Z
        if (camX > border.getMaxX() - range) {
            double wallX = border.getMaxX();
            double z0 = Math.max(camZ - range, border.getMinZ());
            double z1 = Math.min(camZ + range, border.getMaxZ());
            for (double z = z0; z < z1; z++) {
                double zNext = Math.min(z + 1, z1);
                float alpha0 = wallAlpha(wallX, z,     camX, camZ, range);
                float alpha1 = wallAlpha(wallX, zNext, camX, camZ, range);
                float u0 = (float)(z * 0.25);
                float u1 = (float)(zNext * 0.25);
                addWallQuad(buffer, wallX, z, wallX, zNext, camX, camY, camZ, minY, maxY, u0, u1, vMin, vMax, alpha0, alpha1);
            }
        }

        // -X wall — U from Z
        if (camX < border.getMinX() + range) {
            double wallX = border.getMinX();
            double z0 = Math.max(camZ - range, border.getMinZ());
            double z1 = Math.min(camZ + range, border.getMaxZ());
            for (double z = z0; z < z1; z++) {
                double zNext = Math.min(z + 1, z1);
                float alpha0 = wallAlpha(wallX, z,     camX, camZ, range);
                float alpha1 = wallAlpha(wallX, zNext, camX, camZ, range);
                float u0 = (float)(z * 0.25);
                float u1 = (float)(zNext * 0.25);
                addWallQuad(buffer, wallX, z, wallX, zNext, camX, camY, camZ, minY, maxY, u0, u1, vMin, vMax, alpha0, alpha1);
            }
        }

        // +Z wall — U from X
        if (camZ > border.getMaxZ() - range) {
            double wallZ = border.getMaxZ();
            double x0 = Math.max(camX - range, border.getMinX());
            double x1 = Math.min(camX + range, border.getMaxX());
            for (double x = x0; x < x1; x++) {
                double xNext = Math.min(x + 1, x1);
                float alpha0 = wallAlpha(x,     wallZ, camX, camZ, range);
                float alpha1 = wallAlpha(xNext, wallZ, camX, camZ, range);
                float u0 = (float)(x * 0.25);
                float u1 = (float)(xNext * 0.25);
                addWallQuad(buffer, x, wallZ, xNext, wallZ, camX, camY, camZ, minY, maxY, u0, u1, vMin, vMax, alpha0, alpha1);
            }
        }

        // -Z wall — U from X
        if (camZ < border.getMinZ() + range) {
            double wallZ = border.getMinZ();
            double x0 = Math.max(camX - range, border.getMinX());
            double x1 = Math.min(camX + range, border.getMaxX());
            for (double x = x0; x < x1; x++) {
                double xNext = Math.min(x + 1, x1);
                float alpha0 = wallAlpha(x,     wallZ, camX, camZ, range);
                float alpha1 = wallAlpha(xNext, wallZ, camX, camZ, range);
                float u0 = (float)(x * 0.25);
                float u1 = (float)(xNext * 0.25);
                addWallQuad(buffer, x, wallZ, xNext, wallZ, camX, camY, camZ, minY, maxY, u0, u1, vMin, vMax, alpha0, alpha1);
            }
        }

        MeshData mesh = buffer.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);

        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.depthMask(true);
    }

    @Unique
    private static float wallAlpha(double x, double z, double camX, double camZ, double range) {
        double dx = x - camX;
        double dz = z - camZ;
        double dist = Math.sqrt(dx * dx + dz * dz);
        double t = 1.0 - (dist / range);
        t = Mth.clamp(t, 0.0, 1.0);
        return (float)(t * t * 0.8);
    }

    @Unique
    private static void addWallQuad(BufferBuilder buffer,
                                    double x1, double z1, double x2, double z2,
                                    double camX, double camY, double camZ,
                                    float minY, float maxY,
                                    float u1, float u2, float vMin, float vMax,
                                    float alpha1, float alpha2) {
        float r = 0.4f, g = 0.65f, b = 1.0f;
        buffer.addVertex((float)(x1-camX), minY-(float)camY, (float)(z1-camZ)).setUv(u1, vMin).setColor(r, g, b, alpha1);
        buffer.addVertex((float)(x2-camX), minY-(float)camY, (float)(z2-camZ)).setUv(u2, vMin).setColor(r, g, b, alpha2);
        buffer.addVertex((float)(x2-camX), maxY-(float)camY, (float)(z2-camZ)).setUv(u2, vMax).setColor(r, g, b, alpha2);
        buffer.addVertex((float)(x1-camX), maxY-(float)camY, (float)(z1-camZ)).setUv(u1, vMax).setColor(r, g, b, alpha1);
    }

}

