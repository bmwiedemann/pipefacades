// SPDX-License-Identifier: GPL-2.0-or-later

package com.pipefacades.api;

import com.pipefacades.facade.Facades;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

/**
 * Entry point for other mods.
 * <p>
 * The usual way to support a pipe mod needs no code: add its blocks to the block tag {@code pipefacades:facadable}
 * (a data pack can do that). Use this class for anything the tag cannot express.
 */
public final class PipeFacadesApi {
    private PipeFacadesApi() {
    }

    /**
     * Makes more block states take facades, in addition to the tag. Call during mod setup.
     */
    public static void registerFacadable(Predicate<BlockState> predicate) {
        Facades.addFacadablePredicate(predicate);
    }

    /**
     * Sets how the given block takes facades. Call during mod setup.
     */
    public static void registerCompat(Block block, FacadeCompat compat) {
        Facades.setCompat(block, compat);
    }

    public static boolean isFacadable(BlockState state) {
        return Facades.isFacadable(state);
    }

    /**
     * Whether a facade can look like this block state.
     */
    public static boolean canBeFacade(BlockState state) {
        return Facades.canBeFacade(state);
    }

    /**
     * The block that a side of the block at the position looks like, or null if there is no facade.
     */
    @Nullable
    public static BlockState getFacade(Level level, BlockPos pos, Direction side) {
        return Facades.get(level, pos, side);
    }

    /**
     * Puts a facade on one side, or takes it away when {@code facade} is null. Nothing is dropped.
     *
     * @return whether anything changed
     */
    public static boolean setFacade(ServerLevel level, BlockPos pos, Direction side, @Nullable BlockState facade) {
        return Facades.set(level, pos, side, facade);
    }
}
