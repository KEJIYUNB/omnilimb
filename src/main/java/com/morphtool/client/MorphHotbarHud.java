package com.morphtool.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.morphtool.MorphToolMod;
import com.morphtool.capability.MorphToolCapability;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 在原版 1~9 快捷栏【左侧】渲染第 10 格（0 号拟态武装槽位）：
 * - 当副手也在左侧且有物品时，自动再向左避让，绝不重叠
 * - 始终概览当前匹配的工具图标，激活时绘制高亮选框
 */
@Mod.EventBusSubscriber(modid = MorphToolMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class MorphHotbarHud {
    private static final ResourceLocation WIDGETS_LOCATION =
            new ResourceLocation("textures/gui/widgets.png");

    private MorphHotbarHud() {}

    @SubscribeEvent
    public static void onRenderHotbarPost(RenderGuiOverlayEvent.Post event) {
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id())) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || player.isSpectator()) {
            return;
        }

        MorphToolCapability.get(player).ifPresent(data -> {
            GuiGraphics guiGraphics = event.getGuiGraphics();
            int screenWidth = mc.getWindow().getGuiScaledWidth();
            int screenHeight = mc.getWindow().getGuiScaledHeight();

            // 原版快捷栏左边缘在 screenWidth / 2 - 91
            // 如果副手在左侧且非空，原版副手槽占用 [mid - 91 - 29, mid - 91 - 7]，自动向左避让 26px
            boolean offhandOnLeft = !player.getOffhandItem().isEmpty() && player.getMainArm() == HumanoidArm.RIGHT;
            int slotX = offhandOnLeft
                    ? (screenWidth / 2 - 91 - 29 - 26)
                    : (screenWidth / 2 - 91 - 26);
            int slotY = screenHeight - 22;

            RenderSystem.enableBlend();
            guiGraphics.blit(WIDGETS_LOCATION, slotX, slotY, 24, 23, 22, 22);

            ItemStack previewTool = data.getCurrentTool();
            if (!previewTool.isEmpty()) {
                guiGraphics.renderItem(previewTool, slotX + 3, slotY + 3);
                guiGraphics.renderItemDecorations(mc.font, previewTool, slotX + 3, slotY + 3);
            }

            guiGraphics.pose().pushPose();
            guiGraphics.pose().translate(0, 0, 200);
            guiGraphics.drawString(mc.font, "0", slotX + 2, slotY + 2, 0xE0E0E0, true);
            guiGraphics.pose().popPose();

            if (data.isActive()) {
                guiGraphics.blit(WIDGETS_LOCATION, slotX - 1, slotY - 1, 0, 22, 24, 24);
            }
            RenderSystem.disableBlend();
        });
    }
}
