package com.yelf42.paradise.blocks;

import com.mojang.serialization.MapCodec;
import com.yelf42.paradise.registry.ModPackets;
import com.yelf42.paradise.registry.ModParticles;
import com.yelf42.paradise.dimensions.settings.Color4f;
import com.yelf42.paradise.dimensions.settings.FogSettings;
import com.yelf42.paradise.dimensions.settings.VisualSettings;
import com.yelf42.paradise.util.ParadiseDimensionUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class DigitalSkyBlock extends BaseEntityBlock {

    public static final MapCodec<DigitalSkyBlock> CODEC = simpleCodec(DigitalSkyBlock::new);
    public static final IntegerProperty LIGHT_LEVEL = IntegerProperty.create("light_level", 0, 15);

    public DigitalSkyBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LIGHT_LEVEL, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LIGHT_LEVEL);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        // The block entity renderer supplies the six portal faces.
        return RenderShape.INVISIBLE;
    }

    @Override
    public MapCodec<DigitalSkyBlock> codec() {
        return CODEC;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DigitalSkyBlockEntity(pos, state);
    }


    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        if (!ParadiseDimensionUtil.isParadiseDimension(context.getLevel())) return null;
        return super.getStateForPlacement(context);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide) return;

        if (level.getBlockEntity(pos) instanceof DigitalSkyBlockEntity blockEntity
                && blockEntity.getVisualSettings() == null) {
            var dimensionSettings = ParadiseDimensionUtil.getSettings(level);
            if (dimensionSettings != null) {
                // Snapshot the dimension's current sky so this block owns its preset
                // from the moment it is placed.
                blockEntity.setVisualSettings(dimensionSettings.visualSettings());
            }
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.SUCCESS;
        }

        var dimensionSettings = ParadiseDimensionUtil.getSettings(serverLevel);
        var defaultDimensionSettings = ParadiseDimensionUtil.getDefaultSettings(serverLevel);
        if (dimensionSettings == null || defaultDimensionSettings == null) {
            return InteractionResult.CONSUME;
        }

        if (!(serverLevel.getBlockEntity(pos) instanceof DigitalSkyBlockEntity blockEntity)) {
            return InteractionResult.CONSUME;
        }

        var initial = blockEntity.getVisualSettings();
        if (initial == null) initial = dimensionSettings.visualSettings();

        serverPlayer.connection.send(new ClientboundCustomPayloadPacket(
                new ModPackets.OpenDigitalSkyBlockSettingsPayload(
                        pos,
                        initial,
                        defaultDimensionSettings.visualSettings()
                )
        ));
        return InteractionResult.CONSUME;
    }

    /**
     * Resolves a ripple's tint from the client-side settings belonging to the
     * Digital Sky block it is being spawned on.
     */
    public static Color4f getRippleColor(Level level, BlockPos pos) {
        VisualSettings visualSettings = null;
        if (level.getBlockEntity(pos) instanceof DigitalSkyBlockEntity skyBlock) {
            visualSettings = skyBlock.getVisualSettings();
        }
        if (visualSettings == null) {
            var dimensionSettings = ParadiseDimensionUtil.getSettings(level);
            if (dimensionSettings != null) {
                visualSettings = dimensionSettings.visualSettings();
            }
        }

        return visualSettings == null
                ? new Color4f(1.0F, 1.0F, 1.0F, 1.0F)
                : visualSettings.fogSettings().map(FogSettings::color)
                        .orElse(visualSettings.skySettings().skyColor());
    }

    @Override
    public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, float fallDistance) {
        super.fallOn(level, state, pos, entity, fallDistance);
        if (!level.isClientSide || !ParadiseDimensionUtil.isParadiseDimension(level)) return;

        // Resolve the tint from this block's client-synchronized block entity.
        Color4f rippleColor = getRippleColor(level, pos);

        Vec3 position = entity.getPosition(0);
        level.addParticle(
                ColorParticleOption.create(ModParticles.RIPPLE,
                        rippleColor.r(), rippleColor.g(), rippleColor.b()),
                position.x + (level.random.nextDouble() - 0.5) * 0.5,
                pos.getY() + 1.01,
                position.z + (level.random.nextDouble() - 0.5) * 0.5,
                0.0, 0.0, 0.0
        );
    }
}
