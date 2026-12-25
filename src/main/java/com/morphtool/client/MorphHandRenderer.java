package com.morphtool.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.morphtool.MorphToolMod;
import com.morphtool.capability.MorphToolCapability;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

@Mod.EventBusSubscriber(modid = MorphToolMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class MorphHandRenderer {
    public static final float MORPH_DURATION_MS = 480.0F;

    private static long localMorphStartMs = 0L;
    private static ItemStack localPreviousTool = ItemStack.EMPTY;
    private static boolean localFromArm = true;
    private static int localMorphStyle = 0;
    private static int localMorphSeed = 1;

    private static final Map<Integer, RemoteMorphState> REMOTE_MORPHS = new HashMap<>();

    private MorphHandRenderer() {}

    public static void triggerLocalMorph(AbstractClientPlayer player, ItemStack previousTool, boolean fromArm) {
        localMorphStartMs = System.currentTimeMillis();
        localPreviousTool = previousTool != null ? previousTool.copy() : ItemStack.EMPTY;
        localFromArm = fromArm;

        // 每次切换保证随机换一种不同于上一次的重组风格（旋涡/爆裂/波浪/矩阵）
        int nextStyle = player.getRandom().nextInt(SkinMorphedToolRenderer.STYLE_COUNT);
        if (nextStyle == localMorphStyle) {
            nextStyle = (nextStyle + 1 + player.getRandom().nextInt(SkinMorphedToolRenderer.STYLE_COUNT - 1))
                    % SkinMorphedToolRenderer.STYLE_COUNT;
        }
        localMorphStyle = nextStyle;
        localMorphSeed = player.getRandom().nextInt(100000);

        REMOTE_MORPHS.put(player.getId(), new RemoteMorphState(
                localMorphStartMs, localPreviousTool, fromArm, localMorphStyle, localMorphSeed));

        float pitch = 1.50F + player.getRandom().nextFloat() * 0.25F;
        player.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.14F, pitch);
    }

    public static void triggerRemoteMorph(AbstractClientPlayer player, ItemStack previousTool, boolean fromArm) {
        int style = player.getRandom().nextInt(SkinMorphedToolRenderer.STYLE_COUNT);
        int seed = player.getRandom().nextInt(100000);
        REMOTE_MORPHS.put(player.getId(), new RemoteMorphState(
                System.currentTimeMillis(),
                previousTool != null ? previousTool.copy() : ItemStack.EMPTY,
                fromArm,
                style,
                seed
        ));
    }

    public static RemoteMorphState getRemoteState(int entityId) {
        return REMOTE_MORPHS.get(entityId);
    }

    public static float getMorphProgress(int entityId) {
        RemoteMorphState state = REMOTE_MORPHS.get(entityId);
        if (state == null) return 1.0F;
        return Mth.clamp((System.currentTimeMillis() - state.startMs) / MORPH_DURATION_MS, 0.0F, 1.0F);
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        AbstractClientPlayer player = mc.player;
        if (player == null) {
            return;
        }

        MorphToolCapability.get(player).ifPresent(data -> {
            if (!data.isActive()) {
                return;
            }
            ItemStack currentTool = data.getCurrentTool();
            if (currentTool.isEmpty()) {
                return;
            }

            float progress = Mth.clamp((System.currentTimeMillis() - localMorphStartMs) / MORPH_DURATION_MS, 0.0F, 1.0F);
            boolean skinMimic = data.isSkinMimicEnabled();

            // 关闭皮肤同色且微颗粒重组完成后：直接交回原版第一人称渲染，保证握持位置、角度与光影 100% 原版一致
            if (!skinMimic && progress >= 0.999F) {
                return;
            }

            event.setCanceled(true);

            PoseStack poseStack = event.getPoseStack();
            MultiBufferSource buffer = event.getMultiBufferSource();
            int light = event.getPackedLight();
            float swing = event.getSwingProgress();

            HumanoidArm mainArm = player.getMainArm();
            boolean rightHand = (mainArm == HumanoidArm.RIGHT);
            int side = rightHand ? 1 : -1;

            poseStack.pushPose();
            applyHandheldBase(poseStack, side, swing);

            ItemDisplayContext fpCtx = rightHand
                    ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                    : ItemDisplayContext.FIRST_PERSON_LEFT_HAND;

            SkinMorphedToolRenderer.renderMorphedTool3D(
                    player,
                    currentTool,
                    localPreviousTool,
                    localFromArm,
                    progress,
                    localMorphStyle,
                    localMorphSeed,
                    skinMimic,
                    fpCtx,
                    !rightHand,
                    poseStack,
                    buffer,
                    light
            );

            poseStack.popPose();
        });
    }

    private static void applyHandheldBase(PoseStack poseStack, int side, float swing) {
        poseStack.translate(side * 0.56F, -0.52F, -0.72F);
        float f = Mth.sin(swing * swing * Mth.PI);
        poseStack.mulPose(Axis.YP.rotationDegrees(side * (45.0F + f * -20.0F)));
        float f1 = Mth.sin(Mth.sqrt(swing) * Mth.PI);
        poseStack.mulPose(Axis.ZP.rotationDegrees(side * f1 * -20.0F));
        poseStack.mulPose(Axis.XP.rotationDegrees(f1 * -80.0F));
        poseStack.mulPose(Axis.YP.rotationDegrees(side * -45.0F));

        // 物品本身的旋转、缩放与偏移完全交给 ForgeHooksClient.handleCameraTransforms 原版处理
    }

    @SubscribeEvent
    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        AbstractClientPlayer player = (AbstractClientPlayer) event.getEntity();
        MorphToolCapability.get(player).ifPresent(data -> {
            if (!data.isActive() || data.getCurrentTool().isEmpty() || !data.isSkinMimicEnabled()) return;
            PlayerModel<AbstractClientPlayer> model = event.getRenderer().getModel();
            if (player.getMainArm() == HumanoidArm.RIGHT) {
                model.rightArm.visible = false;
                model.rightSleeve.visible = false;
            } else {
                model.leftArm.visible = false;
                model.leftSleeve.visible = false;
            }
        });
    }

    @SubscribeEvent
    public static void onRenderPlayerPost(RenderPlayerEvent.Post event) {
        PlayerModel<AbstractClientPlayer> model = event.getRenderer().getModel();
        model.rightArm.visible = true;
        model.rightSleeve.visible = true;
        model.leftArm.visible = true;
        model.leftSleeve.visible = true;
    }

    public record RemoteMorphState(long startMs, ItemStack previousTool, boolean fromArm, int style, int seed) {}
}
