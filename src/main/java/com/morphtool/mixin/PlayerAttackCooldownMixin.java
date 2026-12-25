package com.morphtool.mixin;

import com.morphtool.capability.IMorphToolData;
import com.morphtool.capability.MorphToolCapability;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 战斗手感核心增强：
 * 1. 屏蔽 Player.tick() 在万化臂切形态时重置攻击蓄力条（保证横扫之刃/暴击蓄力不丢失）。
 * 2. 当「平地暴击」开启且处于万化臂栏位时，攻击瞬间按满蓄力（1.0F）计算基础伤害与锋利等附魔伤害，
 *    配合 CriticalHitEvent 实现无需跳起、无需等蓄力条即可打出全额 1.5 倍真暴击伤害。
 */
@Mixin(Player.class)
public abstract class PlayerAttackCooldownMixin {
    @Redirect(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/player/Player;resetAttackStrengthTicker()V"
            )
    )
    private void morphtool$preserveAttackCooldownOnMorph(Player self) {
        boolean morphActive = MorphToolCapability.get(self).map(IMorphToolData::isActive).orElse(false);
        if (!morphActive) {
            self.resetAttackStrengthTicker();
        }
    }

    @Redirect(
            method = "attack",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/player/Player;getAttackStrengthScale(F)F"
            )
    )
    private float morphtool$fullChargeWhenStandingCrit(Player self, float adjustTicks) {
        boolean instantCrit = MorphToolCapability.get(self)
                .map(d -> d.isActive() && d.isStandingCritEnabled() && d.hasAnyTool())
                .orElse(false);
        return instantCrit ? 1.0F : self.getAttackStrengthScale(adjustTicks);
    }
}
