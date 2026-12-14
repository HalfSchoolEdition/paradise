package com.yelf42.paradise.client.renderer.blockentity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.yelf42.paradise.blocks.DigitalSkyBlockEntity;
import com.yelf42.paradise.client.ModRenderTypes;
import com.yelf42.paradise.dimensions.settings.VisualSettings;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import org.joml.Matrix4f;

/**
 * Draws the captured Paradise sky on every exposed face of a Digital Sky block.
 * The custom render type captures the sky using this block's own VisualSettings.
 */
public final class DigitalSkyBlockEntityRenderer implements BlockEntityRenderer<DigitalSkyBlockEntity> {
    public DigitalSkyBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(DigitalSkyBlockEntity entity, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffers, int packedLight, int packedOverlay) {
        if (entity.getLevel() == null) return;

        VisualSettings settings = entity.getVisualSettings();
        if (settings == null) {
            var dimension = com.yelf42.paradise.util.ParadiseDimensionUtil.getSettings(entity.getLevel());
            if (dimension == null) return;
            settings = dimension.visualSettings();
        }

        VertexConsumer consumer = buffers.getBuffer(ModRenderTypes.digitalSkyPortal(settings));
        Matrix4f pose = poseStack.last().pose();

        for (Direction direction : Direction.values()) {
            if (!Block.shouldRenderFace(entity.getBlockState(), entity.getLevel(), entity.getBlockPos(),
                    direction, entity.getBlockPos().relative(direction))) {
                continue;
            }
            renderFace(consumer, pose, direction);
        }
    }

    private static void renderFace(VertexConsumer consumer, Matrix4f pose, Direction direction) {
        switch (direction) {
            case SOUTH -> quad(consumer, pose, 0,0,1, 1,0,1, 1,1,1, 0,1,1);
            case NORTH -> quad(consumer, pose, 1,0,0, 0,0,0, 0,1,0, 1,1,0);
            case EAST  -> quad(consumer, pose, 1,0,1, 1,0,0, 1,1,0, 1,1,1);
            case WEST  -> quad(consumer, pose, 0,0,0, 0,0,1, 0,1,1, 0,1,0);
            case UP    -> quad(consumer, pose, 0,1,1, 1,1,1, 1,1,0, 0,1,0);
            case DOWN  -> quad(consumer, pose, 0,0,0, 1,0,0, 1,0,1, 0,0,1);
        }
    }

    private static void quad(VertexConsumer consumer, Matrix4f pose,
                             float x0,float y0,float z0, float x1,float y1,float z1,
                             float x2,float y2,float z2, float x3,float y3,float z3) {
        consumer.addVertex(pose, x0,y0,z0);
        consumer.addVertex(pose, x1,y1,z1);
        consumer.addVertex(pose, x2,y2,z2);
        consumer.addVertex(pose, x3,y3,z3);
    }

    @Override
    public int getViewDistance() {
        return 256;
    }
}
