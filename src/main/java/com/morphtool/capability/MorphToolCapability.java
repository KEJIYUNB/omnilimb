package com.morphtool.capability;

import com.morphtool.MorphToolMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.util.LazyOptional;

public final class MorphToolCapability {
    public static final Capability<IMorphToolData> INSTANCE =
            CapabilityManager.get(new CapabilityToken<>() {});

    public static final ResourceLocation ID =
            new ResourceLocation(MorphToolMod.MOD_ID, "morph_tool_data");

    private MorphToolCapability() {}

    public static LazyOptional<IMorphToolData> get(Player player) {
        return player.getCapability(INSTANCE);
    }
}
