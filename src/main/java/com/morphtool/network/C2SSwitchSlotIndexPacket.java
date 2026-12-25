package com.morphtool.network;

import com.morphtool.capability.MorphToolCapability;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class C2SSwitchSlotIndexPacket {
    private final int slotIndex;

    public C2SSwitchSlotIndexPacket(int slotIndex) {
        this.slotIndex = slotIndex;
    }

    public static void encode(C2SSwitchSlotIndexPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.slotIndex);
    }

    public static C2SSwitchSlotIndexPacket decode(FriendlyByteBuf buf) {
        return new C2SSwitchSlotIndexPacket(buf.readVarInt());
    }

    public static void handle(C2SSwitchSlotIndexPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player == null) return;

            MorphToolCapability.get(player).ifPresent(data -> {
                if (data.getActiveSlotIndex() != msg.slotIndex) {
                    data.setActiveSlotIndex(msg.slotIndex);
                    ModNetwork.syncToSelfAndTracking(player);
                }
            });
        });
        ctx.setPacketHandled(true);
    }
}
