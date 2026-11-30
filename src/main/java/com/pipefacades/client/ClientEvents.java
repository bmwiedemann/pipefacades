// SPDX-License-Identifier: GPL-2.0-or-later

package com.pipefacades.client;

import com.pipefacades.PipeFacades;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

public final class ClientEvents {
    private ClientEvents() {
    }

    @Mod.EventBusSubscriber(modid = PipeFacades.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class ModBus {
        private ModBus() {
        }

        @SubscribeEvent
        public static void onModelsBaked(ModelEvent.ModifyBakingResult event) {
            FacadeModels.clear();
            ModelResourceLocation item = new ModelResourceLocation(new ResourceLocation(PipeFacades.MODID, "facade"), "inventory");
            BakedModel plain = event.getModels().get(item);
            if (plain != null) event.getModels().put(item, new FacadeItemModel(plain));
        }
    }

    @Mod.EventBusSubscriber(modid = PipeFacades.MODID, value = Dist.CLIENT)
    public static final class ForgeBus {
        private ForgeBus() {
        }

        @SubscribeEvent
        public static void onChunkUnload(ChunkEvent.Unload event) {
            if (event.getLevel().isClientSide()) ClientFacades.forgetChunk(event.getChunk().getPos());
        }
    }
}
