// SPDX-License-Identifier: GPL-2.0-or-later

package com.pipefacades.facade;

import com.pipefacades.PipeFacades;
import com.pipefacades.api.FacadeCompat;
import com.pipefacades.duck.FacadableState;
import com.pipefacades.duck.FacadeStoreHolder;
import com.pipefacades.item.FacadeItem;
import com.pipefacades.network.FacadeUpdatePacket;
import com.pipefacades.network.Network;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/**
 * Everything facades do, on both sides.
 */
public final class Facades {
    /**
     * Blocks that facades can be attached to: pipes, tubes, cables.
     */
    public static final TagKey<Block> FACADABLE = TagKey.create(Registries.BLOCK, new ResourceLocation(PipeFacades.MODID, "facadable"));
    /**
     * Blocks that no facade may look like, although they are plain full blocks.
     */
    public static final TagKey<Block> NOT_A_FACADE = TagKey.create(Registries.BLOCK, new ResourceLocation(PipeFacades.MODID, "not_a_facade"));

    private static final Direction[] DIRECTIONS = Direction.values();
    private static final List<Predicate<BlockState>> FACADABLE_PREDICATES = new CopyOnWriteArrayList<>();
    private static final Map<Block, FacadeCompat> COMPATS = new IdentityHashMap<>();

    private Facades() {
    }

    // ---- what takes facades, and what a facade can look like

    public static void addFacadablePredicate(Predicate<BlockState> predicate) {
        FACADABLE_PREDICATES.add(predicate);
    }

    public static synchronized void setCompat(Block block, FacadeCompat compat) {
        COMPATS.put(block, compat);
    }

    public static synchronized FacadeCompat compat(BlockState state) {
        return COMPATS.getOrDefault(state.getBlock(), FacadeCompat.DEFAULT);
    }

    public static boolean isFacadable(BlockState state) {
        return ((FacadableState) state).pipefacades$isFacadable();
    }

    /**
     * Works out again which block states take facades. Tags only exist once a world is loaded, and change on reload.
     *
     * @return whether anything changed
     */
    public static boolean refreshFacadableStates() {
        boolean changed = false;
        for (BlockState state : Block.BLOCK_STATE_REGISTRY) {
            boolean facadable = state.is(FACADABLE);
            if (!facadable) {
                for (Predicate<BlockState> predicate : FACADABLE_PREDICATES) {
                    if (predicate.test(state)) {
                        facadable = true;
                        break;
                    }
                }
            }
            FacadableState flagged = (FacadableState) state;
            if (flagged.pipefacades$isFacadable() != facadable) {
                flagged.pipefacades$setFacadable(facadable);
                changed = true;
            }
        }
        Passages.clear();
        return changed;
    }

    /**
     * A facade can look like any plain full block: a cube with an ordinary model and nothing ticking inside.
     */
    public static boolean canBeFacade(BlockState state) {
        if (state.isAir() || state.getRenderShape() != RenderShape.MODEL || state.hasBlockEntity()) return false;
        if (isFacadable(state) || state.is(NOT_A_FACADE)) return false;
        try {
            return state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        } catch (RuntimeException e) {
            // blocks that need a real world to tell their shape are not plain enough
            return false;
        }
    }

    // ---- looking facades up

    @Nullable
    public static FacadeStore storeIfPresent(@Nullable BlockGetter level) {
        return level instanceof FacadeStoreHolder holder ? holder.pipefacades$getStore() : null;
    }

    /**
     * The facades of a level; created or loaded on first use.
     */
    public static FacadeStore store(Level level) {
        FacadeStoreHolder holder = (FacadeStoreHolder) level;
        FacadeStore store = holder.pipefacades$getStore();
        if (store == null) {
            store = level instanceof ServerLevel serverLevel ? ServerFacadeStore.load(serverLevel) : new FacadeStore();
            holder.pipefacades$setStore(store);
        }
        return store;
    }

    @Nullable
    public static FacadeData get(@Nullable BlockGetter level, BlockPos pos) {
        FacadeStore store = storeIfPresent(level);
        return store == null || store.isEmpty() ? null : store.get(pos.asLong());
    }

    @Nullable
    public static BlockState get(Level level, BlockPos pos, Direction side) {
        FacadeData data = get(level, pos);
        return data == null ? null : data.get(side);
    }

    /**
     * Called for every shape lookup of a facadable block state.
     *
     * @return the shape with facade plates, or null to keep the shape as it is
     */
    @Nullable
    public static VoxelShape shapeWithFacades(BlockGetter level, BlockPos pos, VoxelShape shape) {
        if (!(level instanceof FacadeStoreHolder holder)) return null;
        FacadeStore store = holder.pipefacades$getStore();
        if (store == null || store.isEmpty()) return null;
        FacadeData data = store.get(pos.asLong());
        return data == null ? null : FacadeShapes.combine(shape, data.mask());
    }

    // ---- changing facades (server)

    /**
     * Sets or removes the facade on one side and tells the clients.
     *
     * @return whether anything changed
     */
    public static boolean set(ServerLevel level, BlockPos pos, Direction side, @Nullable BlockState facade) {
        FacadeStore store = store(level);
        FacadeData before = store.get(pos.asLong());
        if (before == null) before = FacadeData.EMPTY;
        FacadeData after = before.with(side, facade);
        if (after == before) return false;
        update(level, store, pos.immutable(), after);
        return true;
    }

    private static void update(ServerLevel level, FacadeStore store, BlockPos pos, FacadeData data) {
        store.put(pos.asLong(), data);
        Network.sendToTracking(level, pos, new FacadeUpdatePacket(pos, data));
    }

    /**
     * Takes the facade off one side and drops it as an item, unless the player is in creative mode.
     */
    public static boolean remove(ServerLevel level, BlockPos pos, Direction side, @Nullable Player player) {
        BlockState facade = get(level, pos, side);
        if (facade == null || !set(level, pos, side, null)) return false;
        level.playSound(null, pos, facade.getSoundType(level, pos, null).getBreakSound(), net.minecraft.sounds.SoundSource.BLOCKS, 0.8F, 1.0F);
        if (player == null || !player.getAbilities().instabuild) {
            Block.popResourceFromFace(level, pos, side, FacadeItem.of(facade.getBlock(), 1));
        }
        return true;
    }

    /**
     * Called after a block changed where there were facades: they come off if the new block cannot carry them.
     */
    public static void onBlockChanged(Level level, BlockPos pos, BlockState newState) {
        if (!(level instanceof ServerLevel serverLevel) || isFacadable(newState)) return;
        FacadeStore store = store(level);
        FacadeData data = store.get(pos.asLong());
        if (data == null) return;
        BlockPos immutable = pos.immutable();
        store.put(immutable.asLong(), null);
        Network.sendToTracking(serverLevel, immutable, new FacadeUpdatePacket(immutable, FacadeData.EMPTY));
        for (Direction side : DIRECTIONS) {
            BlockState facade = data.get(side);
            if (facade != null) Block.popResource(serverLevel, immutable, FacadeItem.of(facade.getBlock(), 1));
        }
    }

    // ---- aiming

    /**
     * Which facade plate of the block the player is looking at, or null if the player looks at the pipe itself or past it.
     */
    @Nullable
    public static Direction pickPlate(Player player, BlockPos pos, FacadeData data) {
        Level level = player.level();
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(player.getBlockReach() + 1.0D));
        BlockHitResult plateHit = FacadeShapes.plates(data.mask()).clip(eye, end, pos);
        if (plateHit == null) return null;
        // the pipe's own shape, without our plates
        BlockState state = level.getBlockState(pos);
        VoxelShape own = state.getBlock().getShape(state, level, pos, CollisionContext.of(player));
        BlockHitResult ownHit = own.clip(eye, end, pos);
        double plateDistance = plateHit.getLocation().distanceToSqr(eye);
        if (ownHit != null && ownHit.getLocation().distanceToSqr(eye) < plateDistance - 1.0E-6D) return null;
        Vec3 hit = plateHit.getLocation();
        return FacadeShapes.plateAt(data.mask(), hit.x - pos.getX(), hit.y - pos.getY(), hit.z - pos.getZ());
    }

    public static ItemStack itemFor(BlockState facade) {
        return FacadeItem.of(facade.getBlock(), 1);
    }
}
