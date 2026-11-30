// SPDX-License-Identifier: GPL-2.0-or-later

package com.pipefacades.facade;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

/**
 * The facades on the six sides of one block. Immutable.
 */
public final class FacadeData {
    public static final FacadeData EMPTY = new FacadeData(new BlockState[6]);
    private static final Direction[] DIRECTIONS = Direction.values();

    private final BlockState[] sides;
    private final int mask;

    private FacadeData(BlockState[] sides) {
        this.sides = sides;
        int mask = 0;
        for (int i = 0; i < sides.length; i++) {
            if (sides[i] != null) mask |= 1 << i;
        }
        this.mask = mask;
    }

    /**
     * The block a side looks like, or null if that side is bare.
     */
    @Nullable
    public BlockState get(Direction side) {
        return this.sides[side.get3DDataValue()];
    }

    public boolean has(Direction side) {
        return (this.mask & (1 << side.get3DDataValue())) != 0;
    }

    /**
     * One bit per covered side, indexed by {@link Direction#get3DDataValue()}.
     */
    public int mask() {
        return this.mask;
    }

    public boolean isEmpty() {
        return this.mask == 0;
    }

    public boolean coversAllSides() {
        return this.mask == 63;
    }

    public FacadeData with(Direction side, @Nullable BlockState state) {
        if (this.sides[side.get3DDataValue()] == state) return this;
        BlockState[] copy = this.sides.clone();
        copy[side.get3DDataValue()] = state;
        FacadeData result = new FacadeData(copy);
        return result.isEmpty() ? EMPTY : result;
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeByte(this.mask);
        for (BlockState state : this.sides) {
            if (state != null) buf.writeVarInt(Block.getId(state));
        }
    }

    public static FacadeData read(FriendlyByteBuf buf) {
        int mask = buf.readByte() & 63;
        if (mask == 0) return EMPTY;
        BlockState[] sides = new BlockState[6];
        for (int i = 0; i < 6; i++) {
            if ((mask & (1 << i)) != 0) {
                BlockState state = Block.stateById(buf.readVarInt());
                sides[i] = state.isAir() ? null : state;
            }
        }
        FacadeData result = new FacadeData(sides);
        return result.isEmpty() ? EMPTY : result;
    }

    public ListTag save() {
        ListTag list = new ListTag();
        for (Direction side : DIRECTIONS) {
            BlockState state = this.get(side);
            if (state != null) {
                CompoundTag tag = new CompoundTag();
                tag.putByte("Side", (byte) side.get3DDataValue());
                tag.put("State", NbtUtils.writeBlockState(state));
                list.add(tag);
            }
        }
        return list;
    }

    public static FacadeData load(ListTag list) {
        BlockState[] sides = new BlockState[6];
        for (int i = 0; i < list.size(); i++) {
            CompoundTag tag = list.getCompound(i);
            int side = tag.getByte("Side");
            if (side < 0 || side >= 6 || !tag.contains("State", Tag.TAG_COMPOUND)) continue;
            // a block of a mod that has been removed reads back as air: that facade is gone
            BlockState state = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), tag.getCompound("State"));
            if (!state.isAir()) sides[side] = state;
        }
        FacadeData result = new FacadeData(sides);
        return result.isEmpty() ? EMPTY : result;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof FacadeData data && Arrays.equals(this.sides, data.sides);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(this.sides);
    }
}
