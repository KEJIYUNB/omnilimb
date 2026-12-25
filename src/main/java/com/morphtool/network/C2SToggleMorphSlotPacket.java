package com.morphtool.network;

import com.morphtool.capability.MorphToolCapability;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class C2SToggleMorphSlotPacket {
    private final boolean active;
    private final int fallbackSelectedSlot;

    public C2SToggleMorphSlotPacket(boolean active, int fallbackSelectedSlot) {
        this.active = active;
        this.fallbackSelectedSlot = fallbackSelectedSlot;
    }

    public static void encode(C2SToggleMorphSlotPacket msg, FriendlyByteBuf buf) {
        buf.writeBoolean(msg.active);
        buf.writeVarInt(msg.fallbackSelectedSlot);
    }

    public static C2SToggleMorphSlotPacket decode(FriendlyByteBuf buf) {
        return new C2SToggleMorphSlotPacket(buf.readBoolean(), buf.readVarInt());
    }

    public static void handle(C2SToggleMorphSlotPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player == null) return;

            MorphToolCapability.get(player).ifPresent(data -> {
                data.setActive(msg.active);
                if (!msg.active && msg.fallbackSelectedSlot >= 0 && msg.fallbackSelectedSlot < 9) {
                    player.getInventory().selected = msg.fallbackSelectedSlot;
                }
                ModNetwork.syncToSelfAndTracking(player);
            });
        });
        ctx.setPacketHandled(true);
    }
}
