package com.morphtool.network;

import com.morphtool.MorphToolMod;
import com.morphtool.capability.MorphToolCapability;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class ModNetwork {
    private static final String PROTOCOL_VERSION = "5";
    public static SimpleChannel CHANNEL;
    private static int packetId = 0;

    private ModNetwork() {}

    public static void register() {
        CHANNEL = NetworkRegistry.newSimpleChannel(
                new ResourceLocation(MorphToolMod.MOD_ID, "main"),
                () -> PROTOCOL_VERSION,
                PROTOCOL_VERSION::equals,
                PROTOCOL_VERSION::equals
        );

        CHANNEL.messageBuilder(C2SToggleMorphSlotPacket.class, packetId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SToggleMorphSlotPacket::encode)
                .decoder(C2SToggleMorphSlotPacket::decode)
                .consumerMainThread(C2SToggleMorphSlotPacket::handle)
                .add();

        CHANNEL.messageBuilder(C2SSwitchSlotIndexPacket.class, packetId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SSwitchSlotIndexPacket::encode)
                .decoder(C2SSwitchSlotIndexPacket::decode)
                .consumerMainThread(C2SSwitchSlotIndexPacket::handle)
                .add();

        CHANNEL.messageBuilder(C2SOpenUpgradeScreenPacket.class, packetId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SOpenUpgradeScreenPacket::encode)
                .decoder(C2SOpenUpgradeScreenPacket::decode)
                .consumerMainThread(C2SOpenUpgradeScreenPacket::handle)
                .add();

        CHANNEL.messageBuilder(C2SToggleCombatPrefPacket.class, packetId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SToggleCombatPrefPacket::encode)
                .decoder(C2SToggleCombatPrefPacket::decode)
                .consumerMainThread(C2SToggleCombatPrefPacket::handle)
                .add();

        CHANNEL.messageBuilder(C2SCycleProximityPacket.class, packetId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SCycleProximityPacket::encode)
                .decoder(C2SCycleProximityPacket::decode)
                .consumerMainThread(C2SCycleProximityPacket::handle)
                .add();

        CHANNEL.messageBuilder(C2SToggleStandingCritPacket.class, packetId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SToggleStandingCritPacket::encode)
                .decoder(C2SToggleStandingCritPacket::decode)
                .consumerMainThread(C2SToggleStandingCritPacket::handle)
                .add();

        CHANNEL.messageBuilder(C2SToggleSkinMimicPacket.class, packetId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SToggleSkinMimicPacket::encode)
                .decoder(C2SToggleSkinMimicPacket::decode)
                .consumerMainThread(C2SToggleSkinMimicPacket::handle)
                .add();

        CHANNEL.messageBuilder(S2CSyncMorphDataPacket.class, packetId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CSyncMorphDataPacket::encode)
                .decoder(S2CSyncMorphDataPacket::decode)
                .consumerMainThread(S2CSyncMorphDataPacket::handle)
                .add();
    }

    public static void sendToServer(Object msg) {
        CHANNEL.sendToServer(msg);
    }

    public static void syncToSelfAndTracking(ServerPlayer player) {
        MorphToolCapability.get(player).ifPresent(data -> {
            S2CSyncMorphDataPacket packet = new S2CSyncMorphDataPacket(player.getId(), data.serializeNBT());
            CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player), packet);
        });
    }

    public static void syncToPlayer(ServerPlayer source, ServerPlayer target) {
        MorphToolCapability.get(source).ifPresent(data -> {
            S2CSyncMorphDataPacket packet = new S2CSyncMorphDataPacket(source.getId(), data.serializeNBT());
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> target), packet);
        });
    }
}
