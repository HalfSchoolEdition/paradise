package com.yelf42.paradise.client;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.IntSupplier;

import org.lwjgl.opengl.GL11;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.yelf42.paradise.client.renderer.DigitalProjectionRenderer;
import com.yelf42.paradise.dimensions.settings.VisualSettings;
import com.yelf42.paradise.util.TimedCache;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

public class ModRenderTypes extends RenderType {

    private ModRenderTypes(String s, VertexFormat v, VertexFormat.Mode m, int i, boolean b, boolean b2, Runnable r, Runnable r2) {
        super(s, v, m, i, b, b2, r, r2);
        throw new IllegalStateException("This class is not meant to be constructed!");
    }

    // For rendering a texture that uses premultiplied alpha already
    private static final TransparencyStateShard PREMULTIPLIED_ALPHA =
            new TransparencyStateShard(
                    "premultiplied_alpha",
                    () -> {
                        RenderSystem.enableBlend();
                        RenderSystem.blendFuncSeparate(
                                GL11.GL_ONE,
                                GL11.GL_ONE_MINUS_SRC_ALPHA,
                                GL11.GL_ONE,
                                GL11.GL_ONE_MINUS_SRC_ALPHA
                        );
                    },
                    () -> {
                        RenderSystem.disableBlend();
                        RenderSystem.defaultBlendFunc();
                    }
            );

    public static void setHologramShader(ShaderInstance shader) {
        hologramShader = shader;
    }
    public static ShaderInstance hologramShader;
    private static final ShaderStateShard RENDERTYPE_HOLOGRAM_SHADER = new ShaderStateShard(() -> hologramShader);
    public static Function<ResourceLocation, RenderType> HOLOGRAM = Util.memoize(ModRenderTypes::createHologram);
    private static RenderType createHologram(ResourceLocation texture) {
        try {
            RenderType.CompositeState state = RenderType.CompositeState.builder()
                    .setShaderState(RENDERTYPE_HOLOGRAM_SHADER)
                    .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setLightmapState(NO_LIGHTMAP)
                    .setOverlayState(NO_OVERLAY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(true);

            return RenderType.create("paradise_hologram", DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS, 1536, state);
        } catch (Exception e) {
            throw new RuntimeException("Failed to create hologram render type", e);
        }
    }

    public static void setShimmerShader(ShaderInstance shader) {
        shimmerShader = shader;
    }
    public static ShaderInstance shimmerShader;
    private static final ShaderStateShard RENDERTYPE_SHIMMER_SHADER = new ShaderStateShard(() -> shimmerShader);
    public static Function<ResourceLocation, RenderType> SHIMMER = Util.memoize(ModRenderTypes::createShimmer);
    private static RenderType createShimmer(ResourceLocation texture) {
        try {
            RenderType.CompositeState state = RenderType.CompositeState.builder()
                    .setShaderState(RENDERTYPE_SHIMMER_SHADER)
                    .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setLightmapState(NO_LIGHTMAP)
                    .setOverlayState(NO_OVERLAY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(true);

            return RenderType.create("paradise_shimmer", DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS, 1536, state);
        } catch (Exception e) {
            throw new RuntimeException("Failed to create shimmer render type", e);
        }
    }

    public static void setWatcherShader(ShaderInstance shader) {
        watcherShader = shader;
    }
    public static ShaderInstance watcherShader;
    private static final ShaderStateShard RENDERTYPE_WATCHER_SHADER = new ShaderStateShard(() -> watcherShader);
    public static Function<ResourceLocation, RenderType> WATCHER = Util.memoize(ModRenderTypes::createWatcher);
    private static RenderType createWatcher(ResourceLocation texture) {
        try {
            RenderType.CompositeState state = RenderType.CompositeState.builder()
                    .setShaderState(RENDERTYPE_WATCHER_SHADER)
                    .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setLightmapState(NO_LIGHTMAP)
                    .setOverlayState(NO_OVERLAY)
                    .setCullState(NO_CULL)
                    .setDepthTestState(RenderStateShard.NO_DEPTH_TEST)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(true);

            return RenderType.create("paradise_watcher", DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS, 1536, state);
        } catch (Exception e) {
            throw new RuntimeException("Failed to create watcher render type", e);
        }
    }

    public static void setUnshadedColorShader(ShaderInstance shader) {unshadedColorShader = shader;}
    public static ShaderInstance unshadedColorShader;
    private static final ShaderStateShard RENDERTYPE_UNSHADED_COLOR_SHADER = new ShaderStateShard(() -> unshadedColorShader);
    public static Function<ResourceLocation, RenderType> UNSHADED_COLOR = Util.memoize(ModRenderTypes::createUnshadedColor);

    public static RenderType createUnshadedColor(ResourceLocation texture) {
        try {
            RenderType.CompositeState state = RenderType.CompositeState.builder()
                    .setShaderState(RENDERTYPE_UNSHADED_COLOR_SHADER)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setLightmapState(NO_LIGHTMAP)
                    .setOverlayState(NO_OVERLAY)
                    .setCullState(NO_CULL)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(true);

            return RenderType.create("paradise_unshaded_color", DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS, 1536, state);
        } catch (Exception e) {
            throw new RuntimeException("Failed to create unshaded color render type", e);
        }
    }

    public static void setDigitalTeleportShader(ShaderInstance shader) {
        digitalTeleportShader = shader;
    }
    public static ShaderInstance digitalTeleportShader;
    private static final ShaderStateShard RENDERTYPE_DIGITAL_TELEPORT_SHADER = new ShaderStateShard(() -> digitalTeleportShader);
    public static Function<ResourceLocation, RenderType> DIGITAL_TELEPORT = Util.memoize(ModRenderTypes::createDigitalTeleport);
    private static RenderType createDigitalTeleport(ResourceLocation texture) {
        try {
            RenderType.CompositeState state = RenderType.CompositeState.builder()
                    .setShaderState(RENDERTYPE_DIGITAL_TELEPORT_SHADER)
                    .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setLightmapState(NO_LIGHTMAP)
                    .setOverlayState(NO_OVERLAY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(true);

            return RenderType.create("paradise_digital_teleport", DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS, 1536, state);
        } catch (Exception e) {
            throw new RuntimeException("Failed to create hologram render type", e);
        }
    }

    public static void setPixelizeShader(ShaderInstance shader) {
        pixelizeShader = shader;
    }
    public static ShaderInstance pixelizeShader;
    public static DynamicTexture screenCopyTexture;
    private static final ShaderStateShard RENDERTYPE_PIXELIZE_SHADER = new ShaderStateShard(() -> pixelizeShader);
    public static Function<ResourceLocation, RenderType> PIXELIZE = Util.memoize(ModRenderTypes::createPixelize);
    private static RenderType createPixelize(ResourceLocation texture) {
        try {
            RenderType.CompositeState state = RenderType.CompositeState.builder()
                    .setShaderState(RENDERTYPE_PIXELIZE_SHADER)
                    .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setLightmapState(NO_LIGHTMAP)
                    .setOverlayState(NO_OVERLAY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(true);

            RenderType base = RenderType.create("paradise_pixelize", DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS, 1536, state);

            return new RenderType("paradise_pixelize", DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS, 1536, true, false,
                    () -> {
                        base.setupRenderState();
                        ensureScreenCopyTexture();

                        if (ModRenderTypes.screenCopyTexture != null) {
                            RenderSystem.bindTexture(ModRenderTypes.screenCopyTexture.getId());
                            Window window = Minecraft.getInstance().getWindow();
                            GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0,
                                    window.getWidth(), window.getHeight());
                            RenderSystem.setShaderTexture(1, ModRenderTypes.screenCopyTexture.getId());
                        }
                    },
                    () -> {
                        RenderSystem.depthMask(true);
                        base.clearRenderState();
                    }
            ) {};
        } catch (Exception e) {
            throw new RuntimeException("Failed to create pixelize render type", e);
        }
    }
    public static void ensureScreenCopyTexture() {
        Minecraft mc = Minecraft.getInstance();

        int width = mc.getWindow().getWidth();
        int height = mc.getWindow().getHeight();

        boolean recreate = false;

        if (screenCopyTexture == null) {
            recreate = true;
        } else {
            NativeImage pixels = screenCopyTexture.getPixels();

            if (pixels == null ||
                    pixels.getWidth() != width ||
                    pixels.getHeight() != height) {

                screenCopyTexture.close();
                recreate = true;
            }
        }

        if (recreate) {
            screenCopyTexture = new DynamicTexture(width, height, false);

            RenderSystem.bindTexture(screenCopyTexture.getId());

            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        }
    }

    public static ShaderInstance weatherMotionShader;

    public static void setWeatherMotionShader(ShaderInstance shader) {
        weatherMotionShader = shader;
    }

    public static ShaderInstance digitalProjectionSkyShader;
    public static ShaderInstance digitalProjectionWeatherShader;

    public static void setDigitalProjectionSkyShader(ShaderInstance shader) {
        digitalProjectionSkyShader = shader;
    }
    public static void setDigitalProjectionWeatherShader(ShaderInstance shader) {
        digitalProjectionWeatherShader = shader;
    }

    private static final ShaderStateShard RENDERTYPE_DIGITAL_PROJECTION_SKY_SHADER = new ShaderStateShard(() -> digitalProjectionSkyShader);
    private static final ShaderStateShard RENDERTYPE_DIGITAL_PROJECTION_WEATHER_SHADER = new ShaderStateShard(() -> digitalProjectionWeatherShader);

    private static RenderType createDigitalProjection(String name, RenderType.CompositeState state, IntSupplier capture) {
        try {
            RenderType base = RenderType.create(name, DefaultVertexFormat.POSITION,
                    VertexFormat.Mode.QUADS, 256, false, false, state);

            return new RenderType(name, DefaultVertexFormat.POSITION,
                    VertexFormat.Mode.QUADS, 256, false, false,
                    () -> {
                        int texture = capture.getAsInt();

                        base.setupRenderState();

                        if (texture != 0) {
                            RenderSystem.setShaderTexture(0, texture);
                        }
                    },
                    base::clearRenderState
            ) {};

        } catch (Exception e) {
            throw new RuntimeException("Failed to create digital projection render type: " + name, e);
        }
    }

    private static RenderType createDigitalSkyProjection(VisualSettings visualSettings) {
        RenderType.CompositeState state = RenderType.CompositeState.builder()
                .setShaderState(RENDERTYPE_DIGITAL_PROJECTION_SKY_SHADER)
                .setTextureState(new EmptyTextureStateShard(() -> {}, () -> {}))
                .setTransparencyState(NO_TRANSPARENCY)
                .setDepthTestState(LEQUAL_DEPTH_TEST)
                .setCullState(CULL)
                .setLightmapState(NO_LIGHTMAP)
                .setOverlayState(NO_OVERLAY)
                .setWriteMaskState(COLOR_DEPTH_WRITE)
                .createCompositeState(false);
        return createDigitalProjection("paradise_digital_sky_projection", state, () -> DigitalProjectionRenderer.captureSky(visualSettings));
    }

    private static RenderType createDigitalWeatherProjection(VisualSettings visualSettings) {
        RenderType.CompositeState state = RenderType.CompositeState.builder()
                .setShaderState(RENDERTYPE_DIGITAL_PROJECTION_WEATHER_SHADER)
                .setTextureState(new EmptyTextureStateShard(() -> {}, () -> {}))
                .setTransparencyState(PREMULTIPLIED_ALPHA)
                .setLayeringState(RenderStateShard.POLYGON_OFFSET_LAYERING)
                .setDepthTestState(LEQUAL_DEPTH_TEST)
                .setCullState(CULL)
                .setLightmapState(NO_LIGHTMAP)
                .setOverlayState(NO_OVERLAY)
                .setWriteMaskState(COLOR_WRITE)
                .createCompositeState(false);
        return createDigitalProjection("paradise_digital_weather_projection", state, () -> DigitalProjectionRenderer.captureWeather(visualSettings));
    }

    // Simple time based cache that removes render types that are unused for too long
    private static final TimedCache<VisualSettings.SkyRenderKey, RenderType> DIGITAL_PROJECTION_SKY_TYPES = new TimedCache<>(TimeUnit.MINUTES.toNanos(5), TimeUnit.SECONDS.toNanos(30), System::nanoTime);
    private static final TimedCache<VisualSettings.WeatherRenderKey, RenderType> DIGITAL_PROJECTION_WEATHER_TYPES = new TimedCache<>(TimeUnit.MINUTES.toNanos(5), TimeUnit.SECONDS.toNanos(30), System::nanoTime);

    // Render types used in the current frame
    private static final Set<RenderType> DIGITAL_PROJECTION_SKY_USED = new LinkedHashSet<>();
    private static final Set<RenderType> DIGITAL_PROJECTION_WEATHER_USED = new LinkedHashSet<>();

    public static RenderType getDigitalProjectionSky(VisualSettings visualSettings) {
        VisualSettings.SkyRenderKey renderKey = visualSettings.skyRenderKey();
        RenderType renderType = DIGITAL_PROJECTION_SKY_TYPES.getCache().computeIfAbsent(renderKey, key -> createDigitalSkyProjection(visualSettings));
        DIGITAL_PROJECTION_SKY_USED.add(renderType);
        DIGITAL_PROJECTION_SKY_TYPES.updateTime(renderKey);
        return renderType;
    }
    public static RenderType getDigitalProjectionWeather(VisualSettings visualSettings) {
        VisualSettings.WeatherRenderKey renderKey = visualSettings.weatherRenderKey();
        RenderType renderType = DIGITAL_PROJECTION_WEATHER_TYPES.getCache().computeIfAbsent(renderKey, key -> createDigitalWeatherProjection(visualSettings));
        DIGITAL_PROJECTION_WEATHER_USED.add(renderType);
        DIGITAL_PROJECTION_WEATHER_TYPES.updateTime(renderKey);
        return renderType;
    }

    public static List<RenderType> consumeDigitalProjectionSky() {
        List<RenderType> used = List.copyOf(DIGITAL_PROJECTION_SKY_USED);
        DIGITAL_PROJECTION_SKY_TYPES.cleanup();
        DIGITAL_PROJECTION_SKY_USED.clear();
        return used;
    }
    public static List<RenderType> consumeDigitalProjectionWeather() {
        List<RenderType> used = List.copyOf(DIGITAL_PROJECTION_WEATHER_USED);
        DIGITAL_PROJECTION_WEATHER_TYPES.cleanup();
        DIGITAL_PROJECTION_WEATHER_USED.clear();
        return used;
    }
}
