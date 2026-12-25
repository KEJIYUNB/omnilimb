package com.morphtool.network;

import com.morphtool.capability.MorphToolCapability;
import com.morphtool.client.MorphHandRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class S2CSyncMorphDataPacket {
    private final int entityId;
    private final CompoundTag dataTag;

    public S2CSyncMorphDataPacket(int entityId, CompoundTag dataTag) {
        this.entityId = entityId;
        this.dataTag = dataTag;
    }

    public static void encode(S2CSyncMorphDataPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.entityId);
        buf.writeNbt(msg.dataTag);
    }

    public static S2CSyncMorphDataPacket decode(FriendlyByteBuf buf) {
        int id = buf.readVarInt();
        CompoundTag tag = buf.readNbt();
        return new S2CSyncMorphDataPacket(id, tag != null ? tag : new CompoundTag());
    }

    public static void handle(S2CSyncMorphDataPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            Entity entity = mc.level.getEntity(msg.entityId);
            if (entity instanceof AbstractClientPlayer player) {
                MorphToolCapability.get(player).ifPresent(cap -> {
                    boolean wasActive = cap.isActive();
                    int prevSlot = cap.getActiveSlotIndex();
                    ItemStack prevTool = cap.getCurrentTool().copy();

                    cap.deserializeNBT(msg.dataTag);

                    if (player != mc.player && cap.isActive() && !cap.getCurrentTool().isEmpty()) {
                        if (!wasActive) {
                            MorphHandRenderer.triggerRemoteMorph(player, ItemStack.EMPTY, true);
                        } else if (prevSlot != cap.getActiveSlotIndex()) {
                            MorphHandRenderer.triggerRemoteMorph(player, prevTool, false);
                        }
                    }
                });
            }
        }));
        ctx.setPacketHandled(true);
    }
}
