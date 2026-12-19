package com.yelf42.paradise.dimensions.settings.ParadiseVisualSettingsManager;

import com.yelf42.paradise.blocks.DigitalSkyBlockEntity;
import com.yelf42.paradise.dimensions.settings.ParadiseDimensionSettings;
import com.yelf42.paradise.dimensions.settings.VisualSettings;
import com.yelf42.paradise.util.ParadiseDimensionUtil;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

public final class ParadiseVisualSettingsManager {

    private static VisualSettings overrideVisualSettings;

    private ParadiseVisualSettingsManager() {}

    // NOTE (HALF): Set override for default visual settings (so we can pass it into mixins)
    public static void setOverrideVisualSettings(VisualSettings settings) {
        overrideVisualSettings = settings;
    }

    public static void clearOverrideVisualSettings() {
        overrideVisualSettings = null;
    }

    // Get default visual settings
    public static VisualSettings getVisualSettings(ParadiseDimensionSettings dimensionSettings) {
        if (overrideVisualSettings != null) return overrideVisualSettings;

        if (dimensionSettings == null) return null;
        return dimensionSettings.visualSettings();
    }

    public static VisualSettings getVisualSettings(Level level) {
        return getVisualSettings(ParadiseDimensionUtil.getSettings(level));
    }

    // Get block based visual settings
    public static VisualSettings getVisualSettings(ParadiseDimensionSettings dimensionSettings, DigitalSkyBlockEntity skyBlock) {
        VisualSettings visualSettings = skyBlock.getVisualSettings();
        if (visualSettings != null) return visualSettings;

        return getVisualSettings(dimensionSettings);
    }

    public static VisualSettings getVisualSettings(Level level, DigitalSkyBlockEntity skyBlock) {
        return getVisualSettings(ParadiseDimensionUtil.getSettings(level), skyBlock);
    }

    public static VisualSettings getVisualSettings(Level level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof DigitalSkyBlockEntity skyBlock) {
            return getVisualSettings(level, skyBlock);
        }

        return getVisualSettings(level);
    }
}