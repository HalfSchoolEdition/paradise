package com.yelf42.paradise.blocks;

import org.jetbrains.annotations.NotNull;

import com.mojang.serialization.MapCodec;
import com.yelf42.paradise.client.particle.RippleParticle;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public class DigitalBarrierBlock extends Block {

    public static final MapCodec<DigitalBarrierBlock> CODEC = simpleCodec(DigitalBarrierBlock::new);

    public DigitalBarrierBlock(Properties properties) {
        super(properties);
    }

    public MapCodec<DigitalBarrierBlock> codec() {
        return CODEC;
    }

    protected boolean propagatesSkylightDown(BlockState state, BlockGetter reader, BlockPos pos) {
        return true;
    }

    @Override
    protected @NotNull VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.box(0.0, 0.0, 0.0, 1.0, 0.9, 1.0);
    }

    @Override
    protected @NotNull VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.block();
    }

    @Override
    public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, float fallDistance) {
        super.fallOn(level, state, pos, entity, fallDistance);
        RippleParticle.spawnSkyRippleAt(level, pos, entity.getPosition(0));
    }
}
