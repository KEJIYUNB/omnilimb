package com.morphtool.util;

import com.morphtool.capability.CombatPreference;
import com.morphtool.capability.IMorphToolData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.IForgeShearable;
import net.minecraftforge.common.IPlantable;
import net.minecraftforge.common.ToolActions;

public final class MorphToolSelector {
    private MorphToolSelector() {}

    public static boolean isValidMorphTool(ItemStack stack) {
        if (stack.isEmpty()) return false;
        Item item = stack.getItem();
        if (item instanceof ShieldItem) return false;

        return item instanceof PickaxeItem
                || item instanceof AxeItem
                || item instanceof ShovelItem
                || item instanceof HoeItem
                || item instanceof SwordItem
                || item instanceof ShearsItem
                || item instanceof DiggerItem
                || item instanceof TieredItem
                || stack.canPerformAction(ToolActions.PICKAXE_DIG)
                || stack.canPerformAction(ToolActions.AXE_DIG)
                || stack.canPerformAction(ToolActions.SHOVEL_DIG)
                || stack.canPerformAction(ToolActions.HOE_DIG)
                || stack.canPerformAction(ToolActions.SHEARS_DIG)
                || stack.canPerformAction(ToolActions.SWORD_DIG);
    }

    /**
     * 智能方块工具选择（兼顾铲子右键土径 vs 锄头右键耕地）：
     * 1. 可耕作泥土/草方块上：
     *    - 若副手拿着种子/作物、或目标方块紧邻农田/水源、或玩家潜行：自动选【锄头】方便耕地；
     *    - 否则默认选【铲子】（左键高速挖土，右键直接铺设草径/土径）！
     * 2. 羊毛/树叶/蜘蛛网/藤蔓：优先【剪刀】。
     * 3. 其他方块：自动选出挖掘速度最快且采集等级匹配的槽位。
     */
    public static int selectBestSlotForBlock(IMorphToolData data, Player player, Level level, BlockPos pos, BlockState state) {
        // 1. 泥土/草方块：铲子 vs 锄头智能上下文区分
        if (isTillableDirt(state)) {
            boolean wantHoe = player.isShiftKeyDown()
                    || isHoldingPlantableInOffhand(player)
                    || isAdjacentToFarmlandOrWater(level, pos);
            if (wantHoe) {
                int hoeSlot = findBestMatching(data, s -> s.getItem() instanceof HoeItem || s.canPerformAction(ToolActions.HOE_DIG));
                if (hoeSlot >= 0) return hoeSlot;
            }
        }

        // 2. 潜行对准草/高草/蕨类/海草/枯萎灌木等 -> 优先切换剪刀以便完整采集
        if (player.isShiftKeyDown() && isShearableGrass(state)) {
            int shearsSlot = findBestMatching(data, s -> s.getItem() instanceof ShearsItem || s.canPerformAction(ToolActions.SHEARS_DIG));
            if (shearsSlot >= 0) return shearsSlot;
        }

        // 2.5 羊毛 / 树叶 / 蜘蛛网 / 藤蔓等剪刀专属方块 -> 若放了剪刀则优先剪刀
        if (state.is(BlockTags.WOOL) || state.is(BlockTags.LEAVES)
                || state.is(Blocks.COBWEB) || state.is(Blocks.VINE) || state.is(Blocks.GLOW_LICHEN)) {
            int shearsSlot = findBestMatching(data, s -> s.getItem() instanceof ShearsItem || s.canPerformAction(ToolActions.SHEARS_DIG));
            if (shearsSlot >= 0) return shearsSlot;
        }

        // 3. 通用最优挖掘速度 + 正确工具匹配
        int bestIndex = -1;
        float bestScore = 1.0F;

        for (int i = 0; i < IMorphToolData.SLOT_COUNT; i++) {
            ItemStack stack = data.getSlot(i);
            if (stack.isEmpty()) continue;

            float speed = stack.getDestroySpeed(state);
            boolean correct = stack.isCorrectToolForDrops(state);
            float score = speed + (correct ? 50.0F : 0.0F);
            if (speed > 1.0F || correct) {
                if (score > bestScore) {
                    bestScore = score;
                    bestIndex = i;
                }
            }
        }
        return bestIndex;
    }

    private static boolean isShearableGrass(BlockState state) {
        return state.is(Blocks.GRASS)
                || state.is(Blocks.TALL_GRASS)
                || state.is(Blocks.FERN)
                || state.is(Blocks.LARGE_FERN)
                || state.is(Blocks.SEAGRASS)
                || state.is(Blocks.TALL_SEAGRASS)
                || state.is(Blocks.DEAD_BUSH)
                || state.is(Blocks.HANGING_ROOTS)
                || state.is(Blocks.NETHER_SPROUTS)
                || state.is(Blocks.TWISTING_VINES)
                || state.is(Blocks.TWISTING_VINES_PLANT)
                || state.is(Blocks.WEEPING_VINES)
                || state.is(Blocks.WEEPING_VINES_PLANT);
    }

    private static boolean isTillableDirt(BlockState state) {
        return state.is(Blocks.GRASS_BLOCK)
                || state.is(Blocks.DIRT)
                || state.is(Blocks.COARSE_DIRT)
                || state.is(Blocks.ROOTED_DIRT)
                || state.is(Blocks.DIRT_PATH);
    }

    private static boolean isHoldingPlantableInOffhand(Player player) {
        ItemStack offhand = player.getOffhandItem();
        if (offhand.isEmpty()) return false;
        return offhand.getItem() instanceof IPlantable;
    }

    private static boolean isAdjacentToFarmlandOrWater(Level level, BlockPos pos) {
        if (level == null) return false;
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            BlockPos neighbor = pos.relative(dir);
            BlockState ns = level.getBlockState(neighbor);
            if (ns.is(Blocks.FARMLAND) || ns.getFluidState().is(FluidTags.WATER)) {
                return true;
            }
        }
        return false;
    }

    public static int selectBestSlotForEntity(IMorphToolData data, Player player, Entity target) {
        if (player.isShiftKeyDown() && target instanceof IForgeShearable) {
            int shearsSlot = findBestMatching(data, s -> s.getItem() instanceof ShearsItem || s.canPerformAction(ToolActions.SHEARS_DIG));
            if (shearsSlot >= 0) return shearsSlot;
        }

        if (!(target instanceof LivingEntity)) {
            return -1;
        }

        CombatPreference pref = data.getCombatPreference();
        int primary = (pref == CombatPreference.AXE)
                ? findBestMatching(data, s -> s.getItem() instanceof AxeItem)
                : findBestMatching(data, s -> s.getItem() instanceof SwordItem);
        if (primary >= 0) return primary;

        return (pref == CombatPreference.AXE)
                ? findBestMatching(data, s -> s.getItem() instanceof SwordItem)
                : findBestMatching(data, s -> s.getItem() instanceof AxeItem);
    }

    private static int findBestMatching(IMorphToolData data, java.util.function.Predicate<ItemStack> predicate) {
        int bestIdx = -1;
        float bestRank = -1.0F;
        for (int i = 0; i < IMorphToolData.SLOT_COUNT; i++) {
            ItemStack stack = data.getSlot(i);
            if (!stack.isEmpty() && predicate.test(stack)) {
                float rank = getToolPowerRank(stack);
                if (rank > bestRank) {
                    bestRank = rank;
                    bestIdx = i;
                }
            }
        }
        return bestIdx;
    }

    private static float getToolPowerRank(ItemStack stack) {
        if (stack.getItem() instanceof TieredItem tiered) {
            return tiered.getTier().getLevel() * 100.0F + tiered.getTier().getSpeed() + tiered.getTier().getAttackDamageBonus();
        }
        return 1.0F;
    }
}
