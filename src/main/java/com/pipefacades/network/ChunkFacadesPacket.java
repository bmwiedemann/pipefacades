// SPDX-License-Identifier: GPL-2.0-or-later

package com.pipefacades.network;

import com.pipefacades.client.ClientFacades;
import com.pipefacades.facade.FacadeData;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.ChunkPos;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * All facades of a chunk, for a player that starts to see it.
 */
public record ChunkFacadesPacket(ChunkPos chunk, Long2ObjectMap<FacadeData> facades) {
    public void write(FriendlyByteBuf buf) {
        buf.writeChunkPos(this.chunk);
        buf.writeVarInt(this.facades.size());
        for (Long2ObjectMap.Entry<FacadeData> entry : this.facades.long2ObjectEntrySet()) {
            buf.writeLong(entry.getLongKey());
            entry.getValue().write(buf);
        }
    }

    public static ChunkFacadesPacket read(FriendlyByteBuf buf) {
        ChunkPos chunk = buf.readChunkPos();
        int count = buf.readVarInt();
        Long2ObjectOpenHashMap<FacadeData> facades = new Long2ObjectOpenHashMap<>(count);
        for (int i = 0; i < count; i++) {
            long pos = buf.readLong();
            facades.put(pos, FacadeData.read(buf));
        }
        return new ChunkFacadesPacket(chunk, facades);
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientFacades.replaceChunk(this.chunk, this.facades));
        context.get().setPacketHandled(true);
    }
}
