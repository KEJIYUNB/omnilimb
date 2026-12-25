package com.morphtool.mixin;

import com.morphtool.capability.MorphToolCapability;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 核心代理 Mixin：
 * 1. getSelected()：返回拟态工具（处理攻击伤害、采集等级、右键交互、附魔掉落等）
 * 2. getDestroySpeed(BlockState)：原版直接读 items.get(selected) 绕过了 getSelected()，
 *    必须同步拦截，挖掘速度与效率附魔才会真正生效！
 */
@Mixin(Inventory.class)
public abstract class InventoryMixin {
    @Shadow
    @Final
    public Player player;

    @Inject(method = "getSelected", at = @At("HEAD"), cancellable = true)
    private void morphtool$getSelected(CallbackInfoReturnable<ItemStack> cir) {
        if (this.player == null) return;
        MorphToolCapability.get(this.player).ifPresent(data -> {
            if (data.isActive()) {
                cir.setReturnValue(data.getCurrentTool());
            }
        });
    }

    @Inject(method = "getDestroySpeed", at = @At("HEAD"), cancellable = true)
    private void morphtool$getDestroySpeed(BlockState state, CallbackInfoReturnable<Float> cir) {
        if (this.player == null) return;
        MorphToolCapability.get(this.player).ifPresent(data -> {
            if (data.isActive()) {
                cir.setReturnValue(data.getCurrentTool().getDestroySpeed(state));
            }
        });
    }
}
