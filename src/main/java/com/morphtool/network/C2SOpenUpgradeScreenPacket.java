package com.morphtool.network;

import com.morphtool.menu.MorphUpgradeMenu;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkHooks;

import java.util.function.Supplier;

public class C2SOpenUpgradeScreenPacket {
    public static void encode(C2SOpenUpgradeScreenPacket msg, FriendlyByteBuf buf) {}

    public static C2SOpenUpgradeScreenPacket decode(FriendlyByteBuf buf) {
        return new C2SOpenUpgradeScreenPacket();
    }

    public static void handle(C2SOpenUpgradeScreenPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player == null) return;

            NetworkHooks.openScreen(player, new SimpleMenuProvider(
                    (id, inv, p) -> new MorphUpgradeMenu(id, inv),
                    Component.translatable("gui.morphtool.upgrade.title")
            ));
        });
        ctx.setPacketHandled(true);
    }
}
