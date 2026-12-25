package com.morphtool.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.morphtool.MorphToolMod;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = MorphToolMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ModKeyBindings {
    public static final KeyMapping TOGGLE_MORPH_SLOT = new KeyMapping(
            "key.morphtool.toggle_slot",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_0,
            "key.categories.morphtool"
    );

    private ModKeyBindings() {}

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(TOGGLE_MORPH_SLOT);
    }
}
