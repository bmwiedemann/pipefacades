// SPDX-License-Identifier: GPL-2.0-or-later

package com.pipefacades.facade;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

/**
 * The facades of a level on the server, saved with the world in {@code data/pipefacades.dat}.
 */
public class ServerFacadeStore extends FacadeStore {
    private static final String NAME = "pipefacades";

    private final Saved saved;
    // which positions of a chunk carry facades, to send them to players that come near
    private final Long2ObjectOpenHashMap<LongSet> byChunk = new Long2ObjectOpenHashMap<>();

    private ServerFacadeStore(Saved saved) {
        this.saved = saved;
        saved.store = this;
    }

    public static ServerFacadeStore load(ServerLevel level) {
        Saved saved = level.getDataStorage().computeIfAbsent(Saved::read, Saved::new, NAME);
        ServerFacadeStore store = new ServerFacadeStore(saved);
        if (saved.loaded != null) {
            store.setAll(saved.loaded);
            for (long pos : saved.loaded.keySet()) {
                store.index(pos, true);
            }
            saved.loaded = null;
        }
        return store;
    }

    @Override
    public synchronized void put(long pos, @Nullable FacadeData data) {
        super.put(pos, data);
        this.index(pos, data != null && !data.isEmpty());
        this.saved.setDirty();
    }

    private void index(long pos, boolean present) {
        long chunk = ChunkPos.asLong(BlockPos.getX(pos) >> 4, BlockPos.getZ(pos) >> 4);
        if (present) {
            this.byChunk.computeIfAbsent(chunk, key -> new LongOpenHashSet()).add(pos);
        } else {
            LongSet positions = this.byChunk.get(chunk);
            if (positions != null) {
                positions.remove(pos);
                if (positions.isEmpty()) this.byChunk.remove(chunk);
            }
        }
    }

    /**
     * The facades inside a chunk; empty if there are none.
     */
    public synchronized Long2ObjectMap<FacadeData> inChunk(ChunkPos chunk) {
        Long2ObjectOpenHashMap<FacadeData> result = new Long2ObjectOpenHashMap<>();
        LongSet positions = this.byChunk.get(chunk.toLong());
        if (positions != null) {
            for (long pos : positions) {
                FacadeData data = this.get(pos);
                if (data != null) result.put(pos, data);
            }
        }
        return result;
    }

    private static class Saved extends SavedData {
        @Nullable
        private ServerFacadeStore store;
        @Nullable
        private Long2ObjectOpenHashMap<FacadeData> loaded;

        private static Saved read(CompoundTag tag) {
            Saved saved = new Saved();
            saved.loaded = new Long2ObjectOpenHashMap<>();
            ListTag list = tag.getList("Facades", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag entry = list.getCompound(i);
                FacadeData data = FacadeData.load(entry.getList("Sides", Tag.TAG_COMPOUND));
                if (!data.isEmpty()) saved.loaded.put(entry.getLong("Pos"), data);
            }
            return saved;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            ListTag list = new ListTag();
            if (this.store != null) {
                for (Long2ObjectMap.Entry<FacadeData> entry : this.store.all().long2ObjectEntrySet()) {
                    CompoundTag entryTag = new CompoundTag();
                    entryTag.putLong("Pos", entry.getLongKey());
                    entryTag.put("Sides", entry.getValue().save());
                    list.add(entryTag);
                }
            }
            tag.put("Facades", list);
            return tag;
        }
    }
}
