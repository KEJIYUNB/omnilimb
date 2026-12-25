package com.morphtool;

import com.morphtool.capability.IMorphToolData;
import com.morphtool.client.MorphUpgradeScreen;
import com.morphtool.menu.ModMenus;
import com.morphtool.network.ModNetwork;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(MorphToolMod.MOD_ID)
public class MorphToolMod {
    public static final String MOD_ID = "morphtool";

    public MorphToolMod() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();

        ModMenus.MENUS.register(modEventBus);
        modEventBus.addListener(this::onCommonSetup);
        modEventBus.addListener(this::onRegisterCapabilities);

        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                modEventBus.addListener(this::onClientSetup));
    }

    private void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(ModNetwork::register);
    }

    private void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
        event.register(IMorphToolData.class);
    }

    private void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() ->
                MenuScreens.register(ModMenus.MORPH_UPGRADE_MENU.get(), MorphUpgradeScreen::new));
    }
}
