// SPDX-License-Identifier: GPL-2.0-or-later

package com.pipefacades;

import com.pipefacades.item.FacadeItem;
import com.pipefacades.network.Network;
import com.pipefacades.recipe.FacadeRecipe;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(PipeFacades.MODID)
public class PipeFacades {
    public static final String MODID = "pipefacades";

    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MODID);
    private static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS = DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, MODID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    public static final RegistryObject<FacadeItem> FACADE = ITEMS.register("facade", () -> new FacadeItem(new Item.Properties()));
    public static final RegistryObject<RecipeSerializer<FacadeRecipe>> FACADE_RECIPE = RECIPE_SERIALIZERS.register("facade",
            () -> new SimpleCraftingRecipeSerializer<>(FacadeRecipe::new));

    /**
     * A facade can be made of any plain block; the creative tab only shows a handful of common ones.
     */
    private static final Block[] SHOWCASE = {
            Blocks.STONE, Blocks.COBBLESTONE, Blocks.STONE_BRICKS, Blocks.SMOOTH_STONE, Blocks.DEEPSLATE_BRICKS, Blocks.BRICKS,
            Blocks.OAK_PLANKS, Blocks.SPRUCE_PLANKS, Blocks.BIRCH_PLANKS, Blocks.DARK_OAK_PLANKS, Blocks.OAK_LOG,
            Blocks.DIRT, Blocks.GRASS_BLOCK, Blocks.SAND, Blocks.SANDSTONE, Blocks.QUARTZ_BLOCK,
            Blocks.WHITE_CONCRETE, Blocks.GRAY_CONCRETE, Blocks.BLACK_CONCRETE, Blocks.WHITE_WOOL,
            Blocks.IRON_BLOCK, Blocks.COPPER_BLOCK, Blocks.CUT_COPPER, Blocks.GLASS, Blocks.TINTED_GLASS
    };

    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.pipefacades"))
            .icon(() -> FacadeItem.of(Blocks.STONE_BRICKS, 1))
            .displayItems((parameters, output) -> {
                for (Block block : SHOWCASE) {
                    output.accept(FacadeItem.of(block, 1));
                }
            })
            .build());

    public PipeFacades() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(bus);
        RECIPE_SERIALIZERS.register(bus);
        TABS.register(bus);
        bus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(Network::register));
    }
}
