package com.morphtool.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.morphtool.capability.MorphToolCapability;
import com.morphtool.client.MorphHandRenderer;
import com.morphtool.client.SkinMorphedToolRenderer;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerItemInHandLayer.class)
public abstract class PlayerItemInHandLayerMixin {
    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void morphtool$renderMorphedArm(
            LivingEntity entity,
            ItemStack stack,
            ItemDisplayContext displayContext,
            HumanoidArm arm,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight,
            CallbackInfo ci) {
        if (!(entity instanceof AbstractClientPlayer player)) return;
        if (arm != player.getMainArm()) return;

        MorphToolCapability.get(player).ifPresent(data -> {
            if (!data.isActive()) return;
            ItemStack morphTool = data.getCurrentTool();
            if (morphTool.isEmpty()) return;

            float progress = MorphHandRenderer.getMorphProgress(player.getId());
            boolean skinMimic = data.isSkinMimicEnabled();

            // 关闭皮肤同色且微颗粒重组完成后：交回原版第三人称握持渲染，保证手部位置与武器朝向 100% 原版一致
            if (!skinMimic && progress >= 0.999F) {
                return;
            }

            ci.cancel();
            MorphHandRenderer.RemoteMorphState remote = MorphHandRenderer.getRemoteState(player.getId());
            ItemStack prevTool = remote != null ? remote.previousTool() : ItemStack.EMPTY;
            boolean fromArm = remote == null || remote.fromArm();
            int style = remote != null ? remote.style() : 0;
            int seed = remote != null ? remote.seed() : 1;

            poseStack.pushPose();
            // 关键：先对齐到玩家对应手臂的骨骼坐标系（含行走、挥动、下蹲、纤细手臂偏移）
            ((ArmedModel) ((PlayerItemInHandLayer<?, ?>) (Object) this).getParentModel()).translateToHand(arm, poseStack);

            SkinMorphedToolRenderer.renderThirdPersonMorphedArm(
                    player, arm, morphTool, prevTool, fromArm, progress, style, seed,
                    data.isSkinMimicEnabled(), poseStack, buffer, packedLight);
            poseStack.popPose();
        });
    }
}
