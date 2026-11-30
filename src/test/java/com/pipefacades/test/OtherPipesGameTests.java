// SPDX-License-Identifier: GPL-2.0-or-later

package com.pipefacades.test;

import com.pipefacades.PipeFacades;
import com.pipefacades.api.PipeFacadesApi;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Pipe mods that are only listed in the {@code pipefacades:facadable} tag. Each test checks one of them, if its jar
 * lies in {@code libs/}: that the listed ids exist, that the blocks take facades and keep working with them on.
 * Without the mod there is nothing to check, and the log says so.
 */
@GameTestHolder(PipeFacades.MODID)
@PrefixGameTestTemplate(false)
public class OtherPipesGameTests {
    private static final Logger LOGGER = LoggerFactory.getLogger("PipeFacadesTests");
    private static final BlockPos FIRST = new BlockPos(2, 2, 4);

    /**
     * Mod id to the blocks of it that take facades, and the blocks that are left out on purpose.
     * Juni's Warp Pipes ({@code warppipes}) is not here: its model is larger than the block and would hide the plates.
     */
    static final Map<String, List<String>> PIPES = Map.of(
            "simple_iron_pipes", List.of("iron_pipe", "iron_fitting"),
            "tobis_item_tubes", List.of("item_tube", "tube_intake", "filtered_output"),
            "universalpipe", List.of("pipe"),
            "notlogisticspipes", List.of("pipe_light", "pipe_dark"),
            "warp_pipes", List.of("green_warp_pipe", "red_warp_pipe", "white_warp_pipe", "black_warp_pipe", "clear_warp_pipe"));
    private static final List<String> NOT_PIPES = List.of("warp_pipes:pipe_bubbles", "warp_pipes:water_spout");

    private static void check(GameTestHelper helper, String mod) {
        if (!ModList.get().isLoaded(mod)) {
            LOGGER.warn("SKIPPED facades on {}: the mod is not loaded", mod);
            helper.succeed();
            return;
        }
        ServerLevel level = helper.getLevel();
        // every block of the mod is either listed or left out on purpose
        List<String> unlisted = new ArrayList<>();
        for (Map.Entry<net.minecraft.resources.ResourceKey<Block>, Block> entry : ForgeRegistries.BLOCKS.getEntries()) {
            ResourceLocation id = entry.getKey().location();
            if (!id.getNamespace().equals(mod)) continue;
            boolean facadable = PipeFacadesApi.isFacadable(entry.getValue().defaultBlockState());
            if (!facadable && !NOT_PIPES.contains(id.toString())) unlisted.add(id.toString());
            helper.assertTrue(!facadable || !NOT_PIPES.contains(id.toString()), id + " is not a pipe and should not take facades");
        }
        helper.assertTrue(unlisted.isEmpty(), "Blocks of " + mod + " that are missing in the facadable tag: " + unlisted);

        // two of each side by side, the way a player would place them, with facades all around the first one
        List<String> names = PIPES.get(mod);
        for (int i = 0; i < names.size(); i++) {
            String id = mod + ":" + names.get(i);
            Block block = FacadeGameTests.block(id);
            BlockPos pos = FIRST.offset(0, 0, -2 + i * 2);
            if (pos.getZ() > 7) pos = pos.offset(3, 2, -8);
            BlockPos absolute = helper.absolutePos(pos);
            for (BlockPos each : new BlockPos[]{absolute, absolute.east()}) {
                level.setBlockAndUpdate(each, Block.updateFromNeighbourShapes(block.defaultBlockState(), level, each));
            }
            for (BlockPos each : new BlockPos[]{absolute, absolute.east()}) {
                BlockState state = level.getBlockState(each);
                BlockState joined = Block.updateFromNeighbourShapes(state, level, each);
                if (joined != state) level.setBlockAndUpdate(each, joined);
            }
            BlockState state = level.getBlockState(absolute);
            helper.assertTrue(state.is(block), id + " should stay where it was placed");
            helper.assertTrue(PipeFacadesApi.isFacadable(state), id + " should take facades");
            AABB opening = FacadeGameTests.opening(helper, pos, Direction.EAST);
            LOGGER.info("{}: shape {}, towards the next one the facade gets {}", id,
                    state.getBlock().getShape(state, level, absolute, net.minecraft.world.phys.shapes.CollisionContext.empty()).bounds(),
                    opening == null ? "no opening" : "the opening " + opening);
            for (Direction side : Direction.values()) {
                helper.assertTrue(PipeFacadesApi.setFacade(level, absolute, side, Blocks.STONE_BRICKS.defaultBlockState()),
                        "A facade should go on the " + side + " side of " + id);
            }
            VoxelShape shape = state.getShape(level, absolute);
            VoxelShape collision = state.getCollisionShape(level, absolute);
            for (Direction.Axis axis : Direction.Axis.values()) {
                // at least: the clear warp pipe keeps a speck far outside its block in its shapes
                helper.assertTrue(shape.min(axis) <= 0.0 && shape.max(axis) >= 1.0, id + " with facades all around should fill its block space, but is " + shape.bounds());
                helper.assertTrue(collision.min(axis) <= 0.0 && collision.max(axis) >= 1.0, id + " with facades all around should be solid to walk on, but is " + collision.bounds());
            }
        }
        // the pipes tick and look at their neighbours; none of that may knock a facade off or break the pipe
        helper.runAfterDelay(40, () -> {
            for (int i = 0; i < names.size(); i++) {
                String id = mod + ":" + names.get(i);
                BlockPos pos = FIRST.offset(0, 0, -2 + i * 2);
                if (pos.getZ() > 7) pos = pos.offset(3, 2, -8);
                BlockPos absolute = helper.absolutePos(pos);
                helper.assertTrue(level.getBlockState(absolute).is(FacadeGameTests.block(id)), id + " should still be there");
                for (Direction side : Direction.values()) {
                    helper.assertTrue(PipeFacadesApi.getFacade(level, absolute, side) == Blocks.STONE_BRICKS.defaultBlockState(),
                            "The facade on the " + side + " side of " + id + " should still be there");
                }
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void simpleIronPipesTakeFacades(GameTestHelper helper) {
        check(helper, "simple_iron_pipes");
    }

    @GameTest(template = "empty")
    public static void tobisItemTubesTakeFacades(GameTestHelper helper) {
        check(helper, "tobis_item_tubes");
    }

    @GameTest(template = "empty")
    public static void universalPipeTakesFacades(GameTestHelper helper) {
        check(helper, "universalpipe");
    }

    @GameTest(template = "empty")
    public static void notLogisticsPipesTakeFacades(GameTestHelper helper) {
        check(helper, "notlogisticspipes");
    }

    @GameTest(template = "empty")
    public static void warpPipesTakeFacades(GameTestHelper helper) {
        check(helper, "warp_pipes");
    }
}
