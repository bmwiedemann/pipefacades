// SPDX-License-Identifier: GPL-2.0-or-later

package com.pipefacades.facade;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Where a pipe carries on through one of its facades into the next block, the plate gets an opening for it,
 * so that a pipe can pass a wall made of facades. This works the opening out from the shapes of the two blocks.
 */
public final class Passages {
    private static final double EPSILON = 1.0E-4D;
    // how deep behind the face something still counts as sitting in the plate: the plate itself and whatever lies flat against its back
    private static final double DEPTH = FacadeShapes.THICKNESS / 16.0D + 1.0E-3D;
    private static final int MAX_CACHED = 4096;
    private static final AABB NONE = new AABB(0, 0, 0, 0, 0, 0);
    private static final ConcurrentHashMap<Key, AABB> CACHE = new ConcurrentHashMap<>();

    private Passages() {
    }

    private record Key(BlockState pipe, BlockState neighbour, Direction side) {
    }

    /**
     * Shapes of block states do not change, but which blocks count as pipes does.
     */
    public static void clear() {
        CACHE.clear();
    }

    /**
     * The opening in a facade on the given side of a pipe.
     * There is one if the pipe reaches into the next block, if that block reaches into the pipe's,
     * or if the next block is a pipe as well and the two meet at the face between them.
     *
     * @return a box in block-local coordinates that spans the opening across the side, or null if the plate stays closed
     */
    @Nullable
    public static AABB fromShapes(BlockGetter level, BlockPos pos, BlockState pipe, Direction side) {
        BlockPos neighbourPos = pos.relative(side);
        BlockState neighbour = level.getBlockState(neighbourPos);
        Key key = new Key(pipe, neighbour, side);
        AABB passage = CACHE.get(key);
        if (passage == null) {
            VoxelShape theirs = neighbour.isAir() ? Shapes.empty() : ownShape(neighbour, level, neighbourPos);
            passage = compute(ownShape(pipe, level, pos), theirs, Facades.isFacadable(neighbour), side);
            if (passage == null) passage = NONE;
            if (CACHE.size() >= MAX_CACHED) CACHE.clear();
            CACHE.put(key, passage);
        }
        return passage == NONE ? null : passage;
    }

    /**
     * The shape the block itself has, without facade plates.
     */
    @SuppressWarnings("deprecation")
    private static VoxelShape ownShape(BlockState state, BlockGetter level, BlockPos pos) {
        try {
            return state.getBlock().getShape(state, level, pos, CollisionContext.empty());
        } catch (RuntimeException e) {
            return Shapes.empty();
        }
    }

    @Nullable
    static AABB compute(VoxelShape pipe, VoxelShape neighbour, boolean neighbourIsPipe, Direction side) {
        Direction.Axis axis = side.getAxis();
        boolean positive = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        // how far each shape goes past the face between the two blocks; 0 means it ends right at the face
        double pipeReach = pipe.isEmpty() ? Double.NEGATIVE_INFINITY : positive ? pipe.max(axis) - 1 : -pipe.min(axis);
        double neighbourReach = neighbour.isEmpty() ? Double.NEGATIVE_INFINITY : positive ? -neighbour.min(axis) : neighbour.max(axis) - 1;
        boolean through = pipeReach > EPSILON || neighbourReach > EPSILON
                || neighbourIsPipe && pipeReach > -EPSILON && neighbourReach > -EPSILON;
        if (!through) return null;

        // everything of both blocks that sits in the plate, seen along the axis
        double from = positive ? 1 - DEPTH : 0;
        double to = positive ? 1 : DEPTH;
        double[] bounds = {Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY};
        pipe.forAllBoxes((x0, y0, z0, x1, y1, z1) -> grow(bounds, axis, from, to, 0, x0, y0, z0, x1, y1, z1));
        double shift = positive ? 1 : -1;
        neighbour.forAllBoxes((x0, y0, z0, x1, y1, z1) -> grow(bounds, axis, from, to, shift, x0, y0, z0, x1, y1, z1));

        double min1 = Math.max(bounds[0], 0);
        double min2 = Math.max(bounds[1], 0);
        double max1 = Math.min(bounds[2], 1);
        double max2 = Math.min(bounds[3], 1);
        if (max1 - min1 < EPSILON || max2 - min2 < EPSILON) return null;
        // nothing would be left of the plate
        if (min1 < EPSILON && min2 < EPSILON && max1 > 1 - EPSILON && max2 > 1 - EPSILON) return null;
        return switch (axis) {
            case X -> new AABB(0, min1, min2, 1, max1, max2);
            case Y -> new AABB(min1, 0, min2, max1, 1, max2);
            case Z -> new AABB(min1, min2, 0, max1, max2, 1);
        };
    }

    private static void grow(double[] bounds, Direction.Axis axis, double from, double to, double shift,
                             double x0, double y0, double z0, double x1, double y1, double z1) {
        double low = axis.choose(x0, y0, z0) + shift;
        double high = axis.choose(x1, y1, z1) + shift;
        if (high <= from + 1.0E-7D || low >= to - 1.0E-7D) return;
        double a0, b0, a1, b1;
        switch (axis) {
            case X -> {
                a0 = y0;
                b0 = z0;
                a1 = y1;
                b1 = z1;
            }
            case Y -> {
                a0 = x0;
                b0 = z0;
                a1 = x1;
                b1 = z1;
            }
            default -> {
                a0 = x0;
                b0 = y0;
                a1 = x1;
                b1 = y1;
            }
        }
        bounds[0] = Math.min(bounds[0], a0);
        bounds[1] = Math.min(bounds[1], b0);
        bounds[2] = Math.max(bounds[2], a1);
        bounds[3] = Math.max(bounds[3], b1);
    }
}
