// SPDX-License-Identifier: GPL-2.0-or-later

package com.pipefacades.test;

import com.pipefacades.PipeFacades;
import com.pipefacades.api.PipeFacadesApi;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Simple Copper Pipes is a Fabric mod; it only runs here when the development run was started with {@code -Pconnector}
 * and its jar lies in {@code run/mods}. These tests check that it works on Forge that way, and that its pipes take facades.
 * Without the mod they have nothing to check and say so in the log.
 */
@GameTestHolder(PipeFacades.MODID)
@PrefixGameTestTemplate(false)
public class CopperPipesGameTests {
    private static final Logger LOGGER = LoggerFactory.getLogger("PipeFacadesTests");
    private static final String SCP = "simple_copper_pipes";

    private static boolean skip(GameTestHelper helper, String test) {
        if (ModList.get().isLoaded(SCP)) return false;
        LOGGER.warn("SKIPPED {}: Simple Copper Pipes is not loaded", test);
        helper.succeed();
        return true;
    }

    private static BlockState pipe(Direction facing) {
        return FacadeGameTests.block(SCP + ":waxed_copper_pipe").defaultBlockState().setValue(BlockStateProperties.FACING, facing);
    }

    private static void place(GameTestHelper helper, BlockPos pos, String id) {
        BlockPos absolute = helper.absolutePos(pos);
        Block block = FacadeGameTests.block(id);
        helper.getLevel().setBlockAndUpdate(absolute, Block.updateFromNeighbourShapes(block.defaultBlockState(), helper.getLevel(), absolute));
    }

    private static Container barrel(GameTestHelper helper, BlockPos pos, ItemStack... contents) {
        helper.setBlock(pos, Blocks.BARREL);
        Container container = (Container) helper.getBlockEntity(pos);
        for (int i = 0; i < contents.length; i++) {
            container.setItem(i, contents[i]);
        }
        return container;
    }

    /**
     * Sets one side of a copper filter the way its screen would, through the saved form of the block.
     */
    private static void setFilterSide(GameTestHelper helper, BlockPos pos, Direction side, boolean onlyThese, Item sample) {
        BlockEntity filter = helper.getBlockEntity(pos);
        CompoundTag tag = filter.saveWithoutMetadata();
        ListTag sides = tag.getList("sideFilters", 10);
        CompoundTag sideTag = new CompoundTag();
        sideTag.putByte("Side", (byte) side.get3DDataValue());
        sideTag.putBoolean("Whitelist", onlyThese);
        ListTag items = new ListTag();
        CompoundTag item = new ItemStack(sample).save(new CompoundTag());
        item.putByte("Slot", (byte) 0);
        items.add(item);
        sideTag.put("Items", items);
        sides.add(sideTag);
        tag.put("sideFilters", sides);
        filter.load(tag);
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void copperPipesMoveItemsThroughJoinedFittings(GameTestHelper helper) {
        if (skip(helper, "copperPipesMoveItemsThroughJoinedFittings")) return;
        barrel(helper, new BlockPos(1, 2, 1), new ItemStack(Items.DIAMOND, 8));
        helper.setBlock(new BlockPos(2, 2, 1), pipe(Direction.EAST));
        place(helper, new BlockPos(3, 2, 1), SCP + ":copper_fitting");
        place(helper, new BlockPos(4, 2, 1), SCP + ":waxed_copper_fitting");
        helper.setBlock(new BlockPos(5, 2, 1), pipe(Direction.EAST));
        Container target = barrel(helper, new BlockPos(6, 2, 1));

        helper.assertTrue(helper.getBlockState(new BlockPos(3, 2, 1)).getValue(PipeBlock.EAST), "The fittings should join each other");
        helper.succeedWhen(() -> helper.assertTrue(target.countItem(Items.DIAMOND) == 8, "Diamonds that arrived: " + target.countItem(Items.DIAMOND)));
    }

    @GameTest(template = "empty", timeoutTicks = 800)
    public static void copperFilterSortsOnForge(GameTestHelper helper) {
        if (skip(helper, "copperFilterSortsOnForge")) return;
        barrel(helper, new BlockPos(1, 2, 1), new ItemStack(Items.DIAMOND, 6), new ItemStack(Items.COBBLESTONE, 6));
        helper.setBlock(new BlockPos(2, 2, 1), pipe(Direction.EAST));
        place(helper, new BlockPos(3, 2, 1), SCP + ":copper_filter");
        helper.setBlock(new BlockPos(4, 2, 1), pipe(Direction.EAST));
        Container diamonds = barrel(helper, new BlockPos(5, 2, 1));
        helper.setBlock(new BlockPos(3, 2, 2), pipe(Direction.SOUTH));
        Container rest = barrel(helper, new BlockPos(3, 2, 3));

        BlockPos filter = new BlockPos(3, 2, 1);
        helper.assertTrue(helper.getBlockState(filter).getValue(PipeBlock.EAST) && helper.getBlockState(filter).getValue(PipeBlock.WEST), "The filter should join its pipes");
        setFilterSide(helper, filter, Direction.EAST, true, Items.DIAMOND);
        setFilterSide(helper, filter, Direction.SOUTH, false, Items.DIAMOND);

        helper.succeedWhen(() -> {
            helper.assertTrue(diamonds.countItem(Items.DIAMOND) == 6, "Diamonds east: " + diamonds.countItem(Items.DIAMOND));
            helper.assertTrue(rest.countItem(Items.COBBLESTONE) == 6, "Cobblestone south: " + rest.countItem(Items.COBBLESTONE));
            helper.assertTrue(diamonds.countItem(Items.COBBLESTONE) == 0 && rest.countItem(Items.DIAMOND) == 0, "Items went through the wrong side");
        });
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void copperPipesPassThroughFacades(GameTestHelper helper) {
        if (skip(helper, "copperPipesPassThroughFacades")) return;
        barrel(helper, new BlockPos(1, 2, 1), new ItemStack(Items.DIAMOND, 4));
        BlockPos[] line = {new BlockPos(2, 2, 1), new BlockPos(3, 2, 1), new BlockPos(4, 2, 1)};
        for (BlockPos pos : line) {
            helper.setBlock(pos, pipe(Direction.EAST));
        }
        // on its own; joined like a pipe placed by hand, the bare block state claims connections at both ends
        BlockPos open = new BlockPos(4, 2, 3);
        BlockPos absoluteOpen = helper.absolutePos(open);
        helper.getLevel().setBlockAndUpdate(absoluteOpen, Block.updateFromNeighbourShapes(pipe(Direction.EAST), helper.getLevel(), absoluteOpen));
        Container target = barrel(helper, new BlockPos(5, 2, 1));

        // the pipe in the middle is the one inside the wall: a facade on both ends, pipes carrying on behind them
        BlockPos inWall = helper.absolutePos(line[1]);
        PipeFacadesApi.setFacade(helper.getLevel(), inWall, Direction.WEST, Blocks.STONE_BRICKS.defaultBlockState());
        PipeFacadesApi.setFacade(helper.getLevel(), inWall, Direction.EAST, Blocks.STONE_BRICKS.defaultBlockState());
        FacadeGameTests.assertOpening(helper, FacadeGameTests.opening(helper, line[1], Direction.EAST), Direction.EAST, 8, "A copper pipe that carries on to the east");
        FacadeGameTests.assertOpening(helper, FacadeGameTests.opening(helper, line[1], Direction.WEST), Direction.WEST, 8, "A copper pipe that is fed from the west");
        helper.assertTrue(FacadeGameTests.opening(helper, line[1], Direction.UP) == null, "The top of a copper pipe should stay closed");
        // a pipe that ends in the open keeps its caps
        helper.assertTrue(FacadeGameTests.opening(helper, open, Direction.EAST) == null, "The open front of a copper pipe should stay closed");
        helper.assertTrue(FacadeGameTests.opening(helper, open, Direction.WEST) == null, "The open back of a copper pipe should stay closed");

        helper.succeedWhen(() -> helper.assertTrue(target.countItem(Items.DIAMOND) == 4, "Diamonds that arrived: " + target.countItem(Items.DIAMOND)));
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void copperPipesWorkBehindFacades(GameTestHelper helper) {
        if (skip(helper, "copperPipesWorkBehindFacades")) return;
        barrel(helper, new BlockPos(1, 2, 1), new ItemStack(Items.DIAMOND, 4));
        BlockPos[] line = {new BlockPos(2, 2, 1), new BlockPos(3, 2, 1), new BlockPos(4, 2, 1)};
        helper.setBlock(line[0], pipe(Direction.EAST));
        place(helper, line[1], SCP + ":copper_fitting");
        helper.setBlock(line[2], pipe(Direction.EAST));
        Container target = barrel(helper, new BlockPos(5, 2, 1));

        for (BlockPos pos : line) {
            BlockState state = helper.getBlockState(pos);
            BlockPos absolute = helper.absolutePos(pos);
            helper.assertTrue(PipeFacadesApi.isFacadable(state), state.getBlock() + " should take facades");
            for (Direction side : new Direction[]{Direction.UP, Direction.NORTH, Direction.SOUTH}) {
                PipeFacadesApi.setFacade(helper.getLevel(), absolute, side, Blocks.STONE_BRICKS.defaultBlockState());
            }
            helper.assertTrue(state.getCollisionShape(helper.getLevel(), absolute).max(Direction.Axis.Y) == 1.0, "The plate should be part of the shape of " + state.getBlock());
        }
        helper.succeedWhen(() -> helper.assertTrue(target.countItem(Items.DIAMOND) == 4, "Diamonds that arrived: " + target.countItem(Items.DIAMOND)));
    }
}
