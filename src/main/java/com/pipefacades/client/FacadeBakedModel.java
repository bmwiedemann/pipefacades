// SPDX-License-Identifier: GPL-2.0-or-later

package com.pipefacades.client;

import com.pipefacades.api.FacadeCompat;
import com.pipefacades.facade.FacadeData;
import com.pipefacades.facade.FacadeShapes;
import com.pipefacades.facade.Facades;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.client.ChunkRenderTypeSet;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The model of a facadable block, with the facades of the block being drawn added to it.
 * Without facades it behaves exactly like the model it wraps.
 */
public class FacadeBakedModel extends BakedModelWrapper<BakedModel> {
    public static final ModelProperty<RenderData> FACADES = new ModelProperty<>();
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final float EPSILON = 1.0E-2F;

    /**
     * @param tints        per side the colour for tinted faces at this place, or -1
     * @param openings     per side where the pipe passes through the plate, or null
     * @param hidden       per side the outer faces of the plate that a neighbour covers, one bit per direction
     * @param hideOriginal whether the pipe is fully boxed in and need not be drawn
     */
    public record RenderData(FacadeData facades, int[] tints, FacadeQuads.Opening[] openings, int[] hidden, boolean hideOriginal) {
    }

    public FacadeBakedModel(BakedModel original) {
        super(original);
    }

    @Override
    public @NotNull ModelData getModelData(@NotNull BlockAndTintGetter level, @NotNull BlockPos pos, @NotNull BlockState state, @NotNull ModelData modelData) {
        modelData = this.originalModel.getModelData(level, pos, state, modelData);
        FacadeData facades = ClientFacades.get(pos);
        if (facades == null) return modelData;

        FacadeCompat compat = Facades.compat(state);
        int[] tints = new int[DIRECTIONS.length];
        FacadeQuads.Opening[] openings = new FacadeQuads.Opening[DIRECTIONS.length];
        int[] hidden = new int[DIRECTIONS.length];
        boolean enclosed = facades.coversAllSides();
        for (Direction side : DIRECTIONS) {
            int index = side.get3DDataValue();
            BlockState facade = facades.get(side);
            if (facade == null) {
                tints[index] = -1;
                continue;
            }
            tints[index] = Minecraft.getInstance().getBlockColors().getColor(facade, level, pos, 0);
            AABB passage = compat.passage(level, pos, state, side);
            if (passage != null) openings[index] = FacadeQuads.Opening.of(passage);
            hidden[index] = hiddenFaces(level, pos, side, facade);
            enclosed &= facade.canOcclude() && passage == null;
        }
        boolean hideOriginal = enclosed && compat.hideWhenEnclosed(state);
        return modelData.derive().with(FACADES, new RenderData(facades, tints, openings, hidden, hideOriginal)).build();
    }

    /**
     * Which outer faces of a plate cannot be seen: those against a block that fills its side, and those against a neighbour's plate.
     * The game's own check will not do here: it compares the pipe's shape with the neighbour's, and so would
     * take the whole face of a plate away where two pipes meet.
     */
    private static int hiddenFaces(BlockAndTintGetter level, BlockPos pos, Direction plateSide, BlockState facade) {
        int hidden = 0;
        BlockPos.MutableBlockPos neighbourPos = new BlockPos.MutableBlockPos();
        for (Direction direction : DIRECTIONS) {
            if (direction == plateSide.getOpposite()) continue;
            neighbourPos.setWithOffset(pos, direction);
            BlockState neighbour = level.getBlockState(neighbourPos);
            boolean hide;
            if (neighbour.canOcclude() && Block.isFaceFull(neighbour.getFaceOcclusionShape(level, neighbourPos, direction.getOpposite()), direction.getOpposite())) {
                hide = true;
            } else if (Facades.isFacadable(neighbour)) {
                // back to back with the neighbour's plate, or side by side in one surface
                FacadeData theirs = ClientFacades.get(neighbourPos);
                BlockState other = theirs == null ? null : theirs.get(direction == plateSide ? plateSide.getOpposite() : plateSide);
                hide = other != null && (other == facade || other.canOcclude());
            } else {
                hide = false;
            }
            if (hide) hidden |= 1 << direction.get3DDataValue();
        }
        return hidden;
    }

    @Override
    public @NotNull ChunkRenderTypeSet getRenderTypes(@NotNull BlockState state, @NotNull RandomSource rand, @NotNull ModelData data) {
        ChunkRenderTypeSet own = this.originalModel.getRenderTypes(state, rand, data);
        RenderData renderData = data.get(FACADES);
        if (renderData == null) return own;
        List<ChunkRenderTypeSet> sets = new ArrayList<>(7);
        if (!renderData.hideOriginal()) sets.add(own);
        for (Direction side : DIRECTIONS) {
            BlockState facade = renderData.facades().get(side);
            if (facade != null) sets.add(FacadeQuads.renderTypes(facade));
        }
        return ChunkRenderTypeSet.union(sets);
    }

    @Override
    public @NotNull List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, @NotNull RandomSource rand, @NotNull ModelData data, @Nullable RenderType renderType) {
        RenderData renderData = data.get(FACADES);
        if (renderData == null || state == null) return this.originalModel.getQuads(state, side, rand, data, renderType);

        FacadeData facades = renderData.facades();
        List<BakedQuad> quads = new ArrayList<>();
        // The pipe itself, without what the plates swallow.
        if (!renderData.hideOriginal() && (renderType == null || this.originalModel.getRenderTypes(state, rand, data).contains(renderType))) {
            for (BakedQuad quad : this.originalModel.getQuads(state, side, rand, data, renderType)) {
                if (!liesInPlate(quad, renderData)) quads.add(quad);
            }
        }
        // The plates. Which of their faces a neighbour hides was worked out with the model data, so none is left to the game to cull.
        if (side != null) return quads;
        for (Direction plateSide : DIRECTIONS) {
            BlockState facade = facades.get(plateSide);
            if (facade == null) continue;
            int index = plateSide.get3DDataValue();
            FacadeQuads.Plate plate = FacadeQuads.plate(facade, plateSide, facades.mask(), renderData.tints()[index], renderData.openings()[index]);
            int hidden = renderData.hidden()[index];
            for (int list = 0; list <= FacadeQuads.UNCULLED; list++) {
                if (list != FacadeQuads.UNCULLED && (hidden & (1 << list)) != 0) continue;
                if (renderType == null) {
                    for (List<BakedQuad>[] lists : plate.quads().values()) {
                        quads.addAll(lists[list]);
                    }
                } else {
                    quads.addAll(plate.get(renderType, list));
                }
            }
        }
        return quads;
    }

    /**
     * Whether a quad of the pipe is swallowed by a plate: it lies within the plate and not in its opening.
     * Inside a plate that can be seen through, only quads flat in one of the plate's two faces go, which would flicker there.
     */
    private static boolean liesInPlate(BakedQuad quad, RenderData renderData) {
        int[] vertices = quad.getVertices();
        int stride = vertices.length / 4;
        float[] min = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
        float[] max = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        for (int vertex = 0; vertex < 4; vertex++) {
            for (int axis = 0; axis < 3; axis++) {
                float coordinate = Float.intBitsToFloat(vertices[vertex * stride + axis]) * 16;
                min[axis] = Math.min(min[axis], coordinate);
                max[axis] = Math.max(max[axis], coordinate);
            }
        }
        FacadeData facades = renderData.facades();
        for (Direction plateSide : DIRECTIONS) {
            BlockState facade = facades.get(plateSide);
            if (facade == null) continue;
            float[] box = FacadeShapes.plateBox(plateSide, facades.mask());
            boolean within = true;
            for (int axis = 0; axis < 3 && within; axis++) {
                within = min[axis] >= box[axis] - EPSILON && max[axis] <= box[axis + 3] + EPSILON;
            }
            if (!within) continue;
            int axis = plateSide.getAxis().ordinal();
            FacadeQuads.Opening opening = renderData.openings()[plateSide.get3DDataValue()];
            if (opening != null && showsInOpening(min, max, opening, axis)) continue;
            boolean flat = max[axis] - min[axis] < EPSILON
                    && (Math.abs(min[axis] - box[axis]) < EPSILON || Math.abs(min[axis] - box[axis + 3]) < EPSILON);
            if (flat || facade.canOcclude()) return true;
        }
        return false;
    }

    /**
     * Whether any of a quad can be seen in the opening of a plate. A quad that only runs along the edge of the opening cannot.
     */
    private static boolean showsInOpening(float[] min, float[] max, FacadeQuads.Opening opening, int plateAxis) {
        for (int axis = 0; axis < 3; axis++) {
            if (axis == plateAxis) continue;
            float low = opening.min(axis);
            float high = opening.max(axis);
            if (max[axis] - min[axis] < EPSILON) {
                if (min[axis] <= low + EPSILON || min[axis] >= high - EPSILON) return false;
            } else if (Math.min(max[axis], high) - Math.max(min[axis], low) < EPSILON) {
                return false;
            }
        }
        return true;
    }
}
