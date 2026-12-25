package com.morphtool.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.morphtool.MorphToolMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 皮肤拟态 3D 渲染与多风格微颗粒重组引擎：
 * - 稳态（progress >= 1.0）：渲染完整的皮肤同色 3D 立体像素工具。
 * - 形变态（0.0 <= progress < 1.0）：将每个像素细分为 2x2 独立微颗粒（约 200~300 颗分明的小立方体），
 *   每次切换随机采用 4 种完全不同的重组轨迹（旋涡聚合 / 爆裂吸附 / 液态扫掠 / 矩阵折线），
 *   并在飞行中赋予微弱液态金属高光，让纯黑与彩色皮肤的颗粒重组都粒粒分明。
 */
public final class SkinMorphedToolRenderer {
    public static final int STYLE_COUNT = 4;

    private static final Map<String, CachedMorphTexture> CACHE = new HashMap<>();
    private static ResourceLocation WHITE_TEX = null;
    private static int dynamicCounter = 0;

    private SkinMorphedToolRenderer() {}

    public static void renderMorphedTool3D(
            AbstractClientPlayer player,
            ItemStack targetTool,
            ItemStack previousTool,
            boolean fromArm,
            float progress,
            int morphStyle,
            int morphSeed,
            boolean skinMimic,
            ItemDisplayContext displayContext,
            boolean leftHand,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight) {
        CachedMorphTexture target = getOrBuildTexture(player, targetTool, skinMimic);
        if (target == null) {
            return;
        }

        poseStack.pushPose();
        // 直接复用原版与 Forge 的物品手持相机变换矩阵，保证第一/第三人称的朝向、位置、大小与原版 100% 像素级一致
        BakedModel model = Minecraft.getInstance().getItemRenderer().getModel(targetTool, player.level(), player, 0);
        ForgeHooksClient.handleCameraTransforms(poseStack, model, displayContext, leftHand);
        poseStack.translate(-0.5F, -0.5F, -0.5F);

        Matrix4f mat = poseStack.last().pose();
        Matrix3f norm = poseStack.last().normal();

        if (progress >= 0.999F) {
            RenderType renderType = RenderType.entityCutoutNoCull(target.textureLocation);
            VertexConsumer vc = ItemRenderer.getFoilBufferDirect(buffer, renderType, true, targetTool.hasFoil());
            renderStaticMesh(vc, mat, norm, target, packedLight);
        } else {
            ResourceLocation whiteLoc = getOrCreateWhiteTexture();
            RenderType granuleType = RenderType.entityTranslucent(whiteLoc);
            VertexConsumer vc = ItemRenderer.getFoilBufferDirect(buffer, granuleType, true, targetTool.hasFoil());

            CachedMorphTexture source = (!fromArm && previousTool != null && !previousTool.isEmpty())
                    ? getOrBuildTexture(player, previousTool, skinMimic)
                    : null;
            renderGranularReassembly(vc, mat, norm, target, source, progress, morphStyle, morphSeed, packedLight);
        }

        poseStack.popPose();
    }

    /**
     * 第三人称与联机他人视角：渲染与肩膀无缝衔接的「幻化手臂」（上臂 -> 渐收小臂 -> 熔铸护腕 -> 直接延伸为 3D 武器/工具本体）。
     * 彻底避免断臂观感，并在切换工具时同步播放微颗粒重组特效。
     */
    public static void renderThirdPersonMorphedArm(
            AbstractClientPlayer player,
            HumanoidArm arm,
            ItemStack targetTool,
            ItemStack previousTool,
            boolean fromArm,
            float progress,
            int morphStyle,
            int morphSeed,
            boolean skinMimic,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight) {
        boolean isRight = (arm == HumanoidArm.RIGHT);
        float armCenterX = isRight ? -0.0625F : 0.0625F;

        boolean isLeft = (arm == HumanoidArm.LEFT);
        ItemDisplayContext tpCtx = isLeft ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;

        if (!skinMimic) {
            // 关闭皮肤同色时的微颗粒重组阶段：完全照搬原版 ItemInHandLayer.renderArmWithItem 坐标变换
            poseStack.pushPose();
            poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
            poseStack.translate((isLeft ? -1.0F : 1.0F) / 16.0F, 0.125F, -0.625F);
            renderMorphedTool3D(
                    player, targetTool, previousTool, fromArm, progress, morphStyle, morphSeed,
                    false, tpCtx, isLeft, poseStack, buffer, packedLight);
            poseStack.popPose();
            return;
        }

        CachedMorphTexture target = getOrBuildTexture(player, targetTool, true);
        if (target == null) {
            return;
        }

        boolean isSlim = "slim".equals(player.getModelName());
        float halfArmW = isSlim ? 0.09375F : 0.125F; // 3px 或 4px 宽
        float halfArmD = 0.125F;                     // 4px 厚

        // 1. 渲染肩膀至小臂的渐收拟态臂段 + 熔铸护腕（与身体无缝相连）
        ResourceLocation whiteLoc = getOrCreateWhiteTexture();
        VertexConsumer vc = ItemRenderer.getFoilBufferDirect(
                buffer, RenderType.entityTranslucent(whiteLoc), true, targetTool.hasFoil());
        Matrix4f mat = poseStack.last().pose();
        Matrix3f norm = poseStack.last().normal();

        int r = target.armR;
        int g = target.armG;
        int b = target.armB;

        // 变形途中在护腕接口处叠加柔和液态金属高光
        float pulse = (progress < 0.999F) ? Mth.sin(progress * Mth.PI) : 0.0F;
        int cuffR = Mth.clamp((int) (r + pulse * 48.0F + 14), 0, 255);
        int cuffG = Mth.clamp((int) (g + pulse * 54.0F + 16), 0, 255);
        int cuffB = Mth.clamp((int) (b + pulse * 66.0F + 20), 0, 255);

        // 第一段：上臂（肩关节 y = -0.125 到 0.17，完全贴合原版躯干肩部）
        emitColoredCube(vc, mat, norm,
                armCenterX - halfArmW, -0.125F, -halfArmD,
                armCenterX + halfArmW, 0.17F, halfArmD,
                r, g, b, 255, packedLight);

        // 第二段：渐收前臂（y = 0.16 到 0.31，略微向前下方收束）
        float midW = halfArmW * 0.80F;
        float midD = halfArmD * 0.82F;
        emitColoredCube(vc, mat, norm,
                armCenterX - midW, 0.16F, -midD - 0.025F,
                armCenterX + midW, 0.31F, midD - 0.025F,
                Mth.clamp(r + 6, 0, 255), Mth.clamp(g + 6, 0, 255), Mth.clamp(b + 8, 0, 255),
                255, packedLight);

        // 第三段：熔铸刃口护腕（y = 0.29 到 0.41，包裹住工具柄部形成一体式臂刃结构）
        float cuffW = halfArmW * 0.64F;
        float cuffD = halfArmD * 0.68F;
        emitColoredCube(vc, mat, norm,
                armCenterX - cuffW, 0.29F, -cuffD - 0.065F,
                armCenterX + cuffW, 0.41F, cuffD - 0.065F,
                cuffR, cuffG, cuffB, 255, packedLight);

        // 护腕外侧双条流线脊棱（增强拟态质感）
        float ridgeW = cuffW + 0.018F;
        emitColoredCube(vc, mat, norm,
                armCenterX - ridgeW, 0.24F, -0.095F,
                armCenterX + ridgeW, 0.36F, -0.045F,
                cuffR, cuffG, cuffB, 255, packedLight);

        // 2. 从熔铸护腕直接延伸出立体的 3D 拟态工具/武器（完全复用原版手持变换，柄部自然熔入前臂护腕、刃部朝前上方伸出）
        poseStack.pushPose();
        poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
        poseStack.translate((isLeft ? -1.0F : 1.0F) / 16.0F, 0.125F, -0.54F);
        renderMorphedTool3D(
                player, targetTool, previousTool, fromArm, progress, morphStyle, morphSeed,
                true, tpCtx, isLeft, poseStack, buffer, packedLight);
        poseStack.popPose();
    }

    /**
     * 4 种随机微颗粒 3D 重组风格（每个像素拆分为 2x2 独立微立方体，飞行中收缩为锐利颗粒，归位后无缝拼合）：
     * - Style 0（旋涡聚合）：微颗粒脱离旧形态后沿工具轴线螺旋收拢，像液态金属旋涡凝聚成新武器。
     * - Style 1（爆裂吸附）：旧形态瞬间炸裂成悬浮在半空的细碎微颗粒云，微停顿后磁力吸附锁定为新工具。
     * - Style 2（液态扫掠）：沿对角线（随机从柄到尖或从尖到柄）推进的液态波浪，波峰处碎成颗粒流迅速重塑。
     * - Style 3（矩阵折线）：微颗粒沿 X/Y/Z 正交直角轨道分步平移滑入，类似体素纳米矩阵逐层重构。
     */
    private static void renderGranularReassembly(
            VertexConsumer vc,
            Matrix4f mat,
            Matrix3f norm,
            CachedMorphTexture target,
            CachedMorphTexture source,
            float progress,
            int morphStyle,
            int morphSeed,
            int packedLight) {
        int tw = target.width;
        int th = target.height;
        float pxW = 1.0F / tw;
        float pxH = 1.0F / th;
        float subW = pxW * 0.5F;
        float subH = pxH * 0.5F;
        float baseThick = 1.0F / 16.0F;

        List<VoxelPixel> targetPixels = target.sortedPixels;
        List<VoxelPixel> sourcePixels = (source != null && !source.sortedPixels.isEmpty())
                ? source.sortedPixels
                : null;

        int style = Math.floorMod(morphStyle, STYLE_COUNT);
        boolean reverseWave = (morphSeed & 1) == 1;
        int totalPixels = targetPixels.size();

        for (int i = 0; i < totalPixels; i++) {
            VoxelPixel dst = targetPixels.get(i);
            VoxelPixel src = sourcePixels != null
                    ? sourcePixels.get((i * sourcePixels.size()) / Math.max(1, totalPixels))
                    : null;

            // 将每个工具像素拆成 2x2 = 4 颗独立微颗粒，彻底消除大块糊在一起的感觉
            for (int sub = 0; sub < 4; sub++) {
                int sxOff = sub & 1;
                int syOff = (sub >> 1) & 1;

                float dstX = (dst.x + 0.25F + sxOff * 0.5F) * pxW;
                float dstY = 1.0F - (dst.y + 0.25F + syOff * 0.5F) * pxH;
                float dstZ = 0.5F;

                float srcX, srcY, srcZ;
                if (src != null) {
                    srcX = (src.x + 0.25F + sxOff * 0.5F) / source.width;
                    srcY = 1.0F - (src.y + 0.25F + syOff * 0.5F) / source.height;
                    srcZ = 0.5F;
                } else {
                    int idx = i * 4 + sub;
                    int col = idx % 6;
                    int row = (idx / 6) % 10;
                    int lay = (idx / 60) % 4;
                    srcX = 0.06F + col * 0.045F;
                    srcY = 0.02F + row * 0.045F;
                    srcZ = 0.34F + lay * 0.10F;
                }

                // 结合 morphSeed 生成每颗微颗粒的独立伪随机特征（每次变形都不同）
                int hInt = (dst.x * 197 + dst.y * 353 + sub * 97 + morphSeed * 131) & 0x7FFFFFFF;
                float rnd1 = (hInt % 1000) / 1000.0F;
                float rnd2 = ((hInt / 17) % 1000) / 1000.0F;
                float rnd3 = ((hInt / 41) % 1000) / 1000.0F;

                // 计算该颗粒的局部进度 localT
                float delay;
                if (style == 2) {
                    float diag = (dstX + dstY) * 0.5F;
                    delay = (reverseWave ? (1.0F - diag) : diag) * 0.42F + rnd1 * 0.08F;
                } else if (style == 3) {
                    delay = ((dst.x + dst.y) % 5) * 0.075F + rnd2 * 0.08F;
                } else {
                    delay = rnd1 * 0.28F;
                }
                float localT = Mth.clamp((progress - delay) / Math.max(0.25F, 1.0F - delay), 0.0F, 1.0F);
                float smooth = localT * localT * (3.0F - 2.0F * localT);
                float midArc = Mth.sin(smooth * Mth.PI); // 0 -> 1 -> 0

                float curX, curY, curZ;
                if (style == 0) {
                    // Style 0：旋涡聚合（围绕中心轴旋转收缩）
                    float dir = reverseWave ? -1.0F : 1.0F;
                    float ang = rnd2 * Mth.TWO_PI + smooth * Mth.PI * 2.2F * dir;
                    float radius = (0.18F + rnd3 * 0.26F) * midArc;
                    curX = Mth.lerp(smooth, srcX, dstX) + Mth.cos(ang) * radius;
                    curY = Mth.lerp(smooth, srcY, dstY) + Mth.sin(ang) * radius * 0.85F;
                    curZ = Mth.lerp(smooth, srcZ, dstZ) + Mth.sin(ang + 1.2F) * radius * 1.1F;
                } else if (style == 1) {
                    // Style 1：爆裂吸附（先径向炸开成细碎颗粒云，再磁力收束归位）
                    float rx = (rnd1 - 0.5F) * 2.0F;
                    float ry = (rnd2 - 0.5F) * 2.0F;
                    float rz = (rnd3 - 0.5F) * 2.0F;
                    float burst = (float) Math.pow(midArc, 0.75) * 0.38F;
                    curX = Mth.lerp(smooth, srcX, dstX) + rx * burst;
                    curY = Mth.lerp(smooth, srcY, dstY) + ry * burst;
                    curZ = Mth.lerp(smooth, srcZ, dstZ) + rz * burst * 1.15F;
                } else if (style == 2) {
                    // Style 2：液态波浪扫掠（紧贴工具轮廓的细密流动液滴波）
                    float waveAmp = (0.14F + rnd2 * 0.16F) * midArc;
                    float perp = (rnd3 - 0.5F) * 2.0F;
                    curX = Mth.lerp(smooth, srcX, dstX) + perp * waveAmp * 0.7F;
                    curY = Mth.lerp(smooth, srcY, dstY) - perp * waveAmp * 0.7F;
                    curZ = Mth.lerp(smooth, srcZ, dstZ) + Mth.sin(rnd1 * Mth.TWO_PI + progress * 6.0F) * 0.28F * midArc;
                } else {
                    // Style 3：体素矩阵折线重构（先沿 Z 轴分离、再按 X/Y 正交对齐滑入）
                    float tX = Mth.clamp(smooth * 1.6F, 0.0F, 1.0F);
                    float tY = Mth.clamp((smooth - 0.2F) * 1.4F, 0.0F, 1.0F);
                    float stepZ = ((sub % 2 == 0 ? 1 : -1) * (0.16F + rnd3 * 0.20F)) * midArc;
                    curX = Mth.lerp(tX * tX * (3 - 2 * tX), srcX, dstX);
                    curY = Mth.lerp(tY * tY * (3 - 2 * tY), srcY, dstY);
                    curZ = Mth.lerp(smooth, srcZ, dstZ) + stepZ;
                }

                // 关键：飞行中微颗粒收缩为 0.44x 锐利小方块（颗粒之间留出清晰空隙！），临近归位时无缝膨胀拼合回 1.0x
                float granuleScale = 1.0F - 0.56F * midArc;
                float halfW = (subW * 0.5F) * granuleScale;
                float halfH = (subH * 0.5F) * granuleScale;
                float halfD = (baseThick * 0.5F) * (1.0F - 0.35F * midArc);

                // 颜色随进度从旧像素平滑过渡到新像素，且在飞行峰值赋予液态金属微光（让纯黑皮肤也能看清每一粒飞舞的像素！）
                int sr = src != null ? src.r : dst.r;
                int sg = src != null ? src.g : dst.g;
                int sb = src != null ? src.b : dst.b;

                int baseR = (int) Mth.lerp(smooth, sr, dst.r);
                int baseG = (int) Mth.lerp(smooth, sg, dst.g);
                int baseB = (int) Mth.lerp(smooth, sb, dst.b);

                // 飞行中冷银/液态金属边缘反光 + 归位瞬间轻微闪亮锁定
                float snapFlash = (localT > 0.82F && localT < 0.99F) ? Mth.sin(((localT - 0.82F) / 0.17F) * Mth.PI) * 32.0F : 0.0F;
                float sheen = midArc * (36.0F + rnd3 * 28.0F) + snapFlash;

                int r = Mth.clamp((int) (baseR + sheen * 0.88F), 0, 255);
                int g = Mth.clamp((int) (baseG + sheen * 0.95F), 0, 255);
                int b = Mth.clamp((int) (baseB + sheen * 1.10F), 0, 255);

                emitColoredCube(vc, mat, norm,
                        curX - halfW, curY - halfH, curZ - halfD,
                        curX + halfW, curY + halfH, curZ + halfD,
                        r, g, b, 255, packedLight);
            }
        }
    }

    /**
     * 绘制带六面微弱明暗立体感的纯色微颗粒立方体，让每一颗小方块都棱角分明。
     */
    private static void emitColoredCube(
            VertexConsumer vc, Matrix4f mat, Matrix3f norm,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            int r, int g, int b, int a,
            int light) {
        int rTop = Mth.clamp((int) (r * 1.15F) + 8, 0, 255);
        int gTop = Mth.clamp((int) (g * 1.15F) + 8, 0, 255);
        int bTop = Mth.clamp((int) (b * 1.15F) + 10, 0, 255);

        int rSide = (int) (r * 0.82F);
        int gSide = (int) (g * 0.82F);
        int bSide = (int) (b * 0.85F);

        int rBot = (int) (r * 0.65F);
        int gBot = (int) (g * 0.65F);
        int bBot = (int) (b * 0.68F);

        // +Z (Front)
        emitColoredQuad(vc, mat, norm, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b, a, 0, 0, 1, light);
        // -Z (Back)
        emitColoredQuad(vc, mat, norm, x0, y1, z0, x1, y1, z0, x1, y0, z0, x0, y0, z0, rSide, gSide, bSide, a, 0, 0, -1, light);
        // -X (Left)
        emitColoredQuad(vc, mat, norm, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, rSide, gSide, bSide, a, -1, 0, 0, light);
        // +X (Right)
        emitColoredQuad(vc, mat, norm, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, rSide, gSide, bSide, a, 1, 0, 0, light);
        // +Y (Top highlight)
        emitColoredQuad(vc, mat, norm, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, rTop, gTop, bTop, a, 0, 1, 0, light);
        // -Y (Bottom shadow)
        emitColoredQuad(vc, mat, norm, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, rBot, gBot, bBot, a, 0, -1, 0, light);
    }

    private static void emitColoredQuad(
            VertexConsumer vc, Matrix4f mat, Matrix3f norm,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            int r, int g, int b, int a,
            float nx, float ny, float nz, int light) {
        vc.vertex(mat, x0, y0, z0).color(r, g, b, a).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(norm, nx, ny, nz).endVertex();
        vc.vertex(mat, x1, y1, z1).color(r, g, b, a).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(norm, nx, ny, nz).endVertex();
        vc.vertex(mat, x2, y2, z2).color(r, g, b, a).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(norm, nx, ny, nz).endVertex();
        vc.vertex(mat, x3, y3, z3).color(r, g, b, a).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(norm, nx, ny, nz).endVertex();
    }

    private static ResourceLocation getOrCreateWhiteTexture() {
        if (WHITE_TEX == null) {
            NativeImage white = new NativeImage(1, 1, false);
            white.setPixelRGBA(0, 0, 0xFFFFFFFF);
            DynamicTexture dyn = new DynamicTexture(white);
            WHITE_TEX = Minecraft.getInstance().getTextureManager().register(MorphToolMod.MOD_ID + "_white_pixel", dyn);
        }
        return WHITE_TEX;
    }

    private static void renderStaticMesh(
            VertexConsumer vc, Matrix4f mat, Matrix3f norm, CachedMorphTexture cached, int packedLight) {
        int w = cached.width;
        int h = cached.height;
        boolean[][] opaque = cached.opaque;

        float zFront = 0.5F + 1.0F / 32.0F;
        float zBack = 0.5F - 1.0F / 32.0F;

        emitTexturedQuad(vc, mat, norm,
                0, 0, zFront, 0, 1,
                1, 0, zFront, 1, 1,
                1, 1, zFront, 1, 0,
                0, 1, zFront, 0, 0,
                0, 0, 1, packedLight);

        emitTexturedQuad(vc, mat, norm,
                0, 1, zBack, 0, 0,
                1, 1, zBack, 1, 0,
                1, 0, zBack, 1, 1,
                0, 0, zBack, 0, 1,
                0, 0, -1, packedLight);

        float pxW = 1.0F / w;
        float pxH = 1.0F / h;
        for (int py = 0; py < h; py++) {
            float yTop = 1.0F - py * pxH;
            float yBot = 1.0F - (py + 1) * pxH;
            float v0 = (py + 0.01F) / h;
            float v1 = (py + 0.99F) / h;

            for (int px = 0; px < w; px++) {
                if (!opaque[px][py]) continue;

                float xLeft = px * pxW;
                float xRight = (px + 1) * pxW;
                float u0 = (px + 0.01F) / w;
                float u1 = (px + 0.99F) / w;

                if (px == 0 || !opaque[px - 1][py]) {
                    emitTexturedQuad(vc, mat, norm,
                            xLeft, yBot, zBack, u0, v1,
                            xLeft, yBot, zFront, u0, v1,
                            xLeft, yTop, zFront, u0, v0,
                            xLeft, yTop, zBack, u0, v0,
                            -1, 0, 0, packedLight);
                }
                if (px == w - 1 || !opaque[px + 1][py]) {
                    emitTexturedQuad(vc, mat, norm,
                            xRight, yBot, zFront, u1, v1,
                            xRight, yBot, zBack, u1, v1,
                            xRight, yTop, zBack, u1, v0,
                            xRight, yTop, zFront, u1, v0,
                            1, 0, 0, packedLight);
                }
                if (py == 0 || !opaque[px][py - 1]) {
                    emitTexturedQuad(vc, mat, norm,
                            xLeft, yTop, zFront, u0, v0,
                            xRight, yTop, zFront, u1, v0,
                            xRight, yTop, zBack, u1, v0,
                            xLeft, yTop, zBack, u0, v0,
                            0, 1, 0, packedLight);
                }
                if (py == h - 1 || !opaque[px][py + 1]) {
                    emitTexturedQuad(vc, mat, norm,
                            xLeft, yBot, zBack, u0, v1,
                            xRight, yBot, zBack, u1, v1,
                            xRight, yBot, zFront, u1, v1,
                            xLeft, yBot, zFront, u0, v1,
                            0, -1, 0, packedLight);
                }
            }
        }
    }

    private static void emitTexturedQuad(
            VertexConsumer vc, Matrix4f mat, Matrix3f norm,
            float x0, float y0, float z0, float u0, float v0,
            float x1, float y1, float z1, float u1, float v1,
            float x2, float y2, float z2, float u2, float v2,
            float x3, float y3, float z3, float u3, float v3,
            float nx, float ny, float nz, int light) {
        vc.vertex(mat, x0, y0, z0).color(255, 255, 255, 255).uv(u0, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(norm, nx, ny, nz).endVertex();
        vc.vertex(mat, x1, y1, z1).color(255, 255, 255, 255).uv(u1, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(norm, nx, ny, nz).endVertex();
        vc.vertex(mat, x2, y2, z2).color(255, 255, 255, 255).uv(u2, v2).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(norm, nx, ny, nz).endVertex();
        vc.vertex(mat, x3, y3, z3).color(255, 255, 255, 255).uv(u3, v3).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(norm, nx, ny, nz).endVertex();
    }

    private static CachedMorphTexture getOrBuildTexture(AbstractClientPlayer player, ItemStack tool, boolean skinMimic) {
        ResourceLocation skinLoc = player.getSkinTextureLocation();
        Item item = tool.getItem();
        ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(item);
        if (itemId == null) return null;

        HumanoidArm arm = player.getMainArm();
        String cacheKey = skinMimic
                ? (skinLoc + "|" + itemId + "|" + arm.name() + "|SKIN")
                : ("VANILLA|" + itemId);
        CachedMorphTexture existing = CACHE.get(cacheKey);
        if (existing != null) {
            return existing;
        }

        Minecraft mc = Minecraft.getInstance();
        BakedModel model = mc.getItemRenderer().getModel(tool, player.level(), player, 0);
        TextureAtlasSprite sprite = model.getParticleIcon();
        if (sprite == null || sprite.contents().byMipLevel == null || sprite.contents().byMipLevel.length == 0) {
            return null;
        }
        NativeImage toolImg = sprite.contents().byMipLevel[0];
        int tw = Math.min(toolImg.getWidth(), 32);
        int th = Math.min(toolImg.getHeight(), 32);
        if (tw <= 0 || th <= 0) return null;

        if (!skinMimic) {
            // 原版材质模式：直接提取武器/工具本身的原版像素色彩，保留微颗粒重组动画
            NativeImage outImg = new NativeImage(tw, th, false);
            boolean[][] opaqueMask = new boolean[tw][th];
            List<VoxelPixel> pixels = new ArrayList<>();
            long sumR = 0L, sumG = 0L, sumB = 0L;
            for (int y = 0; y < th; y++) {
                for (int x = 0; x < tw; x++) {
                    int toolAbgr = toolImg.getPixelRGBA(x, y);
                    if (((toolAbgr >>> 24) & 0xFF) <= 128) {
                        outImg.setPixelRGBA(x, y, 0x00000000);
                        opaqueMask[x][y] = false;
                        continue;
                    }
                    opaqueMask[x][y] = true;
                    int tr = toolAbgr & 0xFF;
                    int tg = (toolAbgr >>> 8) & 0xFF;
                    int tb = (toolAbgr >>> 16) & 0xFF;
                    pixels.add(new VoxelPixel(x, y, tr, tg, tb));
                    sumR += tr; sumG += tg; sumB += tb;
                    outImg.setPixelRGBA(x, y, (0xFF << 24) | (tb << 16) | (tg << 8) | tr);
                }
            }
            pixels.sort(Comparator.comparingInt(p -> p.x + (th - 1 - p.y)));
            DynamicTexture dynTex = new DynamicTexture(outImg);
            ResourceLocation dynLoc = mc.getTextureManager().register(
                    MorphToolMod.MOD_ID + "_vanilla_morph_" + (dynamicCounter++), dynTex);
            int cnt = Math.max(1, pixels.size());
            CachedMorphTexture built = new CachedMorphTexture(
                    dynLoc, tw, th, opaqueMask, pixels,
                    Mth.clamp((int) (sumR / cnt), 0, 255),
                    Mth.clamp((int) (sumG / cnt), 0, 255),
                    Mth.clamp((int) (sumB / cnt), 0, 255));
            CACHE.put(cacheKey, built);
            return built;
        }

        NativeImage skinImg = downloadSkinImage(mc, skinLoc);
        if (skinImg == null) {
            return null;
        }

        try {
            int sw = skinImg.getWidth();
            int sh = skinImg.getHeight();
            boolean is64x64 = sh >= sw;

            boolean useLeftArm = (arm == HumanoidArm.LEFT) && is64x64;
            int baseU0 = useLeftArm ? 32 : 40;
            int baseV0 = useLeftArm ? 52 : 20;
            int sleeveU0 = useLeftArm ? 48 : 40;
            int sleeveV0 = useLeftArm ? 52 : 36;

            double lumSum = 0.0;
            int opaqueCount = 0;
            for (int y = 0; y < th; y++) {
                for (int x = 0; x < tw; x++) {
                    int abgr = toolImg.getPixelRGBA(x, y);
                    if (((abgr >>> 24) & 0xFF) > 128) {
                        int r = abgr & 0xFF;
                        int g = (abgr >>> 8) & 0xFF;
                        int b = (abgr >>> 16) & 0xFF;
                        lumSum += (0.299 * r + 0.587 * g + 0.114 * b) / 255.0;
                        opaqueCount++;
                    }
                }
            }
            double avgLum = opaqueCount > 0 ? Math.max(0.2, lumSum / opaqueCount) : 0.5;

            NativeImage outImg = new NativeImage(tw, th, false);
            boolean[][] opaqueMask = new boolean[tw][th];
            List<VoxelPixel> pixels = new ArrayList<>();
            long sumR = 0L, sumG = 0L, sumB = 0L;

            for (int y = 0; y < th; y++) {
                for (int x = 0; x < tw; x++) {
                    int toolAbgr = toolImg.getPixelRGBA(x, y);
                    if (((toolAbgr >>> 24) & 0xFF) <= 128) {
                        outImg.setPixelRGBA(x, y, 0x00000000);
                        opaqueMask[x][y] = false;
                        continue;
                    }
                    opaqueMask[x][y] = true;

                    int tr = toolAbgr & 0xFF;
                    int tg = (toolAbgr >>> 8) & 0xFF;
                    int tb = (toolAbgr >>> 16) & 0xFF;
                    double toolLum = (0.299 * tr + 0.587 * tg + 0.114 * tb) / 255.0;
                    double relShade = Mth.clamp(toolLum / avgLum, 0.72, 1.25);

                    int armPxX = (x * 16) / tw;
                    int armPxY = (y * 12) / th;
                    int su = Mth.clamp((baseU0 + armPxX) * sw / 64, 0, sw - 1);
                    int sv = Mth.clamp((baseV0 + armPxY) * sh / (is64x64 ? 64 : 32), 0, sh - 1);

                    int skinAbgr = skinImg.getPixelRGBA(su, sv);
                    int sr = skinAbgr & 0xFF;
                    int sg = (skinAbgr >>> 8) & 0xFF;
                    int sb = (skinAbgr >>> 16) & 0xFF;

                    if (is64x64) {
                        int ssu = Mth.clamp((sleeveU0 + armPxX) * sw / 64, 0, sw - 1);
                        int ssv = Mth.clamp((sleeveV0 + armPxY) * sh / 64, 0, sh - 1);
                        int sleeveAbgr = skinImg.getPixelRGBA(ssu, ssv);
                        int sleeveA = (sleeveAbgr >>> 24) & 0xFF;
                        if (sleeveA > 16) {
                            float alpha = sleeveA / 255.0F;
                            int slR = sleeveAbgr & 0xFF;
                            int slG = (sleeveAbgr >>> 8) & 0xFF;
                            int slB = (sleeveAbgr >>> 16) & 0xFF;
                            sr = Math.round(sr * (1.0F - alpha) + slR * alpha);
                            sg = Math.round(sg * (1.0F - alpha) + slG * alpha);
                            sb = Math.round(sb * (1.0F - alpha) + slB * alpha);
                        }
                    }

                    double edgeBoost = (relShade - 1.0) * 26.0;
                    int fr = Mth.clamp((int) Math.round(sr * relShade + edgeBoost), 0, 255);
                    int fg = Mth.clamp((int) Math.round(sg * relShade + edgeBoost), 0, 255);
                    int fb = Mth.clamp((int) Math.round(sb * relShade + edgeBoost), 0, 255);

                    pixels.add(new VoxelPixel(x, y, fr, fg, fb));
                    sumR += sr; sumG += sg; sumB += sb;
                    outImg.setPixelRGBA(x, y, (0xFF << 24) | (fb << 16) | (fg << 8) | fr);
                }
            }

            pixels.sort(Comparator.comparingInt(p -> p.x + (th - 1 - p.y)));

            DynamicTexture dynTex = new DynamicTexture(outImg);
            ResourceLocation dynLoc = mc.getTextureManager().register(
                    MorphToolMod.MOD_ID + "_skin_morph_" + (dynamicCounter++), dynTex);

            int cnt = Math.max(1, pixels.size());
            int armR = Mth.clamp((int) (sumR / cnt), 0, 255);
            int armG = Mth.clamp((int) (sumG / cnt), 0, 255);
            int armB = Mth.clamp((int) (sumB / cnt), 0, 255);
            CachedMorphTexture built = new CachedMorphTexture(dynLoc, tw, th, opaqueMask, pixels, armR, armG, armB);
            CACHE.put(cacheKey, built);
            return built;
        } finally {
            skinImg.close();
        }
    }

    private static NativeImage downloadSkinImage(Minecraft mc, ResourceLocation skinLoc) {
        AbstractTexture tex = mc.getTextureManager().getTexture(skinLoc);
        if (tex == null) return null;
        tex.bind();
        int width = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
        int height = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
        if (width < 32 || height < 32 || width > 1024 || height > 1024) {
            return null;
        }
        NativeImage img = new NativeImage(width, height, false);
        img.downloadTexture(0, false);
        return img;
    }

    private record VoxelPixel(int x, int y, int r, int g, int b) {}
    private record CachedMorphTexture(ResourceLocation textureLocation, int width, int height, boolean[][] opaque, List<VoxelPixel> sortedPixels, int armR, int armG, int armB) {}
}
