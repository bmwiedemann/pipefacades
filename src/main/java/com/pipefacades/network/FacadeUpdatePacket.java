// SPDX-License-Identifier: GPL-2.0-or-later

package com.pipefacades.network;

import com.pipefacades.client.ClientFacades;
import com.pipefacades.facade.FacadeData;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * The facades of one block changed.
 */
public record FacadeUpdatePacket(BlockPos pos, FacadeData data) {
    public void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(this.pos);
        this.data.write(buf);
    }

    public static FacadeUpdatePacket read(FriendlyByteBuf buf) {
        return new FacadeUpdatePacket(buf.readBlockPos(), FacadeData.read(buf));
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientFacades.update(this.pos, this.data));
        context.get().setPacketHandled(true);
    }
}
