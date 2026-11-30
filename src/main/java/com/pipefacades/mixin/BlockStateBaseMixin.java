// SPDX-License-Identifier: GPL-2.0-or-later

package com.pipefacades.mixin;

import com.pipefacades.duck.FacadableState;
import com.pipefacades.facade.Facades;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Adds the facade plates to the outline and the collision shape of blocks that carry facades.
 * Other block states only pay for reading one field.
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseMixin implements FacadableState {
    @Unique
    private boolean pipefacades$facadable;

    @Override
    public boolean pipefacades$isFacadable() {
        return this.pipefacades$facadable;
    }

    @Override
    public void pipefacades$setFacadable(boolean facadable) {
        this.pipefacades$facadable = facadable;
    }

    @Inject(method = "getShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            at = @At("RETURN"), cancellable = true)
    private void pipefacades$outline(BlockGetter level, BlockPos pos, CollisionContext context, CallbackInfoReturnable<VoxelShape> cir) {
        if (this.pipefacades$facadable) {
            VoxelShape shape = Facades.shapeWithFacades(level, pos, cir.getReturnValue());
            if (shape != null) cir.setReturnValue(shape);
        }
    }

    @Inject(method = "getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            at = @At("RETURN"), cancellable = true)
    private void pipefacades$collision(BlockGetter level, BlockPos pos, CollisionContext context, CallbackInfoReturnable<VoxelShape> cir) {
        if (this.pipefacades$facadable) {
            VoxelShape shape = Facades.shapeWithFacades(level, pos, cir.getReturnValue());
            if (shape != null) cir.setReturnValue(shape);
        }
    }

    @Inject(method = "getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            at = @At("RETURN"), cancellable = true)
    private void pipefacades$collisionNoContext(BlockGetter level, BlockPos pos, CallbackInfoReturnable<VoxelShape> cir) {
        if (this.pipefacades$facadable) {
            VoxelShape shape = Facades.shapeWithFacades(level, pos, cir.getReturnValue());
            if (shape != null) cir.setReturnValue(shape);
        }
    }
}
