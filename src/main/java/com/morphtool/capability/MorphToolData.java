package com.morphtool.capability;

import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

public class MorphToolData implements IMorphToolData {
    private boolean active = false;
    private int activeSlotIndex = -1;
    private CombatPreference combatPreference = CombatPreference.SWORD;
    private int combatProximityRange = 2;
    private boolean standingCritEnabled = false;
    private boolean skinMimicEnabled = true;
    private final NonNullList<ItemStack> slots = NonNullList.withSize(SLOT_COUNT, ItemStack.EMPTY);

    @Override
    public boolean isActive() {
        return active;
    }

    @Override
    public void setActive(boolean active) {
        this.active = active;
    }

    @Override
    public int getActiveSlotIndex() {
        return activeSlotIndex;
    }

    @Override
    public void setActiveSlotIndex(int index) {
        if (index >= 0 && index < SLOT_COUNT && !slots.get(index).isEmpty()) {
            this.activeSlotIndex = index;
        } else {
            this.activeSlotIndex = findFirstNonEmptySlot();
        }
    }

    @Override
    public CombatPreference getCombatPreference() {
        return combatPreference;
    }

    @Override
    public void setCombatPreference(CombatPreference pref) {
        this.combatPreference = pref != null ? pref : CombatPreference.SWORD;
    }

    @Override
    public int getCombatProximityRange() {
        return combatProximityRange;
    }

    @Override
    public void setCombatProximityRange(int range) {
        this.combatProximityRange = Mth.clamp(range, 0, MAX_PROXIMITY_RANGE);
    }

    @Override
    public boolean isStandingCritEnabled() {
        return standingCritEnabled;
    }

    @Override
    public void setStandingCritEnabled(boolean enabled) {
        this.standingCritEnabled = enabled;
    }

    @Override
    public boolean isSkinMimicEnabled() {
        return skinMimicEnabled;
    }

    @Override
    public void setSkinMimicEnabled(boolean enabled) {
        this.skinMimicEnabled = enabled;
    }

    @Override
    public NonNullList<ItemStack> getSlots() {
        return slots;
    }

    @Override
    public ItemStack getSlot(int index) {
        if (index < 0 || index >= SLOT_COUNT) return ItemStack.EMPTY;
        return slots.get(index);
    }

    @Override
    public void setSlot(int index, ItemStack stack) {
        if (index < 0 || index >= SLOT_COUNT) return;
        slots.set(index, stack == null ? ItemStack.EMPTY : stack);
        ensureValidActiveIndex();
    }

    @Override
    public ItemStack getCurrentTool() {
        ensureValidActiveIndex();
        if (activeSlotIndex < 0 || activeSlotIndex >= SLOT_COUNT) {
            return ItemStack.EMPTY;
        }
        return slots.get(activeSlotIndex);
    }

    @Override
    public boolean hasAnyTool() {
        return findFirstNonEmptySlot() >= 0;
    }

    private void ensureValidActiveIndex() {
        if (activeSlotIndex >= 0 && activeSlotIndex < SLOT_COUNT && !slots.get(activeSlotIndex).isEmpty()) {
            return;
        }
        activeSlotIndex = findFirstNonEmptySlot();
    }

    private int findFirstNonEmptySlot() {
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (!slots.get(i).isEmpty()) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public void copyFrom(IMorphToolData other) {
        this.active = other.isActive();
        this.activeSlotIndex = other.getActiveSlotIndex();
        this.combatPreference = other.getCombatPreference();
        this.combatProximityRange = other.getCombatProximityRange();
        this.standingCritEnabled = other.isStandingCritEnabled();
        this.skinMimicEnabled = other.isSkinMimicEnabled();
        for (int i = 0; i < SLOT_COUNT; i++) {
            this.slots.set(i, other.getSlot(i).copy());
        }
        ensureValidActiveIndex();
    }

    @Override
    public CompoundTag serializeNBT() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("Active", active);
        tag.putInt("ActiveSlot", activeSlotIndex);
        tag.putString("CombatPref", combatPreference.getSerializedName());
        tag.putInt("CombatProximity", combatProximityRange);
        tag.putBoolean("StandingCrit", standingCritEnabled);
        tag.putBoolean("SkinMimic", skinMimicEnabled);

        ListTag list = new ListTag();
        for (int i = 0; i < SLOT_COUNT; i++) {
            ItemStack stack = slots.get(i);
            if (!stack.isEmpty()) {
                CompoundTag itemTag = new CompoundTag();
                itemTag.putByte("Slot", (byte) i);
                stack.save(itemTag);
                list.add(itemTag);
            }
        }
        tag.put("Slots", list);
        return tag;
    }

    @Override
    public void deserializeNBT(CompoundTag nbt) {
        this.active = nbt.getBoolean("Active");
        this.activeSlotIndex = nbt.contains("ActiveSlot") ? nbt.getInt("ActiveSlot") : -1;
        this.combatPreference = CombatPreference.byName(nbt.getString("CombatPref"));
        this.combatProximityRange = nbt.contains("CombatProximity")
                ? Mth.clamp(nbt.getInt("CombatProximity"), 0, MAX_PROXIMITY_RANGE)
                : 2;
        this.standingCritEnabled = nbt.getBoolean("StandingCrit");
        this.skinMimicEnabled = !nbt.contains("SkinMimic") || nbt.getBoolean("SkinMimic");

        for (int i = 0; i < SLOT_COUNT; i++) {
            slots.set(i, ItemStack.EMPTY);
        }

        ListTag list = nbt.getList("Slots", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag itemTag = list.getCompound(i);
            int slot = itemTag.getByte("Slot") & 0xFF;
            if (slot < SLOT_COUNT) {
                slots.set(slot, ItemStack.of(itemTag));
            }
        }
        ensureValidActiveIndex();
    }
}
