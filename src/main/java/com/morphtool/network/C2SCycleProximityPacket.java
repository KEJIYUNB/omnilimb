package com.morphtool.network;

import com.morphtool.capability.IMorphToolData;
import com.morphtool.capability.MorphToolCapability;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class C2SCycleProximityPacket {
    public static void encode(C2SCycleProximityPacket msg, FriendlyByteBuf buf) {}

    public static C2SCycleProximityPacket decode(FriendlyByteBuf buf) {
        return new C2SCycleProximityPacket();
    }

    public static void handle(C2SCycleProximityPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player == null) return;

            MorphToolCapability.get(player).ifPresent(data -> {
                int next = (data.getCombatProximityRange() + 1) % (IMorphToolData.MAX_PROXIMITY_RANGE + 1);
                data.setCombatProximityRange(next);
                ModNetwork.syncToSelfAndTracking(player);
            });
        });
        ctx.setPacketHandled(true);
    }
}
