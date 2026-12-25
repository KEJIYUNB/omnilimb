package com.morphtool.menu;

import com.morphtool.capability.IMorphToolData;
import com.morphtool.capability.MorphToolCapability;
import com.morphtool.network.ModNetwork;
import com.morphtool.util.MorphToolSelector;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * 9 格自由幻化工具栏容器：
 * - 初始全空，支持按任意顺序自由放入与取出各类工具（镐/斧/铲/锄/剑/剪刀等，不含盾牌）
 * - 附魔直接跟随放入的工具本体，无需合并，随时可取出到附魔台或铁砧加工
 */
public class MorphUpgradeMenu extends AbstractContainerMenu {
    private final Player player;
    private final MorphSlotsContainer morphContainer;

    public MorphUpgradeMenu(int containerId, Inventory playerInv) {
        super(ModMenus.MORPH_UPGRADE_MENU.get(), containerId);
        this.player = playerInv.player;
        this.morphContainer = new MorphSlotsContainer(player);

        // 9 个自由工具槽位
        for (int i = 0; i < IMorphToolData.SLOT_COUNT; i++) {
            this.addSlot(new MorphToolSlot(morphContainer, i, 8 + i * 18, 26));
        }

        // 玩家背包（3 行 x 9 列）
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInv, col + row * 9 + 9, 8 + col * 18, 102 + row * 18));
            }
        }
        // 玩家快捷栏
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInv, col, 8 + col * 18, 160));
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            result = stack.copy();
            if (index < IMorphToolData.SLOT_COUNT) {
                if (!this.moveItemStackTo(stack, IMorphToolData.SLOT_COUNT, this.slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } else {
                if (!MorphToolSelector.isValidMorphTool(stack)) {
                    return ItemStack.EMPTY;
                }
                if (!this.moveItemStackTo(stack, 0, IMorphToolData.SLOT_COUNT, false)) {
                    return ItemStack.EMPTY;
                }
            }
            if (stack.isEmpty()) {
                slot.set(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
        }
        return result;
    }

    private static class MorphToolSlot extends Slot {
        public MorphToolSlot(Container container, int slot, int x, int y) {
            super(container, slot, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return MorphToolSelector.isValidMorphTool(stack);
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }
    }

    private static class MorphSlotsContainer implements Container {
        private final Player player;

        public MorphSlotsContainer(Player player) {
            this.player = player;
        }

        @Override
        public int getContainerSize() {
            return IMorphToolData.SLOT_COUNT;
        }

        @Override
        public boolean isEmpty() {
            return MorphToolCapability.get(player).map(d -> !d.hasAnyTool()).orElse(true);
        }

        @Override
        public ItemStack getItem(int slot) {
            return MorphToolCapability.get(player).map(d -> d.getSlot(slot)).orElse(ItemStack.EMPTY);
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            ItemStack current = getItem(slot);
            if (current.isEmpty() || amount <= 0) return ItemStack.EMPTY;
            ItemStack split = current.split(amount);
            if (current.isEmpty()) {
                setItem(slot, ItemStack.EMPTY);
            } else {
                setChanged();
            }
            return split;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            ItemStack current = getItem(slot);
            if (current.isEmpty()) return ItemStack.EMPTY;
            MorphToolCapability.get(player).ifPresent(d -> d.setSlot(slot, ItemStack.EMPTY));
            return current;
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            MorphToolCapability.get(player).ifPresent(d -> d.setSlot(slot, stack));
            setChanged();
        }

        @Override
        public void setChanged() {
            if (player instanceof ServerPlayer serverPlayer) {
                ModNetwork.syncToSelfAndTracking(serverPlayer);
            }
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }

        @Override
        public void clearContent() {
            MorphToolCapability.get(player).ifPresent(d -> {
                for (int i = 0; i < IMorphToolData.SLOT_COUNT; i++) {
                    d.setSlot(i, ItemStack.EMPTY);
                }
            });
            setChanged();
        }
    }
}
