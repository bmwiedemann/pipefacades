// SPDX-License-Identifier: GPL-2.0-or-later

package com.pipefacades.item;

import com.pipefacades.PipeFacades;
import com.pipefacades.facade.FacadeData;
import com.pipefacades.facade.Facades;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * A thin plate that looks like a block. Which block is kept in the item's {@code Block} tag.
 */
public class FacadeItem extends Item {
    private static final String BLOCK_TAG = "Block";

    public FacadeItem(Properties properties) {
        super(properties);
    }

    public static ItemStack of(Block block, int count) {
        ItemStack stack = new ItemStack(PipeFacades.FACADE.get(), count);
        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(block);
        if (id != null) stack.getOrCreateTag().putString(BLOCK_TAG, id.toString());
        return stack;
    }

    /**
     * The block this facade looks like, or null for a facade item without one.
     */
    @Nullable
    public static Block getBlock(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(BLOCK_TAG)) return null;
        ResourceLocation id = ResourceLocation.tryParse(tag.getString(BLOCK_TAG));
        if (id == null || !ForgeRegistries.BLOCKS.containsKey(id)) return null;
        Block block = ForgeRegistries.BLOCKS.getValue(id);
        return block == null || block == Blocks.AIR ? null : block;
    }

    @Override
    public Component getName(ItemStack stack) {
        Block block = getBlock(stack);
        return block == null ? super.getName(stack) : Component.translatable("item.pipefacades.facade.of", block.getName());
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.pipefacades.facade.tooltip.use").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.pipefacades.facade.tooltip.remove").withStyle(ChatFormatting.GRAY));
    }

    /**
     * Runs before the pipe gets the click, so that a facade goes on instead of the pipe's own screen opening.
     */
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState pipe = level.getBlockState(pos);
        if (!Facades.isFacadable(pipe)) return InteractionResult.PASS;
        Block block = getBlock(stack);
        if (block == null) return InteractionResult.PASS;

        Direction side = context.getClickedFace();
        FacadeData present = Facades.get(level, pos);
        if (present != null && present.has(side)) return InteractionResult.FAIL;
        if (!Facades.compat(pipe).canAttach(level, pos, pipe, side)) return InteractionResult.FAIL;
        BlockState facade = facadeState(block, context);
        if (facade == null) return InteractionResult.FAIL;
        if (level.isClientSide) return InteractionResult.SUCCESS;

        if (!Facades.set((ServerLevel) level, pos, side, facade)) return InteractionResult.FAIL;
        SoundType sound = facade.getSoundType(level, pos, context.getPlayer());
        level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1.0F) / 2.0F, sound.getPitch() * 0.8F);
        Player player = context.getPlayer();
        if (player == null || !player.getAbilities().instabuild) stack.shrink(1);
        return InteractionResult.CONSUME;
    }

    /**
     * The state a facade of the block takes: turned the way the block itself would be when placed like this, if that is still a plain block.
     */
    @Nullable
    private static BlockState facadeState(Block block, UseOnContext context) {
        BlockState state = null;
        try {
            state = block.getStateForPlacement(new BlockPlaceContext(context));
        } catch (RuntimeException ignored) {
            // some blocks expect to be placed for real
        }
        if (state != null && state.getBlock() == block && Facades.canBeFacade(state)) return state;
        state = block.defaultBlockState();
        return Facades.canBeFacade(state) ? state : null;
    }
}
