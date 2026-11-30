// SPDX-License-Identifier: GPL-2.0-or-later

package com.pipefacades.test;

import com.pipefacades.PipeFacades;
import com.pipefacades.api.PipeFacadesApi;
import com.pipefacades.item.FacadeItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * Development aid, off unless the game is started with {@code -Dpipefacades.showcase=true} (Gradle: {@code -Pshowcase}).
 * Creates a flat world, builds one of everything, takes screenshots into {@code run/screenshots} and quits.
 */
public final class Showcase {
    static final boolean ENABLED = Boolean.getBoolean("pipefacades.showcase");
    private static final Logger LOGGER = LoggerFactory.getLogger("PipeFacadesShowcase");
    private static final String WORLD = "pipefacades_showcase";
    private static final String SCP = "simple_copper_pipes";
    private static final int Y = -60;
    private static final int COPPER_Z = 8;
    private static final int FACADE_Z = 4;
    private static final int TUBE_Z = 0;
    private static final BlockPos FILTER = new BlockPos(4, Y, COPPER_Z);
    // two walls with a pipe going through each: the pipe block inside the wall carries a facade on both ends
    private static final int WALL_Z = 4;
    private static final int COPPER_WALL_X = 10;
    private static final int TUBE_WALL_X = 14;
    // pipes of other mods, as far as they are loaded: three in a row each, the middle one with facades in front, behind and on top
    private static final int OTHER_Z = -11;
    private static final String[] OTHER_PIPES = {
            "simple_iron_pipes:iron_pipe", "simple_iron_pipes:iron_fitting", "tobis_item_tubes:item_tube", "universalpipe:pipe",
            "notlogisticspipes:pipe_light", "warp_pipes:green_warp_pipe", "warp_pipes:clear_warp_pipe"};

    private Showcase() {
    }

    @Mod.EventBusSubscriber(modid = PipeFacades.MODID)
    public static final class Server {
        private Server() {
        }

        @SubscribeEvent
        public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
            if (!ENABLED || !(event.getEntity() instanceof ServerPlayer player)) return;
            ServerLevel level = player.serverLevel();
            level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, level.getServer());
            level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, level.getServer());
            level.setDayTime(6000);
            build(level);
            player.getInventory().setItem(0, FacadeItem.of(Blocks.STONE_BRICKS, 16));
            player.getInventory().setItem(1, FacadeItem.of(Blocks.OAK_PLANKS, 16));
            player.getInventory().setItem(2, FacadeItem.of(Blocks.GLASS, 16));
            player.getInventory().setItem(3, FacadeItem.of(Blocks.GRASS_BLOCK, 16));
            player.getInventory().setItem(4, FacadeItem.of(Blocks.OAK_LOG, 16));
            player.getInventory().selected = 8;
            LOGGER.info("Showcase scene built");
        }

        private static void build(ServerLevel level) {
            List<BlockPos> placed = new ArrayList<>();
            if (ModList.get().isLoaded(SCP)) {
                // a line with two joined fittings and a filter that branches off
                barrel(level, new BlockPos(0, Y, COPPER_Z), new ItemStack(Items.DIAMOND, 64), new ItemStack(Items.COBBLESTONE, 64));
                set(level, placed, new BlockPos(1, Y, COPPER_Z), pipe("copper_pipe", Direction.EAST));
                set(level, placed, new BlockPos(2, Y, COPPER_Z), block(SCP + ":copper_fitting").defaultBlockState());
                set(level, placed, new BlockPos(3, Y, COPPER_Z), block(SCP + ":exposed_copper_fitting").defaultBlockState());
                set(level, placed, FILTER, block(SCP + ":copper_filter").defaultBlockState());
                set(level, placed, new BlockPos(5, Y, COPPER_Z), pipe("copper_pipe", Direction.EAST));
                barrel(level, new BlockPos(6, Y, COPPER_Z));
                set(level, placed, new BlockPos(4, Y, COPPER_Z - 1), pipe("copper_pipe", Direction.NORTH));
                barrel(level, new BlockPos(4, Y, COPPER_Z - 2));
                // the other kinds of filter, on their own
                set(level, placed, new BlockPos(0, Y + 2, COPPER_Z), block(SCP + ":exposed_copper_filter").defaultBlockState());
                set(level, placed, new BlockPos(2, Y + 2, COPPER_Z), block(SCP + ":weathered_copper_filter").defaultBlockState());
                set(level, placed, new BlockPos(3, Y + 2, COPPER_Z), block(SCP + ":oxidized_copper_filter").defaultBlockState());

                // copper pipes behind facades
                barrel(level, new BlockPos(0, Y, FACADE_Z), new ItemStack(Items.DIAMOND, 64));
                for (int x = 1; x <= 5; x++) {
                    set(level, placed, new BlockPos(x, Y, FACADE_Z), pipe("copper_pipe", Direction.EAST));
                }
                barrel(level, new BlockPos(6, Y, FACADE_Z));

                wall(level, COPPER_WALL_X);
                barrel(level, new BlockPos(COPPER_WALL_X, Y + 1, WALL_Z - 3), new ItemStack(Items.DIAMOND, 64));
                for (int z = WALL_Z - 2; z <= WALL_Z + 2; z++) {
                    set(level, placed, new BlockPos(COPPER_WALL_X, Y + 1, z), pipe("copper_pipe", Direction.SOUTH));
                }
            }
            wall(level, TUBE_WALL_X);
            for (int z = WALL_Z - 2; z <= WALL_Z + 2; z++) {
                set(level, placed, new BlockPos(TUBE_WALL_X, Y + 1, z), block("aperturetubes:vacuum_tube").defaultBlockState());
            }
            for (int x = 0; x <= 6; x++) {
                set(level, placed, new BlockPos(x, Y, TUBE_Z), block("aperturetubes:vacuum_tube").defaultBlockState());
            }
            List<BlockPos> others = new ArrayList<>();
            for (int i = 0; i < OTHER_PIPES.length; i++) {
                ResourceLocation id = new ResourceLocation(OTHER_PIPES[i]);
                if (!ForgeRegistries.BLOCKS.containsKey(id)) continue;
                BlockState state = ForgeRegistries.BLOCKS.getValue(id).defaultBlockState();
                if (id.getNamespace().equals("simple_iron_pipes") && state.hasProperty(BlockStateProperties.FACING)) {
                    state = state.setValue(BlockStateProperties.FACING, Direction.SOUTH);
                }
                LOGGER.info("{} takes facades: {}", id, PipeFacadesApi.isFacadable(state));
                for (int dz = -1; dz <= 1; dz++) {
                    set(level, placed, new BlockPos(i * 2, Y, OTHER_Z + dz), state);
                }
                others.add(new BlockPos(i * 2, Y, OTHER_Z));
            }
            // let everything join its neighbours the way it would when placed by hand
            for (BlockPos pos : placed) {
                BlockState state = level.getBlockState(pos);
                BlockState joined = Block.updateFromNeighbourShapes(state, level, pos);
                if (joined != state) level.setBlockAndUpdate(pos, joined);
            }
            if (ModList.get().isLoaded(SCP)) {
                configureFilter(level, FILTER, Direction.EAST, true, Items.DIAMOND, Items.EMERALD);
                configureFilter(level, FILTER, Direction.NORTH, false, Items.DIAMOND, Items.EMERALD);
                facades(level, FACADE_Z);
                passage(level, COPPER_WALL_X);
            }
            facades(level, TUBE_Z);
            passage(level, TUBE_WALL_X);
            for (BlockPos pos : others) {
                for (Direction side : new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.UP}) {
                    boolean set = PipeFacadesApi.setFacade(level, pos, side, Blocks.STONE_BRICKS.defaultBlockState());
                    if (!set) LOGGER.warn("No facade on the {} side of {}", side, level.getBlockState(pos));
                }
            }
        }

        private static void wall(ServerLevel level, int x) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = 0; dy <= 2; dy++) {
                    level.setBlockAndUpdate(new BlockPos(x + dx, Y + dy, WALL_Z), Blocks.STONE_BRICKS.defaultBlockState());
                }
            }
            level.setBlockAndUpdate(new BlockPos(x, Y + 1, WALL_Z), Blocks.AIR.defaultBlockState());
        }

        private static void passage(ServerLevel level, int x) {
            BlockPos inWall = new BlockPos(x, Y + 1, WALL_Z);
            PipeFacadesApi.setFacade(level, inWall, Direction.NORTH, Blocks.STONE_BRICKS.defaultBlockState());
            PipeFacadesApi.setFacade(level, inWall, Direction.SOUTH, Blocks.STONE_BRICKS.defaultBlockState());
        }

        private static void facades(ServerLevel level, int z) {
            BlockState bricks = Blocks.STONE_BRICKS.defaultBlockState();
            BlockState glass = Blocks.GLASS.defaultBlockState();
            BlockState planks = Blocks.OAK_PLANKS.defaultBlockState();
            // x=1: one side, x=2: front and top, x=3: glass, x=4: boxed in, x=5: grass on top of a log
            PipeFacadesApi.setFacade(level, new BlockPos(1, Y, z), Direction.SOUTH, bricks);
            PipeFacadesApi.setFacade(level, new BlockPos(2, Y, z), Direction.SOUTH, bricks);
            PipeFacadesApi.setFacade(level, new BlockPos(2, Y, z), Direction.UP, bricks);
            PipeFacadesApi.setFacade(level, new BlockPos(3, Y, z), Direction.SOUTH, glass);
            PipeFacadesApi.setFacade(level, new BlockPos(3, Y, z), Direction.UP, glass);
            for (Direction side : Direction.values()) {
                PipeFacadesApi.setFacade(level, new BlockPos(4, Y, z), side, planks);
            }
            PipeFacadesApi.setFacade(level, new BlockPos(5, Y, z), Direction.UP, Blocks.GRASS_BLOCK.defaultBlockState());
            PipeFacadesApi.setFacade(level, new BlockPos(5, Y, z), Direction.SOUTH, Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
        }

        private static Block block(String id) {
            return FacadeGameTests.block(id);
        }

        private static BlockState pipe(String name, Direction facing) {
            return block(SCP + ":" + name).defaultBlockState().setValue(BlockStateProperties.FACING, facing);
        }

        private static void set(ServerLevel level, List<BlockPos> placed, BlockPos pos, BlockState state) {
            level.setBlockAndUpdate(pos, state);
            placed.add(pos);
        }

        private static void barrel(ServerLevel level, BlockPos pos, ItemStack... contents) {
            level.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
            Container container = (Container) level.getBlockEntity(pos);
            for (int i = 0; i < contents.length; i++) {
                container.setItem(i, contents[i]);
            }
        }

        private static void configureFilter(ServerLevel level, BlockPos pos, Direction side, boolean onlyThese, Item... samples) {
            BlockEntity filter = level.getBlockEntity(pos);
            CompoundTag tag = filter.saveWithoutMetadata();
            ListTag sides = tag.getList("sideFilters", 10);
            CompoundTag sideTag = new CompoundTag();
            sideTag.putByte("Side", (byte) side.get3DDataValue());
            sideTag.putBoolean("Whitelist", onlyThese);
            ListTag items = new ListTag();
            for (int i = 0; i < samples.length; i++) {
                CompoundTag item = new ItemStack(samples[i]).save(new CompoundTag());
                item.putByte("Slot", (byte) i);
                items.add(item);
            }
            sideTag.put("Items", items);
            sides.add(sideTag);
            tag.put("sideFilters", sides);
            filter.load(tag);
            filter.setChanged();
        }
    }

    @Mod.EventBusSubscriber(modid = PipeFacades.MODID, value = Dist.CLIENT)
    public static final class Client {
        private static boolean worldRequested;
        private static int ticksInWorld;

        private Client() {
        }

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (!ENABLED || event.phase != TickEvent.Phase.END) return;
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.level == null || minecraft.player == null) {
                if (!worldRequested && minecraft.screen instanceof TitleScreen) {
                    worldRequested = true;
                    createWorld(minecraft);
                }
                return;
            }
            ticksInWorld++;
            boolean copper = ModList.get().isLoaded(SCP);
            switch (ticksInWorld) {
                case 100 -> look(minecraft, 3.5, Y + 2.5, 14.5, 180, 22);
                case 160 -> shot(minecraft, "1_overview");
                case 170 -> look(minecraft, 3.0, Y + 0.2, COPPER_Z + 3.3, 180, 12);
                case 230 -> shot(minecraft, copper ? "2_copper_fittings_and_filter" : "2_no_copper_pipes");
                case 240 -> look(minecraft, 3.5, Y + 0.6, FACADE_Z + 3.3, 180, 20);
                case 300 -> shot(minecraft, "3_facades_on_copper_pipes");
                case 310 -> look(minecraft, 3.5, Y + 0.6, TUBE_Z + 3.3, 180, 20);
                case 370 -> shot(minecraft, "4_facades_on_vacuum_tubes");
                case 380 -> look(minecraft, 6.5, Y + 1.8, FACADE_Z - 2.2, 55, 30);
                case 440 -> shot(minecraft, "5_facades_from_behind");
                case 450 -> {
                    if (copper) look(minecraft, 6.5, Y, COPPER_Z + 2.5, 135, 10);
                }
                case 500 -> {
                    if (copper) {
                        // click the flange on the east side of the filter, with an empty hand
                        Vec3 flange = new Vec3(FILTER.getX() + 0.95, FILTER.getY() + 0.5, FILTER.getZ() + 0.82);
                        minecraft.gameMode.useItemOn(minecraft.player, InteractionHand.MAIN_HAND, new BlockHitResult(flange, Direction.SOUTH, FILTER, false));
                    }
                }
                case 540 -> {
                    if (copper) shot(minecraft, "6_filter_screen");
                }
                case 550 -> {
                    minecraft.player.closeContainer();
                    minecraft.options.hideGui = false;
                    minecraft.player.getInventory().selected = 0;
                }
                case 580 -> shot(minecraft, "7_facade_items");
                case 590 -> look(minecraft, 12.5, Y + 1.2, WALL_Z + 5.5, 180, 8);
                case 650 -> shot(minecraft, "8_wall_passages_front");
                case 660 -> look(minecraft, COPPER_WALL_X + 1.5, Y + 0.6, WALL_Z + 2.4, 140, 12);
                case 720 -> shot(minecraft, copper ? "9_copper_passage" : "9_no_copper_pipes");
                case 730 -> look(minecraft, TUBE_WALL_X + 1.5, Y + 0.6, WALL_Z + 2.4, 140, 12);
                case 790 -> shot(minecraft, "10_tube_passage");
                case 800 -> look(minecraft, 12.5, Y + 1.2, WALL_Z - 4.5, 0, 8);
                case 860 -> shot(minecraft, "11_wall_passages_back");
                // into the tube, at the opening in the facade
                case 870 -> look(minecraft, TUBE_WALL_X + 1.3, Y + 0.28, WALL_Z + 2.2, 146, 15);
                case 930 -> shot(minecraft, "12_tube_opening");
                case 940 -> look(minecraft, 5.2, Y + 2.4, OTHER_Z + 4.6, 168, 28);
                case 1000 -> shot(minecraft, "13_other_pipes_1");
                case 1010 -> look(minecraft, 13.2, Y + 2.4, OTHER_Z + 4.6, 168, 28);
                case 1070 -> shot(minecraft, "14_other_pipes_2");
                case 1080 -> look(minecraft, 1.8, Y + 2.4, OTHER_Z - 4.6, 12, 28);
                case 1140 -> shot(minecraft, "15_other_pipes_1_back");
                case 1150 -> look(minecraft, 9.8, Y + 2.4, OTHER_Z - 4.6, 12, 28);
                case 1210 -> shot(minecraft, "16_other_pipes_2_back");
                case 1230 -> minecraft.stop();
                default -> {
                }
            }
        }

        private static void createWorld(Minecraft minecraft) {
            try {
                if (minecraft.getLevelSource().levelExists(WORLD)) {
                    try (var access = minecraft.getLevelSource().createAccess(WORLD)) {
                        access.deleteLevel();
                    }
                }
            } catch (Exception e) {
                LOGGER.error("Could not delete the old showcase world", e);
            }
            LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT);
            minecraft.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(1L, false, false),
                    registries -> registries.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions());
        }

        private static void look(Minecraft minecraft, double x, double y, double z, float yaw, float pitch) {
            minecraft.options.hideGui = true;
            minecraft.player.getAbilities().flying = true;
            minecraft.player.connection.sendCommand("tp @s " + x + " " + y + " " + z + " " + yaw + " " + pitch);
        }

        private static void shot(Minecraft minecraft, String name) {
            Screenshot.grab(minecraft.gameDirectory, name + ".png", minecraft.getMainRenderTarget(), message -> LOGGER.info("Screenshot {}", name));
        }
    }
}
