package com.yelf42.paradise.blocks;

import org.jetbrains.annotations.Nullable;

import com.yelf42.paradise.Paradise;
import com.yelf42.paradise.dimensions.settings.VisualSettings;
import com.yelf42.paradise.registry.ModBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class DigitalSkyBlockEntity extends BlockEntity {
    
    // NOTE (HALF): Deadzone for calculating light level from ambient light setting.
    private static final float LIGHT_LEVEL_DEADZONE = 0.05F;
    
    @Nullable
    private VisualSettings visualSettings;

    public DigitalSkyBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.DIGITAL_SKY, pos, state);
    }

    @Nullable
    public VisualSettings getVisualSettings() {
        return this.visualSettings;
    }

    public void setVisualSettings(VisualSettings settings) {
        this.visualSettings = settings;
        
        setChanged();
        refreshLightLevel();

        if (level == null || level.isClientSide) return;

        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
    }

    @Override
    public void setLevel(Level level) {
        super.setLevel(level);
        refreshLightLevel();
    }

    private void refreshLightLevel() {
        if (level == null || level.isClientSide) return;

        BlockState state = getBlockState();
        int oldLightLevel = state.getValue(DigitalSkyBlock.LIGHT_LEVEL);

        int newLightLevel = 0;
        if (this.visualSettings != null) {
            newLightLevel = Math.round(Mth.clampedMap(visualSettings.ambientLight(), LIGHT_LEVEL_DEADZONE, (1.0F - LIGHT_LEVEL_DEADZONE), 0.0F, LightBlock.MAX_LEVEL));
        }

        if (newLightLevel != oldLightLevel) {
            level.setBlock(worldPosition, state.setValue(DigitalSkyBlock.LIGHT_LEVEL, newLightLevel), Block.UPDATE_ALL);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);

        this.visualSettings = null;

        if (tag.contains("visual_settings")) {
            VisualSettings.CODEC.parse(NbtOps.INSTANCE, tag.get("visual_settings")).resultOrPartial(error ->
                    Paradise.LOGGER.warn("Could not load Digital Sky settings at {}: {}", worldPosition, error)
            ).ifPresent(settings -> this.visualSettings = settings);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);

        if (this.visualSettings != null) {
            tag.put("visual_settings", VisualSettings.CODEC.encodeStart(NbtOps.INSTANCE, this.visualSettings).getOrThrow());
        }
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }
}
