package com.yelf42.paradise.registry;

import com.yelf42.paradise.Paradise;
import com.yelf42.paradise.dimensions.settings.ParadiseDimensionSettings;
import com.yelf42.paradise.dimensions.settings.VisualSettings;
import com.yelf42.paradise.registry.ModPackets.CloseWhitelistPayload;
import com.yelf42.paradise.registry.ModPackets.MutateWhitelistPayload;
import com.yelf42.paradise.registry.ModPackets.OpenFogSettingsPayload;
import com.yelf42.paradise.registry.ModPackets.OpenSkySettingsPayload;
import com.yelf42.paradise.registry.ModPackets.OpenTintSettingsPayload;
import com.yelf42.paradise.registry.ModPackets.OpenTransitLogPayload;
import com.yelf42.paradise.registry.ModPackets.OpenWeatherSettingsPayload;
import com.yelf42.paradise.registry.ModPackets.OpenWhitelistPayload;
import com.yelf42.paradise.registry.ModPackets.RemoveParadiseDimensionPayload;
import com.yelf42.paradise.registry.ModPackets.SetDimensionVisualSettingsPayload;
import com.yelf42.paradise.registry.ModPackets.SyncParadiseDimensionsPayload;
import com.yelf42.paradise.registry.ModPackets.UpdateParadiseDimensionPayload;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.*;

public class ModPackets {

    // Server -> Client: whitelist data response
    public static final ResourceLocation OPEN_WHITELIST_PACKET = Paradise.identifier("open_whitelist");
    public record OpenWhitelistPayload(ResourceLocation dimensionId, Map<String, Long> active, Set<String> history, BlockPos pos) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<OpenWhitelistPayload> ID = new CustomPacketPayload.Type<>(OPEN_WHITELIST_PACKET);
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenWhitelistPayload> CODEC = StreamCodec.composite(
                ResourceLocation.STREAM_CODEC, OpenWhitelistPayload::dimensionId,
                ByteBufCodecs.map(LinkedHashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.VAR_LONG), OpenWhitelistPayload::active,
                ByteBufCodecs.collection(HashSet::new, ByteBufCodecs.STRING_UTF8), OpenWhitelistPayload::history,
                BlockPos.STREAM_CODEC, OpenWhitelistPayload::pos,
                OpenWhitelistPayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    // Client -> Server: close whitelist screen
    public static final ResourceLocation CLOSE_WHITELIST_PACKET = Paradise.identifier("close_whitelist");
    public record CloseWhitelistPayload(BlockPos pos) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<CloseWhitelistPayload> ID = new CustomPacketPayload.Type<>(CLOSE_WHITELIST_PACKET);
        public static final StreamCodec<RegistryFriendlyByteBuf, CloseWhitelistPayload> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, CloseWhitelistPayload::pos,
                CloseWhitelistPayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    // Client -> Server: whitelist mutation (add, remove active, remove history)
    public static final ResourceLocation MUTATE_WHITELIST_PACKET = Paradise.identifier("mutate_whitelist");
    public record MutateWhitelistPayload(ResourceLocation dimensionId, String playerName, MutateWhitelistPayload.Action action) implements CustomPacketPayload {
        public enum Action { ADD, REMOVE, FLIP }

        public static final StreamCodec<ByteBuf, Action> ACTION_CODEC = StreamCodec.of(
                (buf, action) -> buf.writeInt(action.ordinal()),
                buf -> Action.values()[buf.readInt()]
        );

        public static final CustomPacketPayload.Type<MutateWhitelistPayload> ID = new CustomPacketPayload.Type<>(MUTATE_WHITELIST_PACKET);
        public static final StreamCodec<RegistryFriendlyByteBuf, MutateWhitelistPayload> CODEC = StreamCodec.composite(
                ResourceLocation.STREAM_CODEC, MutateWhitelistPayload::dimensionId,
                ByteBufCodecs.STRING_UTF8, MutateWhitelistPayload::playerName,
                ACTION_CODEC.cast(), MutateWhitelistPayload::action,
                MutateWhitelistPayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    // Server -> Client: Open screen to see TransitLog
    public static final ResourceLocation OPEN_TRANSIT_LOG_PACKET = Paradise.identifier("open_transit_log");
    public record OpenTransitLogPayload(ResourceLocation dimensionId, List<String> transitLog) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<OpenTransitLogPayload> ID = new CustomPacketPayload.Type<>(OPEN_TRANSIT_LOG_PACKET);
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenTransitLogPayload> CODEC = StreamCodec.composite(
                ResourceLocation.STREAM_CODEC, OpenTransitLogPayload::dimensionId,
                ByteBufCodecs.collection(ArrayList::new, ByteBufCodecs.STRING_UTF8), OpenTransitLogPayload::transitLog,
                OpenTransitLogPayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    // Server -> Client: complete Paradise dimension settings
    public static final ResourceLocation SYNC_PARADISE_DIMENSIONS_PACKET = Paradise.identifier("sync_paradise_dimensions");
    public record SyncParadiseDimensionsPayload(Map<ResourceLocation, ParadiseDimensionSettings> dimensions) implements CustomPacketPayload {

        public static final CustomPacketPayload.Type<SyncParadiseDimensionsPayload> ID = new CustomPacketPayload.Type<>(SYNC_PARADISE_DIMENSIONS_PACKET);

        public static final StreamCodec<RegistryFriendlyByteBuf, SyncParadiseDimensionsPayload> CODEC =
                StreamCodec.composite(
                        ByteBufCodecs.map(
                                LinkedHashMap::new,
                                ResourceLocation.STREAM_CODEC,
                                ParadiseDimensionSettings.STREAM_CODEC.cast()
                        ),
                        SyncParadiseDimensionsPayload::dimensions,
                        SyncParadiseDimensionsPayload::new
                );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    // Server -> Client: add or update one Paradise dimension
    public static final ResourceLocation UPDATE_PARADISE_DIMENSION_PACKET = Paradise.identifier("update_paradise_dimension");
    public record UpdateParadiseDimensionPayload(ResourceLocation dimensionId, ParadiseDimensionSettings settings) implements CustomPacketPayload {

        public static final CustomPacketPayload.Type<UpdateParadiseDimensionPayload> ID = new CustomPacketPayload.Type<>(UPDATE_PARADISE_DIMENSION_PACKET);

        public static final StreamCodec<RegistryFriendlyByteBuf, UpdateParadiseDimensionPayload> CODEC =
                StreamCodec.composite(
                        ResourceLocation.STREAM_CODEC,
                        UpdateParadiseDimensionPayload::dimensionId,

                        ParadiseDimensionSettings.STREAM_CODEC.cast(),
                        UpdateParadiseDimensionPayload::settings,

                        UpdateParadiseDimensionPayload::new
                );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    // Server -> Client: remove a Paradise dimension from the client cache
    public static final ResourceLocation REMOVE_PARADISE_DIMENSION_PACKET = Paradise.identifier("remove_paradise_dimension");
    public record RemoveParadiseDimensionPayload(ResourceLocation dimensionId) implements CustomPacketPayload {

        public static final CustomPacketPayload.Type<RemoveParadiseDimensionPayload> ID = new CustomPacketPayload.Type<>(REMOVE_PARADISE_DIMENSION_PACKET);

        public static final StreamCodec<RegistryFriendlyByteBuf, RemoveParadiseDimensionPayload> CODEC =
                StreamCodec.composite(
                        ResourceLocation.STREAM_CODEC,
                        RemoveParadiseDimensionPayload::dimensionId,
                        RemoveParadiseDimensionPayload::new
                );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    // Client -> Server: request a cosmetic settings change
    public static final ResourceLocation SET_DIMENSION_VISUAL_SETTINGS_PACKET = Paradise.identifier("set_dimension_visual_settings");
    public record SetDimensionVisualSettingsPayload(ResourceLocation dimensionId, VisualSettings settings) implements CustomPacketPayload {

        public static final CustomPacketPayload.Type<SetDimensionVisualSettingsPayload> ID = new CustomPacketPayload.Type<>(SET_DIMENSION_VISUAL_SETTINGS_PACKET);

        public static final StreamCodec<RegistryFriendlyByteBuf, SetDimensionVisualSettingsPayload> CODEC =
                StreamCodec.composite(
                        ResourceLocation.STREAM_CODEC,
                        SetDimensionVisualSettingsPayload::dimensionId,

                        VisualSettings.STREAM_CODEC.cast(),
                        SetDimensionVisualSettingsPayload::settings,

                        SetDimensionVisualSettingsPayload::new
                );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }


    // Visual settings packets:

    // Server -> Client: open tint settings
    public static final ResourceLocation OPEN_TINT_SETTINGS_PACKET = Paradise.identifier("open_tint_settings");
    public record OpenTintSettingsPayload(ResourceLocation dimensionId, VisualSettings settings, VisualSettings defaultSettings
    ) implements CustomPacketPayload {

        public static final CustomPacketPayload.Type<OpenTintSettingsPayload> ID = new CustomPacketPayload.Type<>(OPEN_TINT_SETTINGS_PACKET);
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenTintSettingsPayload> CODEC =
                StreamCodec.composite(
                        ResourceLocation.STREAM_CODEC,
                        OpenTintSettingsPayload::dimensionId,

                        VisualSettings.STREAM_CODEC,
                        OpenTintSettingsPayload::settings,

                        VisualSettings.STREAM_CODEC,
                        OpenTintSettingsPayload::defaultSettings,

                        OpenTintSettingsPayload::new
                );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    // Server -> Client: open fog settings
    public static final ResourceLocation OPEN_FOG_SETTINGS_PACKET = Paradise.identifier("open_fog_settings");
    public record OpenFogSettingsPayload(ResourceLocation dimensionId, VisualSettings settings, VisualSettings defaultSettings
    ) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<OpenFogSettingsPayload> ID = new CustomPacketPayload.Type<>(OPEN_FOG_SETTINGS_PACKET);
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenFogSettingsPayload> CODEC =
                StreamCodec.composite(
                        ResourceLocation.STREAM_CODEC,
                        OpenFogSettingsPayload::dimensionId,

                        VisualSettings.STREAM_CODEC,
                        OpenFogSettingsPayload::settings,

                        VisualSettings.STREAM_CODEC,
                        OpenFogSettingsPayload::defaultSettings,

                        OpenFogSettingsPayload::new
                );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    // Server -> Client: open sky settings
    public static final ResourceLocation OPEN_SKY_SETTINGS_PACKET = Paradise.identifier("open_sky_settings");
    public record OpenSkySettingsPayload(ResourceLocation dimensionId, VisualSettings settings, VisualSettings defaultSettings
    ) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<OpenSkySettingsPayload> ID = new CustomPacketPayload.Type<>(OPEN_SKY_SETTINGS_PACKET);
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenSkySettingsPayload> CODEC =
                StreamCodec.composite(
                        ResourceLocation.STREAM_CODEC,
                        OpenSkySettingsPayload::dimensionId,

                        VisualSettings.STREAM_CODEC,
                        OpenSkySettingsPayload::settings,

                        VisualSettings.STREAM_CODEC,
                        OpenSkySettingsPayload::defaultSettings,

                        OpenSkySettingsPayload::new
                );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    // Server -> Client: open sky settings
    public static final ResourceLocation OPEN_WEATHER_SETTINGS_PACKET = Paradise.identifier("open_weather_settings");
    public record OpenWeatherSettingsPayload(ResourceLocation dimensionId, VisualSettings settings, VisualSettings defaultSettings
    ) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<OpenWeatherSettingsPayload> ID = new CustomPacketPayload.Type<>(OPEN_WEATHER_SETTINGS_PACKET);
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenWeatherSettingsPayload> CODEC =
                StreamCodec.composite(
                        ResourceLocation.STREAM_CODEC,
                        OpenWeatherSettingsPayload::dimensionId,

                        VisualSettings.STREAM_CODEC,
                        OpenWeatherSettingsPayload::settings,

                        VisualSettings.STREAM_CODEC,
                        OpenWeatherSettingsPayload::defaultSettings,

                        OpenWeatherSettingsPayload::new
                );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    // Server -> Client: open settings for one Digital Sky block.
    public static final ResourceLocation OPEN_DIGITAL_SKY_BLOCK_SETTINGS_PACKET = Paradise.identifier("open_digital_sky_block_settings");
    public record OpenDigitalSkyBlockSettingsPayload(BlockPos pos, VisualSettings settings, VisualSettings defaultSettings) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<OpenDigitalSkyBlockSettingsPayload> ID = new CustomPacketPayload.Type<>(OPEN_DIGITAL_SKY_BLOCK_SETTINGS_PACKET);
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenDigitalSkyBlockSettingsPayload> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, OpenDigitalSkyBlockSettingsPayload::pos,
                VisualSettings.STREAM_CODEC, OpenDigitalSkyBlockSettingsPayload::settings,
                VisualSettings.STREAM_CODEC, OpenDigitalSkyBlockSettingsPayload::defaultSettings,
                OpenDigitalSkyBlockSettingsPayload::new
        );
        @Override
        public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    // Client -> Server: save settings to one Digital Sky block.
    public static final ResourceLocation SET_DIGITAL_SKY_BLOCK_SETTINGS_PACKET = Paradise.identifier("set_digital_sky_block_settings");
    public record SetDigitalSkyBlockSettingsPayload(BlockPos pos, VisualSettings settings) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<SetDigitalSkyBlockSettingsPayload> ID = new CustomPacketPayload.Type<>(SET_DIGITAL_SKY_BLOCK_SETTINGS_PACKET);
        public static final StreamCodec<RegistryFriendlyByteBuf, SetDigitalSkyBlockSettingsPayload> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, SetDigitalSkyBlockSettingsPayload::pos,
                VisualSettings.STREAM_CODEC, SetDigitalSkyBlockSettingsPayload::settings,
                SetDigitalSkyBlockSettingsPayload::new
        );
        @Override
        public Type<? extends CustomPacketPayload> type() { return ID; }
    }
}
