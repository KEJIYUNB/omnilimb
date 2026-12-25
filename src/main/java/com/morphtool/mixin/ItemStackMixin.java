package com.morphtool.mixin;

import com.morphtool.capability.IMorphToolData;
import com.morphtool.capability.MorphToolCapability;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

/**
 * 在第 10 格幻化状态下使用工具时免除耐久消耗（且不篡改原物品 NBT，取出后仍可正常附魔/修复）。
 */
@Mixin(ItemStack.class)
public abstract class ItemStackMixin {
    @Inject(method = "hurtAndBreak", at = @At("HEAD"), cancellable = true)
    private <T extends LivingEntity> void morphtool$infiniteDurability(
            int amount, T entity, Consumer<T> onBroken, CallbackInfo ci) {
        if (entity instanceof Player player) {
            boolean active = MorphToolCapability.get(player).map(IMorphToolData::isActive).orElse(false);
            if (active && player.getMainHandItem() == (Object) this) {
                ci.cancel();
            }
        }
    }
}
