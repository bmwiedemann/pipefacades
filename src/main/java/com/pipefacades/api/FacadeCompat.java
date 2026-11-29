package com.pipefacades.api;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/**
 * How one kind of pipe takes facades. Register with {@link PipeFacadesApi#registerCompat}.
 * Every method has a default that suits a plain pipe, so most mods need no compat at all: the block tag is enough.
 */
public interface FacadeCompat {
    FacadeCompat DEFAULT = new FacadeCompat() {
    };

    /**
     * Whether a facade may be put on this side of the pipe.
     */
    default boolean canAttach(BlockGetter level, BlockPos pos, BlockState pipe, Direction side) {
        return true;
    }

    /**
     * Whether the pipe itself is left out of the picture once all six sides are covered by blocks that cannot be seen through.
     * Return false for pipes that draw something that must stay visible, or that reach out of their block space.
     */
    default boolean hideWhenEnclosed(BlockState pipe) {
        return true;
    }
}
