package com.morphtool.client;

import com.morphtool.MorphToolMod;
import com.morphtool.capability.IMorphToolData;
import com.morphtool.capability.MorphToolCapability;
import com.morphtool.network.C2SOpenUpgradeScreenPacket;
import com.morphtool.network.C2SSwitchSlotIndexPacket;
import com.morphtool.network.C2SToggleMorphSlotPacket;
import com.morphtool.network.ModNetwork;
import com.morphtool.util.MorphToolSelector;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

@Mod.EventBusSubscriber(modid = MorphToolMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ClientEvents {
    private static final double ENTITY_RAYCAST_REACH = 5.0D;
    private static int lastSentSlot = -2;
    private static long lastCombatTimeMs = 0L;
    private static long lastGrassPierceAttackMs = 0L;
    private static final long GRASS_BREAK_GUARD_MS = 260L;
    private static final long COMBAT_HOLD_MS = 650L;

    private ClientEvents() {}

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        AbstractClientPlayer player = mc.player;
        if (player == null || mc.level == null) return;

        MorphToolCapability.get(player).ifPresent(data -> {
            // 按下 0 键切换第 10 格
            while (ModKeyBindings.TOGGLE_MORPH_SLOT.consumeClick()) {
                boolean nextActive = !data.isActive();
                data.setActive(nextActive);
                if (nextActive && data.hasAnyTool()) {
                    MorphHandRenderer.triggerLocalMorph(player, ItemStack.EMPTY, true);
                }
                ModNetwork.sendToServer(new C2SToggleMorphSlotPacket(nextActive, player.getInventory().selected));
            }

            // 处于第 10 格时，按下原版 1~9 快捷栏键则切回原版槽位
            if (data.isActive() && mc.screen == null) {
                for (int i = 0; i < 9; i++) {
                    if (mc.options.keyHotbarSlots[i].isDown()) {
                        data.setActive(false);
                        player.getInventory().selected = i;
                        ModNetwork.sendToServer(new C2SToggleMorphSlotPacket(false, i));
                        break;
                    }
                }
            }

            // 自动检测逻辑（生物优先级高于一切方块）
            if (mc.screen == null && data.hasAnyTool()) {
                int detectedSlot = detectBestSlot(mc, player, data);
                if (detectedSlot >= 0 && detectedSlot != data.getActiveSlotIndex()) {
                    ItemStack prevTool = data.getCurrentTool();
                    data.setActiveSlotIndex(detectedSlot);
                    if (data.isActive()) {
                        MorphHandRenderer.triggerLocalMorph(player, prevTool, false);
                    }
                    if (detectedSlot != lastSentSlot) {
                        lastSentSlot = detectedSlot;
                        ModNetwork.sendToServer(new C2SSwitchSlotIndexPacket(detectedSlot));
                    }
                }
            }
        });
    }

    /**
     * 目标匹配优先级：
     * 1. 【最高优先级】准心穿透射线检测生物（无视前方杂草、花朵、藤蔓或任何阻挡方块，只要准心在生物上就切武器）
     * 2. 【次高优先级】近身身位感应（玩家周围设定身位范围内存在生物时自动切武器）
     * 3. 【常规优先级】准心对准的方块匹配（镐/斧/铲/锄/剪刀）
     */
    private static int detectBestSlot(Minecraft mc, AbstractClientPlayer player, IMorphToolData data) {
        // 1. 穿透所有方块的准心生物检测
        LivingEntity aimedEntity = raycastLivingEntityIgnoringBlocks(player, ENTITY_RAYCAST_REACH);
        if (aimedEntity != null) {
            int weaponSlot = MorphToolSelector.selectBestSlotForEntity(data, player, aimedEntity);
            if (weaponSlot >= 0) {
                lastCombatTimeMs = System.currentTimeMillis();
                return weaponSlot;
            }
        }

        // 2. 生物周围 N 身位感应
        int proximityRange = data.getCombatProximityRange();
        if (proximityRange > 0 && mc.level != null) {
            LivingEntity nearbyMob = findNearestLivingEntity(player, proximityRange);
            if (nearbyMob != null) {
                int weaponSlot = MorphToolSelector.selectBestSlotForEntity(data, player, nearbyMob);
                if (weaponSlot >= 0) {
                    return weaponSlot;
                }
            }
        }

        // 2.5 战斗防抖：刚锁定/交战生物后的 650ms 内（除非正在按住左键挖方块），避免跳劈扫过树叶/草时误切工具
        boolean isMiningBlock = mc.options.keyAttack.isDown() && mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK;
        if (!isMiningBlock && (System.currentTimeMillis() - lastCombatTimeMs) < COMBAT_HOLD_MS) {
            return -1;
        }

        // 3. 方块检测
        HitResult hit = mc.hitResult;
        if (hit != null && hit.getType() == HitResult.Type.BLOCK && hit instanceof BlockHitResult blockHit && mc.level != null) {
            BlockState state = mc.level.getBlockState(blockHit.getBlockPos());
            return MorphToolSelector.selectBestSlotForBlock(data, player, mc.level, blockHit.getBlockPos(), state);
        }

        return -1;
    }

    private static LivingEntity raycastLivingEntityIgnoringBlocks(AbstractClientPlayer player, double reach) {
        Vec3 eyePos = player.getEyePosition(1.0F);
        Vec3 lookVec = player.getViewVector(1.0F);
        Vec3 endPos = eyePos.add(lookVec.scale(reach));
        AABB searchBox = player.getBoundingBox().expandTowards(lookVec.scale(reach)).inflate(1.0D);

        EntityHitResult hit = ProjectileUtil.getEntityHitResult(
                player,
                eyePos,
                endPos,
                searchBox,
                e -> e instanceof LivingEntity living
                        && living.isAlive()
                        && !living.isSpectator()
                        && living.isPickable()
                        && !(living instanceof ArmorStand),
                reach * reach
        );
        return (hit != null && hit.getEntity() instanceof LivingEntity living) ? living : null;
    }

    private static LivingEntity findNearestLivingEntity(AbstractClientPlayer player, int rangeBlocks) {
        double radius = rangeBlocks + 0.5D;
        AABB box = player.getBoundingBox().inflate(radius);
        List<LivingEntity> nearby = player.level().getEntitiesOfClass(
                LivingEntity.class,
                box,
                e -> e != player
                        && e.isAlive()
                        && !e.isSpectator()
                        && !(e instanceof ArmorStand)
                        && !(e instanceof TamableAnimal pet && pet.isOwnedBy(player))
                        && e.distanceTo(player) <= radius
        );
        LivingEntity closest = null;
        double bestDistSq = Double.MAX_VALUE;
        for (LivingEntity entity : nearby) {
            double d = entity.distanceToSqr(player);
            if (d < bestDistSq) {
                bestDistSq = d;
                closest = entity;
            }
        }
        return closest;
    }


    /**
     * 隔草打怪机制（增强版）：
     * 1. 处于「万化臂」栏位且左键落点是无碰撞体积的方块（草、高草、花朵、藤蔓、蕨类、作物、蛛网等）时，
     *    先做精准射线检测，若因高草遮挡导致幼年/小型生物擦边未命中，再做小幅容错（+0.28格）匹配可达生物。
     * 2. 严格检测实心墙体遮挡（ClipContext.Block.COLLIDER），绝不隔墙打怪。
     * 3. 刚隔草击中生物后的 260ms 内自动拦截按住左键引发的连带打草（continueAttack），避免把草误砍或二次重置攻速条。
     */
    @SubscribeEvent
    public static void onAttackInput(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isAttack() || event.getHand() != InteractionHand.MAIN_HAND) return;
        Minecraft mc = Minecraft.getInstance();
        AbstractClientPlayer player = mc.player;
        if (player == null || mc.level == null || mc.gameMode == null || mc.screen != null) return;

        HitResult hit = mc.hitResult;
        if (!(hit instanceof BlockHitResult blockHit) || hit.getType() != HitResult.Type.BLOCK) {
            return;
        }

        BlockState hitState = mc.level.getBlockState(blockHit.getBlockPos());
        // 仅穿透无碰撞箱的方块（草、花、藤蔓、作物、蕨类等），绝不穿实心墙
        if (!hitState.getCollisionShape(mc.level, blockHit.getBlockPos()).isEmpty()) {
            return;
        }

        MorphToolCapability.get(player).ifPresent(data -> {
            if (!data.isActive()) return;

            long now = System.currentTimeMillis();
            // 刚隔草打完怪的 260ms 内，若因鼠标多按了 1~2 tick 触发 continueAttack，直接拦住不让它顺手打断草
            if ((now - lastGrassPierceAttackMs) < GRASS_BREAK_GUARD_MS) {
                event.setCanceled(true);
                event.setSwingHand(false);
                return;
            }

            double reach = player.getEntityReach();
            Vec3 eyePos = player.getEyePosition(1.0F);
            Vec3 lookVec = player.getViewVector(1.0F);
            Vec3 maxEnd = eyePos.add(lookVec.scale(reach));

            // 先检测实心碰撞体遮挡，确保不会隔墙打怪
            BlockHitResult solidClip = mc.level.clip(new ClipContext(
                    eyePos, maxEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            Vec3 clippedEnd = (solidClip.getType() != HitResult.Type.MISS) ? solidClip.getLocation() : maxEnd;
            double maxDistSq = eyePos.distanceToSqr(clippedEnd);

            LivingEntity target = findEntityAlongRay(player, eyePos, clippedEnd, lookVec, reach, maxDistSq);
            if (target != null) {
                // 若当前还未切到武器，立即同步切为武器再攻击
                if (data.hasAnyTool()) {
                    int weaponSlot = MorphToolSelector.selectBestSlotForEntity(data, player, target);
                    if (weaponSlot >= 0 && weaponSlot != data.getActiveSlotIndex()) {
                        ItemStack prevTool = data.getCurrentTool();
                        data.setActiveSlotIndex(weaponSlot);
                        MorphHandRenderer.triggerLocalMorph(player, prevTool, false);
                        if (weaponSlot != lastSentSlot) {
                            lastSentSlot = weaponSlot;
                            ModNetwork.sendToServer(new C2SSwitchSlotIndexPacket(weaponSlot));
                        }
                    }
                }
                lastCombatTimeMs = now;
                lastGrassPierceAttackMs = now;
                mc.gameMode.attack(player, target);
                event.setCanceled(true);
                event.setSwingHand(true);
            }
        });
    }

    private static LivingEntity findEntityAlongRay(
            AbstractClientPlayer player,
            Vec3 eyePos,
            Vec3 clippedEnd,
            Vec3 lookVec,
            double reach,
            double maxDistSq) {
        AABB searchBox = player.getBoundingBox().expandTowards(lookVec.scale(reach)).inflate(1.0D);

        // 1. 优先精准射线命中
        EntityHitResult exactHit = ProjectileUtil.getEntityHitResult(
                player,
                eyePos,
                clippedEnd,
                searchBox,
                e -> e instanceof LivingEntity living
                        && living.isAlive()
                        && !living.isSpectator()
                        && living.isPickable()
                        && !(living instanceof ArmorStand),
                maxDistSq
        );
        if (exactHit != null && exactHit.getEntity() instanceof LivingEntity living) {
            return living;
        }

        // 2. 草丛遮挡小体型生物（如小牛/鸡/蠹虫）时的微容错匹配（+0.28格，严格在可达范围与实心墙之前）
        List<LivingEntity> candidates = player.level().getEntitiesOfClass(
                LivingEntity.class,
                searchBox,
                e -> e != player
                        && e.isAlive()
                        && !e.isSpectator()
                        && e.isPickable()
                        && !(e instanceof ArmorStand)
                        && !(e instanceof TamableAnimal pet && pet.isOwnedBy(player))
                        && player.canReach(e, 0.0D)
        );
        LivingEntity best = null;
        double bestDistSq = maxDistSq;
        for (LivingEntity candidate : candidates) {
            AABB expanded = candidate.getBoundingBox().inflate(candidate.getPickRadius() + 0.28D);
            var hitOpt = expanded.clip(eyePos, clippedEnd);
            if (hitOpt.isPresent()) {
                double dSq = eyePos.distanceToSqr(hitOpt.get());
                if (dSq < bestDistSq) {
                    bestDistSq = dSq;
                    best = candidate;
                }
            }
        }
        return best;
    }

    @SubscribeEvent
    public static void onMouseScroll(InputEvent.MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        AbstractClientPlayer player = mc.player;
        if (player == null || mc.screen != null || player.isSpectator()) return;

        double delta = event.getScrollDelta();
        if (delta == 0.0D) return;

        MorphToolCapability.get(player).ifPresent(data -> {
            int selected = player.getInventory().selected;
            if (data.isActive()) {
                event.setCanceled(true);
                int nextSlot = delta < 0 ? 0 : 8;
                data.setActive(false);
                player.getInventory().selected = nextSlot;
                ModNetwork.sendToServer(new C2SToggleMorphSlotPacket(false, nextSlot));
            } else if (selected == 8 && delta < 0) {
                event.setCanceled(true);
                data.setActive(true);
                if (data.hasAnyTool()) {
                    MorphHandRenderer.triggerLocalMorph(player, ItemStack.EMPTY, true);
                }
                ModNetwork.sendToServer(new C2SToggleMorphSlotPacket(true, 8));
            } else if (selected == 0 && delta > 0) {
                event.setCanceled(true);
                data.setActive(true);
                if (data.hasAnyTool()) {
                    MorphHandRenderer.triggerLocalMorph(player, ItemStack.EMPTY, true);
                }
                ModNetwork.sendToServer(new C2SToggleMorphSlotPacket(true, 0));
            }
        });
    }

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof InventoryScreen invScreen) {
            int btnX = invScreen.getGuiLeft() + 126;
            int btnY = invScreen.getGuiTop() + 61;

            Button upgradeBtn = Button.builder(
                            Component.translatable("gui.morphtool.inventory_button"),
                            btn -> ModNetwork.sendToServer(new C2SOpenUpgradeScreenPacket()))
                    .bounds(btnX, btnY, 44, 16)
                    .build();

            event.addListener(upgradeBtn);
        }
    }
}
