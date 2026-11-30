// SPDX-License-Identifier: GPL-2.0-or-later

package com.pipefacades.api;

import com.pipefacades.facade.Passages;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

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

    /**
     * The opening that a facade on this side leaves free, for a pipe that carries on through the facade into the next block.
     * By default this follows from the shapes of the pipe and of its neighbour, see {@link Passages#fromShapes};
     * override it for pipes whose shape does not tell where they connect, or to keep facades closed.
     * Only the look of the plate changes, its outline stays whole.
     *
     * @return a box in block-local coordinates (0 to 1) that spans the opening across the side, or null for a closed plate
     */
    @Nullable
    default AABB passage(BlockGetter level, BlockPos pos, BlockState pipe, Direction side) {
        return Passages.fromShapes(level, pos, pipe, side);
    }
}
