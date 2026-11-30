// SPDX-License-Identifier: GPL-2.0-or-later

package com.pipefacades;

import com.pipefacades.client.ClientFacades;
import com.pipefacades.facade.FacadeData;
import com.pipefacades.facade.FacadeStore;
import com.pipefacades.facade.Facades;
import com.pipefacades.facade.ServerFacadeStore;
import com.pipefacades.network.ChunkFacadesPacket;
import com.pipefacades.network.Network;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.ChunkWatchEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Mod.EventBusSubscriber(modid = PipeFacades.MODID)
public final class CommonEvents {
    /**
     * How long after knocking a facade off further hits on blocks are ignored, in ticks.
     * Without this, holding the button would take off the next facade or start on the pipe right away.
     */
    private static final long HIT_PAUSE = 6;
    private static final Map<UUID, Long> LAST_HIT_SERVER = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_HIT_CLIENT = new ConcurrentHashMap<>();

    private CommonEvents() {
    }

    @SubscribeEvent
    public static void onTagsUpdated(TagsUpdatedEvent event) {
        if (Facades.refreshFacadableStates()) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> ClientFacades::facadableStatesChanged);
        }
    }

    @SubscribeEvent
    public static void onLevelLoad(LevelEvent.Load event) {
        // load early, so that collision is right from the first tick
        if (event.getLevel() instanceof ServerLevel level) Facades.store(level);
    }

    @SubscribeEvent
    public static void onChunkWatch(ChunkWatchEvent.Watch event) {
        if (Facades.store(event.getLevel()) instanceof ServerFacadeStore store && !store.isEmpty()) {
            Long2ObjectMap<FacadeData> facades = store.inChunk(event.getPos());
            if (!facades.isEmpty()) Network.sendTo(event.getPlayer(), new ChunkFacadesPacket(event.getPos(), facades));
        }
    }

    /**
     * Hitting a facade knocks that facade off and leaves the pipe alone.
     */
    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        Player player = event.getEntity();
        Level level = event.getLevel();
        Map<UUID, Long> lastHit = level.isClientSide ? LAST_HIT_CLIENT : LAST_HIT_SERVER;
        long now = level.getGameTime();
        Long last = lastHit.get(player.getUUID());
        if (last != null && now - last >= 0 && now - last < HIT_PAUSE) {
            event.setCanceled(true);
            return;
        }
        FacadeStore store = Facades.storeIfPresent(level);
        if (store == null || store.isEmpty()) return;
        BlockPos pos = event.getPos();
        FacadeData data = store.get(pos.asLong());
        if (data == null) return;
        Direction plate = Facades.pickPlate(player, pos, data);
        if (plate == null) return;

        event.setCanceled(true);
        if (event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START) return;
        lastHit.put(player.getUUID(), now);
        if (level instanceof ServerLevel serverLevel) Facades.remove(serverLevel, pos, plate, player);
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST_HIT_SERVER.remove(event.getEntity().getUUID());
        LAST_HIT_CLIENT.remove(event.getEntity().getUUID());
    }
}
