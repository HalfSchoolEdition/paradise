package com.yelf42.paradise.dimensions.settings;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.Optional;

public record VisualSettings(
        float ambientLight,
        long fixedTime,
        boolean spawnFish,
        SkySettings skySettings,
        Optional<WeatherSettings> weatherSettings,
        Optional<FogSettings> fogSettings,
        TintSettings tintSettings
) {

    public static final Codec<VisualSettings> CODEC =
            RecordCodecBuilder.create(instance -> instance.group(
                    Codec.floatRange(0.0f, 1.0f).fieldOf("ambient_light")
                            .forGetter(VisualSettings::ambientLight),

                    Codec.LONG.fieldOf("fixed_time")
                            .forGetter(VisualSettings::fixedTime),

                    Codec.BOOL.fieldOf("spawn_fish")
                            .forGetter(VisualSettings::spawnFish),

                    SkySettings.CODEC.fieldOf("sky")
                            .forGetter(VisualSettings::skySettings),

                    WeatherSettings.CODEC.optionalFieldOf("weather")
                            .forGetter(VisualSettings::weatherSettings),

                    FogSettings.CODEC.optionalFieldOf("fog")
                            .forGetter(VisualSettings::fogSettings),

                    TintSettings.CODEC.fieldOf("tints")
                            .forGetter(VisualSettings::tintSettings)
            ).apply(instance, VisualSettings::new));

    public static final StreamCodec<ByteBuf, VisualSettings> STREAM_CODEC =
            StreamCodec.of(
                    (buf, settings) -> {
                        ByteBufCodecs.FLOAT.encode(buf, settings.ambientLight());
                        ByteBufCodecs.VAR_LONG.encode(buf, settings.fixedTime());
                        ByteBufCodecs.BOOL.encode(buf, settings.spawnFish());
                        SkySettings.STREAM_CODEC.encode(buf, settings.skySettings());
                        ByteBufCodecs.optional(WeatherSettings.STREAM_CODEC).encode(buf, settings.weatherSettings());
                        ByteBufCodecs.optional(FogSettings.STREAM_CODEC).encode(buf, settings.fogSettings());
                        TintSettings.STREAM_CODEC.encode(buf, settings.tintSettings());
                    },
                    buf -> new VisualSettings(
                            ByteBufCodecs.FLOAT.decode(buf),
                            ByteBufCodecs.VAR_LONG.decode(buf),
                            ByteBufCodecs.BOOL.decode(buf),
                            SkySettings.STREAM_CODEC.decode(buf),
                            ByteBufCodecs.optional(WeatherSettings.STREAM_CODEC).decode(buf),
                            ByteBufCodecs.optional(FogSettings.STREAM_CODEC).decode(buf),
                            TintSettings.STREAM_CODEC.decode(buf)
                    )
            );
    
    // Key records used for hashing duplicate render data accross different visualsettings for the skyblock
    
    public SkyRenderKey skyRenderKey() {
        return new SkyRenderKey(skySettings, fogSettings, tintSettings);
    }

    public WeatherRenderKey weatherRenderKey() {
        return new WeatherRenderKey(weatherSettings);
    }

    public RenderTypeKey renderTypeKey() {
        return new RenderTypeKey(skyRenderKey(), weatherRenderKey());
    }

    // Key record definitions

    public record SkyRenderKey(
            SkySettings sky,
            Optional<FogSettings> fog,
            TintSettings tints
    ) {}

    public record WeatherRenderKey(
            Optional<WeatherSettings> weather
    ) {}

    public record RenderTypeKey(
            SkyRenderKey skyKey,
            WeatherRenderKey weatherKey
    ) {}
}
