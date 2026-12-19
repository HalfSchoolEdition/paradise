package com.yelf42.paradise.registry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.yelf42.paradise.Paradise;
import com.yelf42.paradise.dimensions.settings.VisualSettings;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipProvider;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public class ModComponents {

    // Item components
        public static final DataComponentType<DimensionAddressComponent> DIMENSION_ADDRESS = DataComponentType.<DimensionAddressComponent>builder().persistent(DimensionAddressComponent.CODEC).build();
        public record DimensionAddressComponent(ResourceLocation address) implements TooltipProvider {
            public static final Codec<DimensionAddressComponent> CODEC = RecordCodecBuilder.create(builder -> {
                return builder.group(
                        ResourceLocation.CODEC.fieldOf("address").forGetter(DimensionAddressComponent::address)
                ).apply(builder, DimensionAddressComponent::new);
            });

            // Address should only contain numbers, lowercase letters, underscores

            @Override
            public void addToTooltip(Item.TooltipContext tooltipContext, Consumer<Component> tooltip, TooltipFlag tooltipFlag) {
                String print = (address.getPath().isEmpty()) ? "Empty" : address.getPath().toUpperCase();
                tooltip.accept(Component.literal(print).withStyle(ChatFormatting.AQUA));
            }
        }

    public static final DataComponentType<DownloaderAddressComponent> DOWNLOADER_ADDRESS = DataComponentType.<DownloaderAddressComponent>builder().persistent(DownloaderAddressComponent.CODEC).build();
    public record DownloaderAddressComponent(String address) implements TooltipProvider {
        public static final Codec<DownloaderAddressComponent> CODEC = RecordCodecBuilder.create(builder -> {
            return builder.group(
                    ExtraCodecs.ESCAPED_STRING.fieldOf("address").forGetter(DownloaderAddressComponent::address)
            ).apply(builder, DownloaderAddressComponent::new);
        });

        @Override
        public void addToTooltip(Item.TooltipContext tooltipContext, Consumer<Component> tooltip, TooltipFlag tooltipFlag) {
            String print = (address.isEmpty()) ? "Empty" : address;
            tooltip.accept(Component.literal(print).withStyle(ChatFormatting.AQUA));
        }
    }

    public static final DataComponentType<ServerLocatorComponent> SERVER_LOCATION = DataComponentType.<ServerLocatorComponent>builder().persistent(ServerLocatorComponent.CODEC).build();
    public record ServerLocatorComponent(BlockPos location) implements TooltipProvider {
        public static final Codec<ServerLocatorComponent> CODEC = RecordCodecBuilder.create(builder -> {
            return builder.group(
                    BlockPos.CODEC.fieldOf("location").forGetter(ServerLocatorComponent::location)
            ).apply(builder, ServerLocatorComponent::new);
        });
        @Override
        public void addToTooltip(Item.TooltipContext tooltipContext, Consumer<Component> tooltip, TooltipFlag tooltipFlag) {
            String print = (location == null) ? "IDLE" : "ACTIVE";
            tooltip.accept(Component.literal(print).withStyle(ChatFormatting.AQUA));
        }
    }

    public static final DataComponentType<VisualSettingsComponent> VISUAL_SETTINGS = DataComponentType.<VisualSettingsComponent>builder().persistent(VisualSettingsComponent.CODEC).networkSynchronized(VisualSettingsComponent.STREAM_CODEC).build();
    public record VisualSettingsComponent(VisualSettings settings) implements TooltipProvider {
        public static final Codec<VisualSettingsComponent> CODEC = RecordCodecBuilder.create(builder -> {
            return builder.group(
                    VisualSettings.CODEC.fieldOf("settings").forGetter(VisualSettingsComponent::settings)
            ).apply(builder, VisualSettingsComponent::new);
        });
        public static final StreamCodec<RegistryFriendlyByteBuf, VisualSettingsComponent> STREAM_CODEC = StreamCodec.composite(
                VisualSettings.STREAM_CODEC,
                VisualSettingsComponent::settings,
                VisualSettingsComponent::new
        );
        @Override
        public void addToTooltip(Item.TooltipContext context, Consumer<Component> tooltip, TooltipFlag flag) {
            tooltip.accept(Component.literal("Visual Settings").withStyle(ChatFormatting.GOLD));
            tooltip.accept(Component.literal(settings.toString()));
        }
    }

    /// BINDER
    public static void register(BiConsumer<DataComponentType<?>, ResourceLocation> consumer) {
        consumer.accept(DIMENSION_ADDRESS, Paradise.identifier("dimension_address"));
        consumer.accept(DOWNLOADER_ADDRESS, Paradise.identifier("downloader_address"));
        consumer.accept(SERVER_LOCATION, Paradise.identifier("server_location"));
        consumer.accept(VISUAL_SETTINGS, Paradise.identifier("visual_settings"));
    }
}
