package com.morphtool.network;

import com.morphtool.capability.MorphToolCapability;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class C2SToggleStandingCritPacket {
    public C2SToggleStandingCritPacket() {}

    public static void encode(C2SToggleStandingCritPacket msg, FriendlyByteBuf buf) {}

    public static C2SToggleStandingCritPacket decode(FriendlyByteBuf buf) {
        return new C2SToggleStandingCritPacket();
    }

    public static void handle(C2SToggleStandingCritPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player == null) return;

            MorphToolCapability.get(player).ifPresent(data -> {
                data.setStandingCritEnabled(!data.isStandingCritEnabled());
                ModNetwork.syncToSelfAndTracking(player);
            });
        });
        ctx.setPacketHandled(true);
    }
}
