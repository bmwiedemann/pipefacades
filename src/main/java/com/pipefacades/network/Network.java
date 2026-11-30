// SPDX-License-Identifier: GPL-2.0-or-later

package com.pipefacades.network;

import com.pipefacades.PipeFacades;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class Network {
    private static final String VERSION = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(PipeFacades.MODID, "main"), () -> VERSION, VERSION::equals, VERSION::equals);

    private Network() {
    }

    public static void register() {
        CHANNEL.messageBuilder(FacadeUpdatePacket.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(FacadeUpdatePacket::write).decoder(FacadeUpdatePacket::read)
                .consumerMainThread(FacadeUpdatePacket::handle).add();
        CHANNEL.messageBuilder(ChunkFacadesPacket.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ChunkFacadesPacket::write).decoder(ChunkFacadesPacket::read)
                .consumerMainThread(ChunkFacadesPacket::handle).add();
    }

    public static void sendToTracking(ServerLevel level, BlockPos pos, Object packet) {
        CHANNEL.send(PacketDistributor.TRACKING_CHUNK.with(() -> level.getChunkAt(pos)), packet);
    }

    public static void sendTo(ServerPlayer player, Object packet) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }
}
