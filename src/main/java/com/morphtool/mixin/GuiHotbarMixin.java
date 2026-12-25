package com.morphtool.mixin;

import com.morphtool.capability.MorphToolCapability;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 当第 10 格激活时，隐藏原版 1~9 快捷栏的白色选中框（第 10 格选框由 MorphHotbarHud 绘制）。
 */
@Mixin(Gui.class)
public abstract class GuiHotbarMixin {
    @Shadow
    @Final
    protected Minecraft minecraft;

    @Redirect(
            method = "renderHotbar",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;blit(Lnet/minecraft/resources/ResourceLocation;IIIIII)V",
                    ordinal = 1
            )
    )
    private void morphtool$hideVanillaSelection(
            GuiGraphics instance, ResourceLocation atlas, int x, int y, int u, int v, int width, int height) {
        boolean morphActive = this.minecraft.player != null
                && MorphToolCapability.get(this.minecraft.player).map(d -> d.isActive()).orElse(false);
        if (!morphActive) {
            instance.blit(atlas, x, y, u, v, width, height);
        }
    }
}
