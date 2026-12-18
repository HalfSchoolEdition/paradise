package com.yelf42.paradise.util;

import com.yelf42.paradise.client.ParadiseClientDimensionData;
import com.yelf42.paradise.dimensions.DimensionRegistry;
import com.yelf42.paradise.dimensions.settings.ParadiseDimensionData;
import com.yelf42.paradise.dimensions.settings.ParadiseDimensionSettings;

import com.yelf42.paradise.mixin.RenderChunkRegionAccessor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.chunk.RenderChunkRegion;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.Level;

import org.jetbrains.annotations.Nullable;

public final class ParadiseDimensionUtil {

    private ParadiseDimensionUtil() {}

    @Nullable
    public static ParadiseDimensionSettings getSettings(Level level) {
        if (level == null) return null;
        ResourceLocation id = level.dimension().location();

        if (level.isClientSide) {
            return ParadiseClientDimensionData.getSettings(id);
        }

        if (level instanceof ServerLevel serverLevel) {
            return DimensionRegistry.from(serverLevel.getServer()).getSettings(id);
        }

        return null;
    }

    @Nullable
    public static ParadiseDimensionSettings getDefaultSettings(ServerLevel serverLevel) {
        ResourceLocation id = serverLevel.dimension().location();
        ParadiseDimensionData data = DimensionRegistry.from(serverLevel.getServer()).getDimensionData(id);
        if (data != null) {
            return data.preset().defaultSettings();
        }
        return null;
    }

    public static boolean isParadiseDimension(Level level) {
        return getSettings(level) != null;
    }


    public static boolean isParadiseDimension(ResourceLocation id, Level level) {
        return isParadiseDimension(level) && id.equals(level.dimension().location());
    }

    public static ClientLevel getClientLevel(BlockAndTintGetter world) {
        if (world instanceof ClientLevel level) return level;

        if (world instanceof RenderChunkRegion region) {
            Level level = ((RenderChunkRegionAccessor) region).paradise$getLevel();
            if (level instanceof ClientLevel clientLevel) {
                return clientLevel;
            }
        }

        return null;
    }
}