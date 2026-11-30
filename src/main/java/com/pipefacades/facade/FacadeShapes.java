// SPDX-License-Identifier: GPL-2.0-or-later

package com.pipefacades.facade;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.ConcurrentHashMap;

/**
 * The geometry of facades: one plate per side, {@link #THICKNESS} pixels thick, on the outside of the block space.
 * Where plates meet, the top and bottom ones run through, then the north and south ones, so that they never overlap.
 */
public final class FacadeShapes {
    public static final float THICKNESS = 2.0F;
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final int MASKS = 1 << DIRECTIONS.length;
    private static final double EPSILON = 1.0E-4D;
    private static final int MAX_CACHED_SHAPES = 4096;

    private static final VoxelShape[] PLATES = new VoxelShape[MASKS];
    // base shape (by identity) -> that shape with the plates of each mask added
    private static final ConcurrentHashMap<VoxelShape, VoxelShape[]> COMBINED = new ConcurrentHashMap<>();

    static {
        for (int mask = 0; mask < MASKS; mask++) {
            VoxelShape shape = Shapes.empty();
            for (Direction side : DIRECTIONS) {
                if (has(mask, side)) {
                    float[] box = plateBox(side, mask);
                    shape = Shapes.or(shape, Block.box(box[0], box[1], box[2], box[3], box[4], box[5]));
                }
            }
            PLATES[mask] = shape.optimize();
        }
    }

    private FacadeShapes() {
    }

    public static boolean has(int mask, Direction side) {
        return (mask & (1 << side.get3DDataValue())) != 0;
    }

    /**
     * The plate on the given side as {@code {x0, y0, z0, x1, y1, z1}} in pixels, cut back where other plates of the mask take the edge.
     */
    public static float[] plateBox(Direction side, int mask) {
        float t = THICKNESS;
        float y0 = has(mask, Direction.DOWN) ? t : 0;
        float y1 = has(mask, Direction.UP) ? 16 - t : 16;
        float z0 = has(mask, Direction.NORTH) ? t : 0;
        float z1 = has(mask, Direction.SOUTH) ? 16 - t : 16;
        return switch (side) {
            case DOWN -> new float[]{0, 0, 0, 16, t, 16};
            case UP -> new float[]{0, 16 - t, 0, 16, 16, 16};
            case NORTH -> new float[]{0, y0, 0, 16, y1, t};
            case SOUTH -> new float[]{0, y0, 16 - t, 16, y1, 16};
            case WEST -> new float[]{0, y0, z0, t, y1, z1};
            case EAST -> new float[]{16 - t, y0, z0, 16, y1, z1};
        };
    }

    /**
     * All plates of a mask as one shape.
     */
    public static VoxelShape plates(int mask) {
        return PLATES[mask & (MASKS - 1)];
    }

    /**
     * A block's own shape with its facade plates added.
     */
    public static VoxelShape combine(VoxelShape base, int mask) {
        mask &= MASKS - 1;
        if (mask == 0) return base;
        if (base.isEmpty()) return PLATES[mask];
        VoxelShape[] byMask = COMBINED.get(base);
        if (byMask == null) {
            if (COMBINED.size() >= MAX_CACHED_SHAPES) COMBINED.clear();
            byMask = COMBINED.computeIfAbsent(base, key -> new VoxelShape[MASKS]);
        }
        VoxelShape combined = byMask[mask];
        if (combined == null) {
            combined = Shapes.or(base, PLATES[mask]);
            byMask[mask] = combined;
        }
        return combined;
    }

    /**
     * The side whose plate contains the point, given in block-local coordinates from 0 to 1.
     */
    @Nullable
    public static Direction plateAt(int mask, double x, double y, double z) {
        for (Direction side : DIRECTIONS) {
            if (!has(mask, side)) continue;
            float[] box = plateBox(side, mask);
            if (x >= box[0] / 16 - EPSILON && x <= box[3] / 16 + EPSILON
                    && y >= box[1] / 16 - EPSILON && y <= box[4] / 16 + EPSILON
                    && z >= box[2] / 16 - EPSILON && z <= box[5] / 16 + EPSILON) {
                return side;
            }
        }
        return null;
    }
}
