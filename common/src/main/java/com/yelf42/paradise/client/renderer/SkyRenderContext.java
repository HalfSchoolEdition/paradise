package com.yelf42.paradise.client.renderer;

import com.yelf42.paradise.dimensions.settings.ParadiseDimensionSettings;
import com.yelf42.paradise.dimensions.settings.VisualSettings;
import com.yelf42.paradise.util.ParadiseDimensionUtil;
import net.minecraft.world.level.Level;

public final class SkyRenderContext {
    private static VisualSettings visualSettings;

    private SkyRenderContext() {}

    public static VisualSettings getVisualSettings() {
        if (visualSettings != null) return visualSettings;

        return null;
    }

    public static VisualSettings getVisualSettings(Level level) {
        if (visualSettings != null) return visualSettings;

        return ParadiseDimensionUtil.getSettings(level).visualSettings();
    }

    public static VisualSettings getVisualSettings(ParadiseDimensionSettings dimensionSettings) {
        if (visualSettings != null) return visualSettings;

        return dimensionSettings.visualSettings();
    }

    public static void setVisualSettings(VisualSettings settings) {
        visualSettings = settings;
    }
}