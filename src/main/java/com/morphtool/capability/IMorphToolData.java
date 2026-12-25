package com.morphtool.capability;

import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

public interface IMorphToolData {
    int SLOT_COUNT = 9;
    int MAX_PROXIMITY_RANGE = 6;

    boolean isActive();
    void setActive(boolean active);

    int getActiveSlotIndex();
    void setActiveSlotIndex(int index);

    CombatPreference getCombatPreference();
    void setCombatPreference(CombatPreference pref);

    /**
     * 生物近身自动化形距离（单位：格/身位，0 表示关闭，1~6 表示身位范围）
     */
    int getCombatProximityRange();
    void setCombatProximityRange(int range);

    /**
     * 无需跳起平地暴击开关（开启后在万化臂栏位攻击生物无需跳跃即可触发 1.5 倍暴击）
     */
    boolean isStandingCritEnabled();
    void setStandingCritEnabled(boolean enabled);

    /**
     * 皮肤同色化形开关：开启时手臂化作与自身皮肤同色的武器；关闭时保留原版手臂，武器以原版材质微颗粒重组出现在手中
     */
    boolean isSkinMimicEnabled();
    void setSkinMimicEnabled(boolean enabled);

    NonNullList<ItemStack> getSlots();
    ItemStack getSlot(int index);
    void setSlot(int index, ItemStack stack);

    ItemStack getCurrentTool();
    boolean hasAnyTool();

    void copyFrom(IMorphToolData other);

    CompoundTag serializeNBT();
    void deserializeNBT(CompoundTag nbt);
}
