// SPDX-License-Identifier: GPL-2.0-or-later

package com.pipefacades.test;

import com.pipefacades.PipeFacades;
import com.pipefacades.api.PipeFacadesApi;
import com.pipefacades.facade.FacadeData;
import com.pipefacades.facade.Facades;
import com.pipefacades.facade.ServerFacadeStore;
import com.pipefacades.item.FacadeItem;
import com.pipefacades.recipe.FacadeRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.Optional;

/**
 * Facades on the tubes of Aperture Tubes, which the development runs always load.
 */
@GameTestHolder(PipeFacades.MODID)
@PrefixGameTestTemplate(false)
public class FacadeGameTests {
    private static final BlockPos PIPE = new BlockPos(4, 2, 4);

    static Block block(String id) {
        ResourceLocation location = new ResourceLocation(id);
        if (!ForgeRegistries.BLOCKS.containsKey(location)) throw new IllegalStateException("Block " + id + " is not registered");
        return ForgeRegistries.BLOCKS.getValue(location);
    }

    private static BlockState placeTube(GameTestHelper helper) {
        helper.setBlock(PIPE, block("aperturetubes:vacuum_tube"));
        return helper.getBlockState(PIPE);
    }

    /**
     * The opening a facade on that side of the block would get, or null for a closed plate.
     */
    static AABB opening(GameTestHelper helper, BlockPos pos, Direction side) {
        BlockState state = helper.getBlockState(pos);
        return Facades.compat(state).passage(helper.getLevel(), helper.absolutePos(pos), state, side);
    }

    /**
     * Checks that an opening is a square around the middle of the side, {@code pixels} wide.
     */
    static void assertOpening(GameTestHelper helper, AABB opening, Direction side, int pixels, String what) {
        helper.assertTrue(opening != null, what + " should leave an opening in the facade");
        double min = (16 - pixels) / 32.0;
        double max = (16 + pixels) / 32.0;
        for (Direction.Axis axis : Direction.Axis.values()) {
            if (axis == side.getAxis()) continue;
            helper.assertTrue(Math.abs(opening.min(axis) - min) < 1.0E-6 && Math.abs(opening.max(axis) - max) < 1.0E-6,
                    what + ": the opening should be " + pixels + " pixels wide, but is " + opening);
        }
    }

    private static List<ItemEntity> droppedFacades(GameTestHelper helper) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(PIPE)).inflate(3),
                entity -> entity.getItem().is(PipeFacades.FACADE.get()));
    }

    @GameTest(template = "empty")
    public static void tubesTakeFacadesAndPlainBlocksDoNot(GameTestHelper helper) {
        BlockState tube = placeTube(helper);
        helper.assertTrue(PipeFacadesApi.isFacadable(tube), "A vacuum tube should take facades");
        helper.assertTrue(!PipeFacadesApi.isFacadable(Blocks.STONE.defaultBlockState()), "Stone should not take facades");
        helper.assertTrue(PipeFacadesApi.canBeFacade(Blocks.STONE.defaultBlockState()), "A facade can look like stone");
        helper.assertTrue(PipeFacadesApi.canBeFacade(Blocks.GLASS.defaultBlockState()), "A facade can look like glass");
        helper.assertTrue(!PipeFacadesApi.canBeFacade(Blocks.CHEST.defaultBlockState()), "A facade cannot look like a chest");
        helper.assertTrue(!PipeFacadesApi.canBeFacade(Blocks.OAK_SLAB.defaultBlockState()), "A facade cannot look like a slab");
        helper.assertTrue(!PipeFacadesApi.canBeFacade(tube), "A facade cannot look like a tube");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void facadeAddsPlateToShapes(GameTestHelper helper) {
        BlockState tube = placeTube(helper);
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(PIPE);
        VoxelShape bare = tube.getCollisionShape(level, pos);
        helper.assertTrue(bare.max(Direction.Axis.Y) < 0.9, "A bare tube should not reach the top of its block space");

        helper.assertTrue(PipeFacadesApi.setFacade(level, pos, Direction.UP, Blocks.STONE.defaultBlockState()), "Setting a facade should change something");
        helper.assertTrue(!PipeFacadesApi.setFacade(level, pos, Direction.UP, Blocks.STONE.defaultBlockState()), "Setting the same facade again should change nothing");
        helper.assertTrue(PipeFacadesApi.getFacade(level, pos, Direction.UP) == Blocks.STONE.defaultBlockState(), "The facade should be there");
        helper.assertTrue(PipeFacadesApi.getFacade(level, pos, Direction.DOWN) == null, "Other sides stay bare");

        VoxelShape collision = tube.getCollisionShape(level, pos);
        VoxelShape outline = tube.getShape(level, pos);
        helper.assertTrue(collision.max(Direction.Axis.Y) == 1.0 && outline.max(Direction.Axis.Y) == 1.0, "The plate should reach the top of the block space");
        helper.assertTrue(collision.min(Direction.Axis.X) == 0.0 && collision.max(Direction.Axis.X) == 1.0, "The plate should span the block space");
        helper.assertTrue(bare.max(Direction.Axis.Y) == tube.getBlock().getShape(tube, level, pos, net.minecraft.world.phys.shapes.CollisionContext.empty()).max(Direction.Axis.Y),
                "The tube's own shape should be untouched");
        // the same block somewhere else is still bare
        helper.assertTrue(tube.getCollisionShape(level, pos.above(3)).max(Direction.Axis.Y) < 0.9, "Facades belong to one position");

        helper.assertTrue(PipeFacadesApi.setFacade(level, pos, Direction.UP, null), "Removing should change something");
        helper.assertTrue(tube.getCollisionShape(level, pos).max(Direction.Axis.Y) < 0.9, "Without the facade the shape should be the tube's own again");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void facadeBetweenJoinedTubesGetsAnOpening(GameTestHelper helper) {
        Block tube = block("aperturetubes:vacuum_tube");
        BlockPos next = PIPE.east();
        helper.setBlock(PIPE, tube);
        for (Direction side : Direction.values()) {
            helper.assertTrue(opening(helper, PIPE, side) == null, "A tube on its own should keep its facades closed, but " + side + " is open");
        }
        // the second tube joins the first, which then grows an arm towards it
        BlockPos absolute = helper.absolutePos(next);
        helper.getLevel().setBlockAndUpdate(absolute, Block.updateFromNeighbourShapes(tube.defaultBlockState(), helper.getLevel(), absolute));

        assertOpening(helper, opening(helper, PIPE, Direction.EAST), Direction.EAST, 8, "A tube that joins the next one");
        assertOpening(helper, opening(helper, next, Direction.WEST), Direction.WEST, 8, "The tube joined to");
        helper.assertTrue(opening(helper, PIPE, Direction.WEST) == null, "The far end of the tube should stay closed");
        helper.assertTrue(opening(helper, PIPE, Direction.UP) == null, "The top of the tube should stay closed");

        // a facade in between changes neither the connection nor the outline of the plate
        PipeFacadesApi.setFacade(helper.getLevel(), helper.absolutePos(PIPE), Direction.EAST, Blocks.STONE.defaultBlockState());
        assertOpening(helper, opening(helper, PIPE, Direction.EAST), Direction.EAST, 8, "A tube with a facade towards the next one");
        VoxelShape shape = helper.getBlockState(PIPE).getShape(helper.getLevel(), helper.absolutePos(PIPE));
        helper.assertTrue(shape.min(Direction.Axis.Z) == 0.0 && shape.max(Direction.Axis.Z) == 1.0, "The plate should keep its full outline");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void facadeItemCoversClickedSide(GameTestHelper helper) {
        placeTube(helper);
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(PIPE);
        Player player = helper.makeMockSurvivalPlayer();
        ItemStack stack = FacadeItem.of(Blocks.OAK_LOG, 3);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);

        BlockHitResult north = new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0, -0.25), Direction.NORTH, pos, false);
        InteractionResult result = stack.onItemUseFirst(new UseOnContext(level, player, InteractionHand.MAIN_HAND, stack, north));
        helper.assertTrue(result.consumesAction(), "Using a facade on a tube should do something, but was " + result);
        BlockState facade = PipeFacadesApi.getFacade(level, pos, Direction.NORTH);
        helper.assertTrue(facade != null && facade.is(Blocks.OAK_LOG), "The clicked side should look like an oak log, but is " + facade);
        helper.assertTrue(facade.getValue(RotatedPillarBlock.AXIS) == Direction.Axis.Z, "A log clicked onto the north side should lie along that axis");
        helper.assertTrue(stack.getCount() == 2, "One facade should be used up");

        result = stack.onItemUseFirst(new UseOnContext(level, player, InteractionHand.MAIN_HAND, stack, north));
        helper.assertTrue(result == InteractionResult.FAIL && stack.getCount() == 2, "A covered side takes no second facade");

        BlockHitResult stone = new BlockHitResult(Vec3.atCenterOf(pos.below()), Direction.UP, pos.below(), false);
        result = stack.onItemUseFirst(new UseOnContext(level, player, InteractionHand.MAIN_HAND, stack, stone));
        helper.assertTrue(result == InteractionResult.PASS, "Facades do not go onto ordinary blocks");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void hittingFacadeTakesItOffAndLeavesTheTube(GameTestHelper helper) {
        BlockState tube = placeTube(helper);
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(PIPE);
        PipeFacadesApi.setFacade(level, pos, Direction.NORTH, Blocks.STONE.defaultBlockState());
        PipeFacadesApi.setFacade(level, pos, Direction.UP, Blocks.GLASS.defaultBlockState());

        // stand north of the tube and look south, straight at the middle of the north plate
        Player player = helper.makeMockSurvivalPlayer();
        Vec3 target = Vec3.atCenterOf(pos);
        player.moveTo(target.x, target.y - player.getEyeHeight(), target.z - 2.5, 0.0F, 0.0F);
        helper.assertTrue(Facades.pickPlate(player, pos, Facades.get(level, pos)) == Direction.NORTH, "The player should be aiming at the north plate");

        PlayerInteractEvent.LeftClickBlock event = ForgeHooks.onLeftClickBlock(player, pos, Direction.NORTH, net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK);
        helper.assertTrue(event.isCanceled(), "Hitting a facade should not start breaking the tube");
        helper.assertTrue(PipeFacadesApi.getFacade(level, pos, Direction.NORTH) == null, "The facade that was hit should be gone");
        helper.assertTrue(PipeFacadesApi.getFacade(level, pos, Direction.UP) != null, "The other facade should stay");
        helper.assertTrue(level.getBlockState(pos) == tube, "The tube should stay");
        List<ItemEntity> drops = droppedFacades(helper);
        helper.assertTrue(drops.size() == 1 && FacadeItem.getBlock(drops.get(0).getItem()) == Blocks.STONE, "The stone facade should drop as an item");
        drops.forEach(ItemEntity::discard);

        // right after, further hits are swallowed so that holding the button does no more damage
        event = ForgeHooks.onLeftClickBlock(player, pos, Direction.NORTH, net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK);
        helper.assertTrue(event.isCanceled() && level.getBlockState(pos) == tube, "A hit right after should be ignored");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void facadesDropWhenTheTubeGoes(GameTestHelper helper) {
        placeTube(helper);
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(PIPE);
        PipeFacadesApi.setFacade(level, pos, Direction.EAST, Blocks.BRICKS.defaultBlockState());
        PipeFacadesApi.setFacade(level, pos, Direction.WEST, Blocks.BRICKS.defaultBlockState());

        // a different tube block in the same place keeps them
        helper.setBlock(PIPE, block("aperturetubes:vacuum_junction"));
        helper.assertTrue(PipeFacadesApi.getFacade(level, pos, Direction.EAST) != null, "Facades should stay when one tube block replaces another");

        helper.setBlock(PIPE, Blocks.AIR);
        helper.assertTrue(Facades.get(level, pos) == null, "Facades should be gone with the tube");
        int dropped = droppedFacades(helper).stream().mapToInt(entity -> entity.getItem().getCount()).sum();
        helper.assertTrue(dropped == 2, "Both facades should drop, but " + dropped + " did");
        droppedFacades(helper).forEach(ItemEntity::discard);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void facadesAreSavedAndFoundByChunk(GameTestHelper helper) {
        placeTube(helper);
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(PIPE);
        PipeFacadesApi.setFacade(level, pos, Direction.SOUTH, Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
        PipeFacadesApi.setFacade(level, pos, Direction.DOWN, Blocks.GRASS_BLOCK.defaultBlockState());

        FacadeData data = Facades.get(level, pos);
        helper.assertTrue(data != null && data.mask() == (1 << Direction.SOUTH.get3DDataValue() | 1 << Direction.DOWN.get3DDataValue()), "Two sides should be covered");
        helper.assertTrue(FacadeData.load(data.save()).equals(data), "Facades should survive saving and loading");
        net.minecraft.network.FriendlyByteBuf buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        data.write(buf);
        helper.assertTrue(FacadeData.read(buf).equals(data), "Facades should survive the trip to the client");

        ServerFacadeStore store = (ServerFacadeStore) Facades.store(level);
        helper.assertTrue(store.inChunk(new ChunkPos(pos)).get(pos.asLong()) == data, "The chunk's facades should include this one");
        helper.assertTrue(store.inChunk(new ChunkPos(pos.getX() + 64 >> 4, pos.getZ() >> 4)).isEmpty(), "A chunk far away should have none");
        PipeFacadesApi.setFacade(level, pos, Direction.SOUTH, null);
        PipeFacadesApi.setFacade(level, pos, Direction.DOWN, null);
        helper.assertTrue(store.inChunk(new ChunkPos(pos)).isEmpty(), "Removed facades should leave the chunk's list");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void blockAndNuggetCraftFacades(GameTestHelper helper) {
        helper.assertTrue(craft(helper, new ItemStack(Blocks.STONE), new ItemStack(Items.IRON_NUGGET))
                .filter(result -> result.is(PipeFacades.FACADE.get()) && result.getCount() == FacadeRecipe.YIELD && FacadeItem.getBlock(result) == Blocks.STONE)
                .isPresent(), "Stone and an iron nugget should give stone facades");
        helper.assertTrue(craft(helper, new ItemStack(Items.IRON_NUGGET), new ItemStack(Blocks.GLASS))
                .filter(result -> FacadeItem.getBlock(result) == Blocks.GLASS).isPresent(), "The order should not matter");
        helper.assertTrue(craft(helper, new ItemStack(Blocks.CHEST), new ItemStack(Items.IRON_NUGGET))
                .filter(result -> result.is(PipeFacades.FACADE.get())).isEmpty(), "A chest should give no facade");
        helper.assertTrue(craft(helper, new ItemStack(Blocks.STONE), new ItemStack(Blocks.STONE), new ItemStack(Items.IRON_NUGGET))
                .filter(result -> result.is(PipeFacades.FACADE.get())).isEmpty(), "Two blocks should give no facade");
        helper.assertTrue(craft(helper, new ItemStack(Blocks.STONE))
                .filter(result -> result.is(PipeFacades.FACADE.get())).isEmpty(), "A block alone should give no facade");
        helper.succeed();
    }

    private static Optional<ItemStack> craft(GameTestHelper helper, ItemStack... ingredients) {
        AbstractContainerMenu menu = new AbstractContainerMenu(null, -1) {
            @Override
            public ItemStack quickMoveStack(Player player, int index) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(Player player) {
                return true;
            }
        };
        CraftingContainer container = new TransientCraftingContainer(menu, 3, 3);
        for (int i = 0; i < ingredients.length; i++) {
            container.setItem(i, ingredients[i]);
        }
        Optional<CraftingRecipe> recipe = helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, container, helper.getLevel());
        return recipe.map(found -> found.assemble(container, helper.getLevel().registryAccess()));
    }
}
