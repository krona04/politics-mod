package net.krona.politicsmod.block;

import net.krona.politicsmod.PoliticsManager;
import net.krona.politicsmod.expo.ExpoService;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * The country's pavilion at the World Expo (0.5.3): hold an item to it to exhibit it, or click with an empty hand
 * for the expo's standings. Stands on the land of the placer's country.
 */
public class ExpoPavilionBlock extends Block {
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 12, 16);

    public ExpoPavilionBlock(Properties p) {
        super(p);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide() || !(placer instanceof ServerPlayer player)) return;
        PoliticsManager mgr = PoliticsManager.at(level);
        if (mgr == null) return;
        String own = mgr.getPlayerCountry(player.getUUID());
        if (own == null || !own.equals(mgr.getCountryNameAt(new ChunkPos(pos)))) {
            player.displayClientMessage(Component.translatable("message.politicsmod.political_block.own_land")
                    .withStyle(ChatFormatting.RED), true);
            level.destroyBlock(pos, !player.isCreative());
            return;
        }
        player.sendSystemMessage(Component.translatable("message.politicsmod.expo.placed").withStyle(ChatFormatting.GREEN));
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        if (stack.isEmpty()) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level.isClientSide()) return ItemInteractionResult.SUCCESS;
        PoliticsManager mgr = PoliticsManager.at(level);
        if (mgr == null || !(player instanceof ServerPlayer sp)) return ItemInteractionResult.CONSUME;
        if (ExpoService.exhibit(mgr, sp, stack) && !player.isCreative()) stack.shrink(1);
        return ItemInteractionResult.CONSUME;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        PoliticsManager mgr = PoliticsManager.at(level);
        if (mgr != null && player instanceof ServerPlayer sp) ExpoService.status(mgr, sp);
        return InteractionResult.CONSUME;
    }
}
