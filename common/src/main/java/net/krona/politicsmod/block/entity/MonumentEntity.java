package net.krona.politicsmod.block.entity;

import net.krona.politicsmod.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** The monument remembers the colour of its country's ideology and sends it to clients, which tint the banner with it. */
public class MonumentEntity extends BlockEntity {

    /** Shown while the country has no ideology: pale stone. */
    public static final int NO_COLOR = 0xB8B2A6;

    private int color = NO_COLOR;

    public MonumentEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MONUMENT_BE.get(), pos, state);
    }

    public int color() {
        return color;
    }

    public void setColor(int next) {
        if (next == color) return;
        color = next;
        setChanged();
        if (level != null && !level.isClientSide()) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("color", color);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("color")) color = tag.getInt("color");
        // A new colour on the client: redraw the block
        if (level != null && level.isClientSide()) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 8);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.putInt("color", color);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
