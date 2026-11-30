// SPDX-License-Identifier: GPL-2.0-or-later

package com.pipefacades.client;

import com.pipefacades.facade.FacadeShapes;
import com.pipefacades.item.FacadeItem;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.BakedModelWrapper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The facade item: a plate that looks like the block the item is a facade of.
 * Wraps the plain item model, which supplies the way the item is held and shown.
 */
public class FacadeItemModel extends BakedModelWrapper<BakedModel> {
    private final Map<Block, BakedModel> plates = new ConcurrentHashMap<>();
    private final ItemOverrides overrides = new ItemOverrides() {
        @Override
        public BakedModel resolve(BakedModel model, ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity entity, int seed) {
            Block block = FacadeItem.getBlock(stack);
            if (block == null) return FacadeItemModel.this.originalModel;
            return FacadeItemModel.this.plates.computeIfAbsent(block, key -> new PlateModel(FacadeItemModel.this.originalModel, key.defaultBlockState()));
        }
    };

    public FacadeItemModel(BakedModel original) {
        super(original);
    }

    @Override
    public ItemOverrides getOverrides() {
        return this.overrides;
    }

    /**
     * A plate standing upright in the middle of the block space.
     */
    private static class PlateModel extends BakedModelWrapper<BakedModel> {
        private final List<BakedQuad> quads = new ArrayList<>();

        PlateModel(BakedModel base, BlockState facade) {
            super(base);
            float half = FacadeShapes.THICKNESS / 2;
            float[] box = {0, 0, 8 - half, 16, 16, 8 + half};
            int[] lists = {FacadeQuads.UNCULLED, FacadeQuads.UNCULLED, FacadeQuads.UNCULLED, FacadeQuads.UNCULLED, FacadeQuads.UNCULLED, FacadeQuads.UNCULLED};
            int tint = net.minecraft.client.Minecraft.getInstance().getBlockColors().getColor(facade, null, null, 0);
            for (List<BakedQuad>[] byList : FacadeQuads.bakeBox(facade, box, lists, tint).values()) {
                this.quads.addAll(byList[FacadeQuads.UNCULLED]);
            }
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand) {
            return side == null ? this.quads : List.of();
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand, net.minecraftforge.client.model.data.ModelData data, @Nullable RenderType renderType) {
            return side == null ? this.quads : List.of();
        }

        @Override
        public ItemOverrides getOverrides() {
            return ItemOverrides.EMPTY;
        }

        @Override
        public BakedModel applyTransform(net.minecraft.world.item.ItemDisplayContext context, com.mojang.blaze3d.vertex.PoseStack poseStack, boolean leftHand) {
            // hold and show the plate like the plain item, but keep drawing this model
            super.applyTransform(context, poseStack, leftHand);
            return this;
        }

        @Override
        public boolean isGui3d() {
            return true;
        }

        @Override
        public boolean usesBlockLight() {
            return true;
        }

        @Override
        public boolean isCustomRenderer() {
            return false;
        }

        @Override
        public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
            return List.of(this);
        }
    }
}
