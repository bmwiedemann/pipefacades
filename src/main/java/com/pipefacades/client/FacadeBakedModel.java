package com.pipefacades.client;

import com.pipefacades.facade.FacadeData;
import com.pipefacades.facade.Facades;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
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
    private static final float EPSILON = 1.0E-3F;

    /**
     * @param tints        per side the colour for tinted faces at this place, or -1
     * @param hideOriginal whether the pipe is fully boxed in and need not be drawn
     */
    public record RenderData(FacadeData facades, int[] tints, boolean hideOriginal) {
    }

    public FacadeBakedModel(BakedModel original) {
        super(original);
    }

    @Override
    public @NotNull ModelData getModelData(@NotNull BlockAndTintGetter level, @NotNull BlockPos pos, @NotNull BlockState state, @NotNull ModelData modelData) {
        modelData = this.originalModel.getModelData(level, pos, state, modelData);
        FacadeData facades = ClientFacades.get(pos);
        if (facades == null) return modelData;

        int[] tints = new int[DIRECTIONS.length];
        boolean enclosed = facades.coversAllSides();
        for (Direction side : DIRECTIONS) {
            BlockState facade = facades.get(side);
            tints[side.get3DDataValue()] = facade == null ? -1 : Minecraft.getInstance().getBlockColors().getColor(facade, level, pos, 0);
            enclosed &= facade != null && facade.canOcclude();
        }
        boolean hideOriginal = enclosed && Facades.compat(state).hideWhenEnclosed(state);
        return modelData.derive().with(FACADES, new RenderData(facades, tints, hideOriginal)).build();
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
        // The pipe itself: not what a plate lies flat on, that would flicker through it.
        if (!renderData.hideOriginal() && (side == null || !facades.has(side))
                && (renderType == null || this.originalModel.getRenderTypes(state, rand, data).contains(renderType))) {
            List<BakedQuad> own = this.originalModel.getQuads(state, side, rand, data, renderType);
            if (side != null) {
                quads.addAll(own);
            } else {
                for (BakedQuad quad : own) {
                    if (!liesUnderPlate(quad, facades)) quads.add(quad);
                }
            }
        }
        int list = side == null ? FacadeQuads.UNCULLED : side.get3DDataValue();
        for (Direction plateSide : DIRECTIONS) {
            BlockState facade = facades.get(plateSide);
            if (facade == null) continue;
            FacadeQuads.Plate plate = FacadeQuads.plate(facade, plateSide, facades.mask(), renderData.tints()[plateSide.get3DDataValue()]);
            if (renderType == null) {
                for (List<BakedQuad>[] lists : plate.quads().values()) {
                    quads.addAll(lists[list]);
                }
            } else {
                quads.addAll(plate.get(renderType, list));
            }
        }
        return quads;
    }

    /**
     * Whether a quad of the pipe lies flat in the outer face of a covered side.
     */
    private static boolean liesUnderPlate(BakedQuad quad, FacadeData facades) {
        Direction direction = quad.getDirection();
        if (!facades.has(direction)) return false;
        int[] vertices = quad.getVertices();
        int stride = vertices.length / 4;
        int axis = direction.getAxis().ordinal();
        float plane = direction.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1.0F : 0.0F;
        for (int vertex = 0; vertex < 4; vertex++) {
            float coordinate = Float.intBitsToFloat(vertices[vertex * stride + axis]);
            if (Math.abs(coordinate - plane) > EPSILON) return false;
        }
        return true;
    }
}
