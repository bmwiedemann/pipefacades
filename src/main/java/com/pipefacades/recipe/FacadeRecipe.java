// SPDX-License-Identifier: GPL-2.0-or-later

package com.pipefacades.recipe;

import com.pipefacades.PipeFacades;
import com.pipefacades.facade.Facades;
import com.pipefacades.item.FacadeItem;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.common.Tags;
import org.jetbrains.annotations.Nullable;

/**
 * One plain block and one iron nugget, anywhere in the grid, give {@link #YIELD} facades of that block.
 */
public class FacadeRecipe extends CustomRecipe {
    public static final int YIELD = 6;

    public FacadeRecipe(ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    @Nullable
    private static Block findBlock(CraftingContainer container) {
        Block block = null;
        boolean nugget = false;
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (stack.isEmpty()) continue;
            if (stack.is(Tags.Items.NUGGETS_IRON)) {
                if (nugget) return null;
                nugget = true;
            } else if (stack.getItem() instanceof BlockItem blockItem && block == null && Facades.canBeFacade(blockItem.getBlock().defaultBlockState())) {
                block = blockItem.getBlock();
            } else {
                return null;
            }
        }
        return nugget ? block : null;
    }

    @Override
    public boolean matches(CraftingContainer container, Level level) {
        return findBlock(container) != null;
    }

    @Override
    public ItemStack assemble(CraftingContainer container, RegistryAccess registryAccess) {
        Block block = findBlock(container);
        return block == null ? ItemStack.EMPTY : FacadeItem.of(block, YIELD);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return PipeFacades.FACADE_RECIPE.get();
    }
}
