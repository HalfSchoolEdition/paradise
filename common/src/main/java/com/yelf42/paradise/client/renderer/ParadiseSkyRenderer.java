package com.yelf42.paradise.client.renderer;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.yelf42.paradise.dimensions.settings.*;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.lwjgl.opengl.GL11;

import java.util.Optional;
import java.util.function.Function;

public class ParadiseSkyRenderer {

    public static final float HORIZON_HEIGHT = 0.98F;

    private static final ResourceLocation SUN_TEXTURE = ResourceLocation.withDefaultNamespace("textures/environment/sun.png");
    private static final ResourceLocation MOON_TEXTURE = ResourceLocation.withDefaultNamespace("textures/environment/moon_phases.png");
    private static final float SUN_SIZE = 30.0F;
    private static final float MOON_SIZE = 20.0F;

    private static final Function<ResourceLocation, RenderType> FOGGED_SKY_TEXTURE = Util.memoize(FoggedSkyTextureState::create);

    public static void renderCelestialBodies(PoseStack poseStack, VisualSettings settings) {
        if (settings.skySettings().sunSettings().isEmpty() && settings.skySettings().moonSettings().isEmpty()) return;

        poseStack.pushPose();

        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);

        try {
            if (settings.skySettings().sunSettings().isPresent()) {
                SunSettings sunSettings = settings.skySettings().sunSettings().get();

                float sunDistance = sunSettings.sunDistance();
                float sunVisibility = settings.fogSettings().map(fog1 -> 1.0F - getFogFactor(sunDistance, fog1)).orElse(1.0F);
                Vec2f position = sunSettings.sunPosition();

                if (sunDistance >= 0.0F && sunVisibility > 0.0F) {
                    poseStack.pushPose();
                    poseStack.mulPose(getCelestialRotation(position));

                    renderTexturedQuad(poseStack.last().pose(), SUN_TEXTURE, SUN_SIZE, sunDistance, 0.0F, 0.0F, 1.0F, 1.0F, sunVisibility);

                    poseStack.popPose();
                }
            }

            if (settings.skySettings().moonSettings().isPresent()) {
                MoonSettings moonSettings = settings.skySettings().moonSettings().get();

                float moonDistance = moonSettings.moonDistance();
                float moonVisibility = settings.fogSettings().map(fog -> 1.0F - getFogFactor(moonDistance, fog)).orElse(1.0F);
                Vec2f position = moonSettings.moonPosition();
                int phase = moonSettings.moonPhase();

                if (moonDistance >= 0.0F && moonVisibility > 0.0F) {
                    poseStack.pushPose();
                    poseStack.mulPose(getCelestialRotation(position));

                    float minU = (phase % 4) / 4.0F;
                    float maxU = minU + 0.25F;
                    float minV = (phase >> 2) / 2.0F;
                    float maxV = minV + 0.5F;

                    renderTexturedQuad(poseStack.last().pose(), MOON_TEXTURE, MOON_SIZE, moonDistance, minU, minV, maxU, maxV, moonVisibility);

                    poseStack.popPose();
                }
            }
        } finally {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.defaultBlendFunc();
            poseStack.popPose();
        }
    }

    private static Quaternionf getCelestialRotation(Vec2f position) {
        float east = position.x();
        float south = position.y();

        if (!Float.isFinite(east) || !Float.isFinite(south)) {
            east = 0.0F;
            south = 0.0F;
        }

        double length = Math.hypot(east, south);
        if (length > 1.0) {
            east /= (float) length;
            south /= (float) length;
        }

        float up = (float) Math.sqrt(Math.max(0.0F, 1.0F - east * east - south * south));
        return new Quaternionf().rotationTo(0.0F, 1.0F, 0.0F, east, up, south);
    }

    private static void renderTexturedQuad(Matrix4f matrix, ResourceLocation texture, float size, float distance, float minU, float minV, float maxU, float maxV, float alpha) {
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha);

        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);

        builder.addVertex(matrix, -size, distance, -size).setUv(minU, minV);
        builder.addVertex(matrix, size, distance, -size).setUv(maxU, minV);
        builder.addVertex(matrix, size, distance, size).setUv(maxU, maxV);
        builder.addVertex(matrix, -size, distance, size).setUv(minU, maxV);

        BufferUploader.drawWithShader(builder.buildOrThrow());

        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    public static void renderFadingTexture(PoseStack poseStack, float partialTick, ClientLevel level, float y, boolean flipWinding, float alpha, ResourceLocation texture, Vec2f direction, boolean applyFog) {
        double gameTime = (double) level.getGameTime() + (double) partialTick;

        float s = 480.0F;
        int subdivisions = 16;
        float step = (s * 2.0F) / subdivisions;

        RenderType renderType = null;
        MultiBufferSource.BufferSource buffers = null;
        BufferBuilder directBuilder = null;

        VertexConsumer buffer;

        double scrollU = fract(gameTime * 0.00005D * direction.x());
        double scrollV = fract(gameTime * 0.00005D * direction.y());

        if (applyFog) {
            renderType = FOGGED_SKY_TEXTURE.apply(texture);
            buffers = Minecraft.getInstance().renderBuffers().bufferSource();
            buffer = buffers.getBuffer(renderType);
        } else {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();

            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, texture);

            directBuilder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);

            buffer = directBuilder;
        }

        Matrix4f pose = poseStack.last().pose();

        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        for (int xi = 0; xi < subdivisions; xi++) {
            for (int zi = 0; zi < subdivisions; zi++) {
                float x0 = -s + xi * step;
                float x1 = x0 + step;

                float z0 = -s + zi * step;
                float z1 = z0 + step;

                double u0 = x0 / (s * 2.0F) + scrollU;
                double u1 = x1 / (s * 2.0F) + scrollU;

                double v0 = z0 / (s * 2.0F) + scrollV;
                double v1 = z1 / (s * 2.0F) + scrollV;

                float a00 = edgeAlpha(x0, z0, s) * alpha;
                float a10 = edgeAlpha(x1, z0, s) * alpha;
                float a11 = edgeAlpha(x1, z1, s) * alpha;
                float a01 = edgeAlpha(x0, z1, s) * alpha;

                if (flipWinding) {
                    addTexturedVertex(buffer, pose, x0, y, z0, u0, v0, a00, applyFog);
                    addTexturedVertex(buffer, pose, x0, y, z1, u0, v1, a01, applyFog);
                    addTexturedVertex(buffer, pose, x1, y, z1, u1, v1, a11, applyFog);
                    addTexturedVertex(buffer, pose, x1, y, z0, u1, v0, a10, applyFog);
                } else {
                    addTexturedVertex(buffer, pose, x0, y, z0, u0, v0, a00, applyFog);
                    addTexturedVertex(buffer, pose, x1, y, z0, u1, v0, a10, applyFog);
                    addTexturedVertex(buffer, pose, x1, y, z1, u1, v1, a11, applyFog);
                    addTexturedVertex(buffer, pose, x0, y, z1, u0, v1, a01, applyFog);
                }
            }
        }

        if (applyFog) {
            buffers.endBatch(renderType);
        } else {
            BufferUploader.drawWithShader(directBuilder.buildOrThrow());
        }

        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    public static void renderHorizon(PoseStack poseStack, VisualSettings visualSettings, ClientLevel level, float groundY, float partialTick, Matrix4f projectionMatrix, VertexBuffer starBuffer) {
        SkySettings skySettings = visualSettings.skySettings();
        Vec2f scrollDirection = skySettings.scrollDirection();
        SkyType skyType = skySettings.skyType();

        Optional<FogSettings> fogSettings = visualSettings.fogSettings();
        Color4f skyColor = fogSettings.map(FogSettings::color).orElse(skySettings.skyColor());

        try {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableCull();

            renderSolidQuad(
                    poseStack,
                    groundY + HORIZON_HEIGHT,
                    skyColor,
                    skyColor.darken(),
                    fogSettings
            );

            if (skyType == SkyType.FISH) {
                float rotation = Vec2f.getYRotation(scrollDirection);
                poseStack.mulPose(new Quaternionf().rotateY(rotation));

                float cos = Mth.cos(rotation);
                float sin = Mth.sin(rotation);

                scrollDirection = new Vec2f(
                        scrollDirection.x() * cos - scrollDirection.y() * sin,
                        scrollDirection.x() * sin + scrollDirection.y() * cos
                );
            }

            if (skyType.getTexture() != null) {
                RenderSystem.disableDepthTest();

                renderFadingTexture(
                        poseStack,
                        partialTick,
                        level,
                        groundY,
                        true,
                        0.7F,
                        skyType.getTexture(),
                        scrollDirection,
                        fogSettings.isPresent()
                );
            } else if (skyType == SkyType.STARRY) {
                RenderSystem.enableDepthTest();
                RenderSystem.depthMask(false);
                RenderSystem.depthFunc(GL11.GL_GEQUAL);
                RenderSystem.setShaderColor(0.8F, 0.8F, 0.8F, 0.8F);

                RenderSystem.enablePolygonOffset();
                RenderSystem.polygonOffset(1.0F, 1_000_000.0F);

                // starBuffer.bind();
                // starBuffer.drawWithShader(
                //         new Matrix4f(poseStack.last().pose()).negateY(),
                //         projectionMatrix,
                //         GameRenderer.getPositionShader()
                // );

                VertexBuffer.unbind();
            }

        } finally {
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);

            RenderSystem.disablePolygonOffset();
            RenderSystem.polygonOffset(0F, 0F);

            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();

            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            RenderSystem.defaultBlendFunc();
        }
    }

    public static void renderSolidQuad(PoseStack poseStack, float y, Color4f skyColor, Color4f groundColor, Optional<FogSettings> fogSettings) {
        float s = 480.0F;
        int subdivisions = 16;
        float step = (s * 2.0F) / subdivisions;

        RenderSystem.polygonOffset(1.0F, 1.0F);
        RenderSystem.enablePolygonOffset();

        try {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

            BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

            Matrix4f pose = poseStack.last().pose();
            FogSettings fog = fogSettings.orElse(null);

            for (int xi = 0; xi < subdivisions; xi++) {
                for (int zi = 0; zi < subdivisions; zi++) {
                    float x0 = -s + xi * step;
                    float x1 = x0 + step;

                    float z0 = -s + zi * step;
                    float z1 = z0 + step;

                    int c00 = lerpSkyColor(x0, z0, s, skyColor, groundColor);
                    int c10 = lerpSkyColor(x1, z0, s, skyColor, groundColor);
                    int c11 = lerpSkyColor(x1, z1, s, skyColor, groundColor);
                    int c01 = lerpSkyColor(x0, z1, s, skyColor, groundColor);

                    if (fog != null) {
                        c00 = applyFog(c00, distance(x0, y, z0), fog);
                        c10 = applyFog(c10, distance(x1, y, z0), fog);
                        c11 = applyFog(c11, distance(x1, y, z1), fog);
                        c01 = applyFog(c01, distance(x0, y, z1), fog);
                    }

                    buffer.addVertex(pose, x0, y, z0).setColor(c00);
                    buffer.addVertex(pose, x0, y, z1).setColor(c01);
                    buffer.addVertex(pose, x1, y, z1).setColor(c11);
                    buffer.addVertex(pose, x1, y, z0).setColor(c10);
                }
            }

            BufferUploader.drawWithShader(buffer.buildOrThrow());
        } finally {
            RenderSystem.polygonOffset(0.0F, 0.0F);
            RenderSystem.disablePolygonOffset();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    public static float getFogFactor(float distance, FogSettings fog) {
        float range = fog.end() - fog.start();

        if (range <= 0.0F) {
            return distance >= fog.end() ? 1.0F : 0.0F;
        }

        float t = Mth.clamp((distance - fog.start()) / range, 0.0F, 1.0F);

        return t * t * (3.0F - 2.0F * t);
    }

    private static int applyFog(int argb, double distance, FogSettings fog) {
        float factor = getFogFactor((float) distance, fog);

        if (factor <= 0.0F) {
            return argb;
        }

        Color4f fogColor = fog.color();

        int alpha = (argb >>> 24) & 0xFF;

        float r = ((argb >>> 16) & 0xFF) / 255.0F;
        float g = ((argb >>> 8) & 0xFF) / 255.0F;
        float b = (argb & 0xFF) / 255.0F;

        r = Mth.lerp(factor, r, fogColor.r());
        g = Mth.lerp(factor, g, fogColor.g());
        b = Mth.lerp(factor, b, fogColor.b());

        return FastColor.ARGB32.color(alpha, Mth.clamp(Mth.floor(r * 255.0F), 0, 255), Mth.clamp(Mth.floor(g * 255.0F), 0, 255), Mth.clamp(Mth.floor(b * 255.0F), 0, 255));
    }

    private static double distance(double x, double y, double z) {
        return Math.sqrt(x * x + y * y + z * z);
    }

    private static void addTexturedVertex(VertexConsumer consumer, Matrix4f pose, float x, float y, float z, double u, double v, float alpha, boolean applyFog) {
        int a = Mth.clamp(Mth.floor(alpha * 255.0F), 0, 255);

        VertexConsumer vertex = consumer.addVertex(pose, x, y, z).setColor(255, 255, 255, a).setUv((float) u, (float) v);

        if (applyFog) {
            vertex.setLight(LightTexture.FULL_BRIGHT);
        }
    }

    // Returns groundColor at center, blending to skyColor at edges
    private static int lerpSkyColor(float x, float z, float s, Color4f skyColor, Color4f groundColor) {
        float dx = Math.abs(x) / s;
        float dz = Math.abs(z) / s;

        float d = Math.max(dx, dz);
        float fadeStart = 0.5F;

        float t = Math.max(0.0F, Math.min(1.0F, (d - fadeStart) / (1.0F - fadeStart)));

        float r = Mth.lerp(t, groundColor.r(), skyColor.r());
        float g = Mth.lerp(t, groundColor.g(), skyColor.g());
        float b = Mth.lerp(t, groundColor.b(), skyColor.b());
        float a = Mth.lerp(t, groundColor.a(), skyColor.a());

        return FastColor.ARGB32.color((int) (a * 255.0F), (int) (r * 255.0F), (int) (g * 255.0F), (int) (b * 255.0F));
    }

    private static float edgeAlpha(float x, float z, float s) {
        float dx = Math.abs(x) / s;
        float dz = Math.abs(z) / s;

        float d = Math.max(dx, dz);
        float fadeStart = 0.6F;

        float alpha = 1.0F - Math.max(0.0F, (d - fadeStart) / (1.0F - fadeStart));

        return Math.max(0.0F, Math.min(1.0F, alpha)) * 0.8F;
    }

    private static double fract(double value) {
        return value - Math.floor(value);
    }

    private static final class FoggedSkyTextureState extends RenderStateShard {

        private FoggedSkyTextureState() {
            super("paradise_fogged_sky_texture", () -> {
            }, () -> {
            });
        }

        private static RenderType create(ResourceLocation texture) {
            RenderType.CompositeState state = RenderType.CompositeState.builder().setShaderState(RENDERTYPE_TEXT_SHADER).setTextureState(new TextureStateShard(texture, false, false)).setTransparencyState(TRANSLUCENT_TRANSPARENCY).setDepthTestState(NO_DEPTH_TEST).setCullState(NO_CULL).setLightmapState(LIGHTMAP).setWriteMaskState(COLOR_WRITE).createCompositeState(false);

            return RenderType.create("paradise_fogged_sky_texture", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP, VertexFormat.Mode.QUADS, 256, false, true, state);
        }
    }
}
