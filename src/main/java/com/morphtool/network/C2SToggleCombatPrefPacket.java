package com.morphtool.network;

import com.morphtool.capability.MorphToolCapability;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class C2SToggleCombatPrefPacket {
    public static void encode(C2SToggleCombatPrefPacket msg, FriendlyByteBuf buf) {}

    public static C2SToggleCombatPrefPacket decode(FriendlyByteBuf buf) {
        return new C2SToggleCombatPrefPacket();
    }

    public static void handle(C2SToggleCombatPrefPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player == null) return;

            MorphToolCapability.get(player).ifPresent(data -> {
                data.setCombatPreference(data.getCombatPreference().toggle());
                ModNetwork.syncToSelfAndTracking(player);
            });
        });
        ctx.setPacketHandled(true);
    }
}
