package com.morphtool.mixin;

import com.morphtool.capability.MorphToolCapability;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 客户端拦截：防止玩家在第 10 格激活状态下按 Q 丢弃虚拟变形工具（服务端同步由 ServerGamePacketListenerImplMixin 拦截）。
 */
@Mixin(LocalPlayer.class)
public abstract class PlayerDropMixin {
    @Inject(method = "drop(Z)Z", at = @At("HEAD"), cancellable = true)
    private void morphtool$preventDrop(boolean dropStack, CallbackInfoReturnable<Boolean> cir) {
        LocalPlayer self = (LocalPlayer) (Object) this;
        MorphToolCapability.get(self).ifPresent(data -> {
            if (data.isActive()) {
                cir.setReturnValue(false);
            }
        });
    }
}
