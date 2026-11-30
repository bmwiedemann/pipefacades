// SPDX-License-Identifier: GPL-2.0-or-later

package com.pipefacades.mixin;

import com.pipefacades.duck.FacadeStoreHolder;
import com.pipefacades.facade.FacadeStore;
import com.pipefacades.facade.Facades;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps the facades of a level on the level itself, and takes them off blocks that are replaced.
 */
@Mixin(Level.class)
public abstract class LevelMixin implements FacadeStoreHolder {
    @Unique
    @Nullable
    private volatile FacadeStore pipefacades$store;

    @Override
    @Nullable
    public FacadeStore pipefacades$getStore() {
        return this.pipefacades$store;
    }

    @Override
    public void pipefacades$setStore(@Nullable FacadeStore store) {
        this.pipefacades$store = store;
    }

    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z", at = @At("RETURN"))
    private void pipefacades$blockChanged(BlockPos pos, BlockState state, int flags, int recursionLeft, CallbackInfoReturnable<Boolean> cir) {
        FacadeStore store = this.pipefacades$store;
        if (store != null && !store.isEmpty() && cir.getReturnValueZ()) {
            Facades.onBlockChanged((Level) (Object) this, pos, state);
        }
    }
}
