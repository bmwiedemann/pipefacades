// SPDX-License-Identifier: GPL-2.0-or-later

package com.pipefacades.mixin.client;

import com.pipefacades.client.FacadeModels;
import com.pipefacades.duck.FacadableState;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Hands out the models of facadable blocks wrapped, so that their facades are drawn as part of the block.
 * Which blocks these are is only known once tags are there, long after models are baked: hence here and not at baking.
 */
@Mixin(BlockModelShaper.class)
public abstract class BlockModelShaperMixin {
    @Inject(method = "getBlockModel", at = @At("RETURN"), cancellable = true)
    private void pipefacades$wrap(BlockState state, CallbackInfoReturnable<BakedModel> cir) {
        if (((FacadableState) state).pipefacades$isFacadable()) {
            cir.setReturnValue(FacadeModels.wrap(cir.getReturnValue()));
        }
    }
}
