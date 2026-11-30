// SPDX-License-Identifier: GPL-2.0-or-later

package com.pipefacades.client;

import com.pipefacades.facade.FacadeData;
import com.pipefacades.facade.FacadeStore;
import com.pipefacades.facade.Facades;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMaps;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;

/**
 * What the client knows about facades: whatever the server sent for the chunks in view.
 */
public final class ClientFacades {
    private ClientFacades() {
    }

    /**
     * Safe to call from the threads that build chunk meshes.
     */
    @Nullable
    public static FacadeData get(BlockPos pos) {
        return Facades.get(Minecraft.getInstance().level, pos);
    }

    public static void update(BlockPos pos, FacadeData data) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        Facades.store(level).put(pos.asLong(), data);
        redraw(pos.asLong());
    }

    public static void replaceChunk(ChunkPos chunk, Long2ObjectMap<FacadeData> facades) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        FacadeStore store = Facades.store(level);
        LongSet changed = new LongOpenHashSet(facades.keySet());
        for (long pos : store.all().keySet()) {
            if (FacadeStore.isIn(chunk, pos)) changed.add(pos);
        }
        store.replaceChunk(chunk, facades);
        for (long pos : changed) {
            redraw(pos);
        }
    }

    public static void forgetChunk(ChunkPos chunk) {
        ClientLevel level = Minecraft.getInstance().level;
        FacadeStore store = Facades.storeIfPresent(level);
        if (store != null && !store.isEmpty()) store.replaceChunk(chunk, Long2ObjectMaps.emptyMap());
    }

    public static void facadableStatesChanged() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != null) minecraft.levelRenderer.allChanged();
    }

    private static void redraw(long pos) {
        int x = BlockPos.getX(pos);
        int y = BlockPos.getY(pos);
        int z = BlockPos.getZ(pos);
        Minecraft.getInstance().levelRenderer.setBlocksDirty(x, y, z, x, y, z);
    }
}
