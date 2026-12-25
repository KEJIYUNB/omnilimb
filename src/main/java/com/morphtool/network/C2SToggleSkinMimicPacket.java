package com.morphtool.network;

import com.morphtool.capability.MorphToolCapability;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class C2SToggleSkinMimicPacket {
    public C2SToggleSkinMimicPacket() {}

    public static void encode(C2SToggleSkinMimicPacket msg, FriendlyByteBuf buf) {}

    public static C2SToggleSkinMimicPacket decode(FriendlyByteBuf buf) {
        return new C2SToggleSkinMimicPacket();
    }

    public static void handle(C2SToggleSkinMimicPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player == null) return;

            MorphToolCapability.get(player).ifPresent(data -> {
                data.setSkinMimicEnabled(!data.isSkinMimicEnabled());
                ModNetwork.syncToSelfAndTracking(player);
            });
        });
        ctx.setPacketHandled(true);
    }
}
