package com.yelf42.paradise.items;

import com.yelf42.paradise.blocks.DigitalSkyBlockEntity;
import com.yelf42.paradise.dimensions.settings.ParadiseVisualSettingsManager;
import com.yelf42.paradise.dimensions.settings.VisualSettings;
import com.yelf42.paradise.registry.ModComponents;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import java.util.List;

public class VisualSettingsDebugItem extends Item {

    public VisualSettingsDebugItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);

        if (level.isClientSide) return InteractionResultHolder.success(stack);
        if (!player.isShiftKeyDown()) return InteractionResultHolder.pass(stack);

        VisualSettings visualSettings = ParadiseVisualSettingsManager.getVisualSettings(level);
        if (visualSettings == null) return InteractionResultHolder.fail(stack);

        // Shift right click nothing saves the levels settings
        player.displayClientMessage(Component.literal("Saved Level Visual Settings."), true);
        saveSettings(stack, visualSettings);
        return InteractionResultHolder.success(stack);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        ItemStack inHand = context.getItemInHand();
        Player player = context.getPlayer();

        if (!(level.getBlockEntity(pos) instanceof DigitalSkyBlockEntity skyBlock)) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;

        // Shift right click saves the blocks settings, if unset it defaults to the levels
        if (player != null && player.isShiftKeyDown()) {
            VisualSettings visualSettings = ParadiseVisualSettingsManager.getVisualSettings(level, skyBlock);
            if (visualSettings == null) return InteractionResult.FAIL;

            player.displayClientMessage(Component.literal("Saved Skyblock Visual Settings."), true);
            saveSettings(inHand, visualSettings);
            return InteractionResult.SUCCESS;
        }

        ModComponents.VisualSettingsComponent component = inHand.get(ModComponents.VISUAL_SETTINGS);
        if (component == null) return InteractionResult.FAIL;

        VisualSettings newVisualSettings = component.settings();
        VisualSettings oldVisualSettings = skyBlock.getVisualSettings();

        // If the skyblock already has the same settings, clear it to default to level settings
        if (newVisualSettings.equals(oldVisualSettings)) {
            if (player != null) player.displayClientMessage(Component.literal("Cleared Skyblock Visual Settings."), true);
            skyBlock.setVisualSettings(null);
            return InteractionResult.SUCCESS;
        }

        // If the skyblock has different settings apply the saved ones
        if (player != null) player.displayClientMessage(Component.literal("Set Skyblock Visual Settings."), true);
        skyBlock.setVisualSettings(newVisualSettings);
        return InteractionResult.SUCCESS;
    }

    private static void saveSettings(ItemStack inHand, VisualSettings settings) {
        inHand.set(
                ModComponents.VISUAL_SETTINGS,
                new ModComponents.VisualSettingsComponent(settings)
        );
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltipComponents, TooltipFlag tooltipFlag) {
        super.appendHoverText(stack, context, tooltipComponents, tooltipFlag);
        ModComponents.VisualSettingsComponent visualSettings = stack.get(ModComponents.VISUAL_SETTINGS);
        if (visualSettings != null) {
            visualSettings.addToTooltip(context, tooltipComponents::add, tooltipFlag);
        }
    }
}
