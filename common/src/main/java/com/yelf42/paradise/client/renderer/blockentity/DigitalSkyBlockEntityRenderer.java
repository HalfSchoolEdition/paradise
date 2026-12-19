package com.yelf42.paradise.client.renderer.blockentity;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.yelf42.paradise.blocks.DigitalSkyBlockEntity;
import com.yelf42.paradise.client.ModRenderTypes;
import com.yelf42.paradise.dimensions.settings.ParadiseVisualSettingsManager;
import com.yelf42.paradise.dimensions.settings.VisualSettings;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public final class DigitalSkyBlockEntityRenderer implements BlockEntityRenderer<DigitalSkyBlockEntity> {
    
    private static final float[][] SOUTH_FACE = {
            {0, 0, 1},
            {1, 0, 1},
            {1, 1, 1},
            {0, 1, 1}
    };

    private static final float[][] NORTH_FACE = {
            {1, 0, 0},
            {0, 0, 0},
            {0, 1, 0},
            {1, 1, 0}
    };

    private static final float[][] EAST_FACE = {
            {1, 0, 1},
            {1, 0, 0},
            {1, 1, 0},
            {1, 1, 1}
    };

    private static final float[][] WEST_FACE = {
            {0, 0, 0},
            {0, 0, 1},
            {0, 1, 1},
            {0, 1, 0}
    };

    private static final float[][] UP_FACE = {
            {0, 1, 1},
            {1, 1, 1},
            {1, 1, 0},
            {0, 1, 0}
    };

    private static final float[][] DOWN_FACE = {
            {0, 0, 0},
            {1, 0, 0},
            {1, 0, 1},
            {0, 0, 1}
    };
    
    public DigitalSkyBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(DigitalSkyBlockEntity skyBlock, float v, PoseStack poseStack, MultiBufferSource multiBufferSource, int i, int i1) {
        Level level = skyBlock.getLevel();
        if (level == null) return;

        VisualSettings visualSettings = ParadiseVisualSettingsManager.getVisualSettings(level, skyBlock);
        if (visualSettings == null) return;

        VertexConsumer skyBuffer = multiBufferSource.getBuffer(ModRenderTypes.getDigitalProjectionSky(visualSettings));
        VertexConsumer weatherBuffer = multiBufferSource.getBuffer(ModRenderTypes.getDigitalProjectionWeather(visualSettings));
        Matrix4f pose = poseStack.last().pose();

        BlockState blockState = skyBlock.getBlockState();
        BlockPos blockPos = skyBlock.getBlockPos();
        
        for (Direction direction : Direction.values()) {
            if (Block.shouldRenderFace(blockState, level, blockPos, direction, blockPos.relative(direction))) {
                renderFace(skyBuffer, pose, direction);
                renderFace(weatherBuffer, pose, direction);
            }
        }
    }

    private static float[][] directionToFace(Direction direction) {
        return switch (direction) {
            case SOUTH -> SOUTH_FACE;
            case NORTH -> NORTH_FACE;
            case EAST  -> EAST_FACE;
            case WEST  -> WEST_FACE;
            case UP    -> UP_FACE;
            case DOWN  -> DOWN_FACE;
        };
    }

    private static void quad(VertexConsumer buffer, Matrix4f pose, float[][] vertices) {
        for (float[] vertex : vertices) {
            buffer.addVertex(pose, vertex[0], vertex[1], vertex[2]);
        }
    }

    private static void renderFace(VertexConsumer buffer, Matrix4f pose, Direction direction) {
        quad(buffer, pose, directionToFace(direction));
    }

    // TODO (HALF): Have some sort of opaque color fallback when out of render distance
    @Override
    public int getViewDistance() {
        return 256;
    }
}
