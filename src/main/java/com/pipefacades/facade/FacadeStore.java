// SPDX-License-Identifier: GPL-2.0-or-later

package com.pipefacades.facade;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMaps;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;

import java.util.function.LongPredicate;

/**
 * All facades of one level, by block position.
 * <p>
 * Shapes and models are asked for from many threads, far more often than facades change.
 * So the map is never modified: every change replaces it by a changed copy.
 */
public class FacadeStore {
    private volatile Long2ObjectMap<FacadeData> facades = Long2ObjectMaps.emptyMap();

    public boolean isEmpty() {
        return this.facades.isEmpty();
    }

    public int size() {
        return this.facades.size();
    }

    @Nullable
    public FacadeData get(long pos) {
        return this.facades.get(pos);
    }

    @Nullable
    public FacadeData get(BlockPos pos) {
        return this.facades.get(pos.asLong());
    }

    /**
     * A snapshot; it does not change.
     */
    public Long2ObjectMap<FacadeData> all() {
        return this.facades;
    }

    /**
     * Sets the facades of one block. Null or empty removes them.
     */
    public synchronized void put(long pos, @Nullable FacadeData data) {
        boolean remove = data == null || data.isEmpty();
        Long2ObjectMap<FacadeData> current = this.facades;
        if (remove && !current.containsKey(pos)) return;
        Long2ObjectOpenHashMap<FacadeData> copy = new Long2ObjectOpenHashMap<>(current);
        if (remove) {
            copy.remove(pos);
        } else {
            copy.put(pos, data);
        }
        this.facades = copy.isEmpty() ? Long2ObjectMaps.emptyMap() : copy;
    }

    /**
     * Replaces the facades of a whole chunk in one step.
     */
    public synchronized void replaceChunk(ChunkPos chunk, Long2ObjectMap<FacadeData> replacement) {
        Long2ObjectOpenHashMap<FacadeData> copy = new Long2ObjectOpenHashMap<>(this.facades);
        copy.keySet().removeIf((LongPredicate) pos -> isIn(chunk, pos));
        for (Long2ObjectMap.Entry<FacadeData> entry : replacement.long2ObjectEntrySet()) {
            if (!entry.getValue().isEmpty()) copy.put(entry.getLongKey(), entry.getValue());
        }
        this.facades = copy.isEmpty() ? Long2ObjectMaps.emptyMap() : copy;
    }

    public synchronized void clear() {
        this.facades = Long2ObjectMaps.emptyMap();
    }

    protected synchronized void setAll(Long2ObjectMap<FacadeData> all) {
        this.facades = all.isEmpty() ? Long2ObjectMaps.emptyMap() : new Long2ObjectOpenHashMap<>(all);
    }

    public static boolean isIn(ChunkPos chunk, long pos) {
        return BlockPos.getX(pos) >> 4 == chunk.x && BlockPos.getZ(pos) >> 4 == chunk.z;
    }
}
