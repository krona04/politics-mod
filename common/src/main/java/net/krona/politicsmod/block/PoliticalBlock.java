package net.krona.politicsmod.block;

import net.krona.politicsmod.PoliticsManager;
import net.krona.politicsmod.ideology.Ideologies;
import net.krona.politicsmod.politics.Country;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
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
 * A block of 0.5.2 that works in a city of the placer's country: party headquarters, printing press, tribune, monument.
 * It is registered in Country.politicalBlocks; ideology/PoliticalBlocks applies its effect every economy cycle.
 */
public abstract class PoliticalBlock extends Block {

    private final VoxelShape shape;

    protected PoliticalBlock(Properties properties, VoxelShape shape) {
        super(properties);
        this.shape = shape;
    }

    /** "press", "tribune", "monument", "hq". */
    protected abstract String kind();

    /**
     * What is stored for this block, or null to refuse with a message already sent: checks of the block itself
     * (party membership, one per city). The country and city are already checked.
     */
    @Nullable
    protected String accept(PoliticsManager mgr, ServerPlayer player, Country country, String city, BlockPos pos) {
        return kind();
    }

    /** Right click on the server. */
    protected abstract void use(PoliticsManager mgr, ServerPlayer player, Country country, String city, String stored, BlockPos pos);

    protected static void tell(ServerPlayer player, Component text) {
        player.sendSystemMessage(text);
    }

    protected static Component error(String key, Object... args) {
        return Component.translatable(key, args).withStyle(ChatFormatting.RED);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shape;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide() || !(placer instanceof ServerPlayer player)) return;
        PoliticsManager mgr = PoliticsManager.at(level);
        if (mgr == null) return;
        ChunkPos chunk = new ChunkPos(pos);
        String countryName = mgr.getCountryNameAt(chunk);
        String city = mgr.getCityAt(chunk);
        String own = mgr.getPlayerCountry(player.getUUID());
        Country country = countryName == null ? null : mgr.getCountry(countryName);
        Component problem = null;
        if (country == null || !countryName.equals(own)) problem = error("message.politicsmod.political_block.own_land");
        else if (city == null) problem = error("message.politicsmod.political_block.in_city");
        else if (!Ideologies.enabled()) problem = error("message.politicsmod.ideology.disabled");
        String stored = problem == null ? accept(mgr, player, country, city, pos) : null;
        if (stored == null) {
            if (problem != null) player.displayClientMessage(problem, true);
            level.destroyBlock(pos, !player.isCreative());
            return;
        }
        country.politicalBlocks.put(pos.asLong(), stored);
        mgr.setDirty();
        tell(player, Component.translatable("message.politicsmod." + kind() + ".placed", city).withStyle(ChatFormatting.GREEN));
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!level.isClientSide() && !state.is(newState.getBlock())) {
            PoliticsManager mgr = PoliticsManager.at(level);
            if (mgr != null) {
                for (Country c : mgr.getCountries().values()) {
                    if (c.politicalBlocks.remove(pos.asLong()) != null) mgr.setDirty();
                }
            }
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, net.minecraft.world.entity.player.Player player,
                                               BlockHitResult hit) {
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp)) return InteractionResult.PASS;
        PoliticsManager mgr = PoliticsManager.at(level);
        if (mgr == null) return InteractionResult.PASS;
        ChunkPos chunk = new ChunkPos(pos);
        String countryName = mgr.getCountryNameAt(chunk);
        Country country = countryName == null ? null : mgr.getCountry(countryName);
        String stored = country == null ? null : country.politicalBlocks.get(pos.asLong());
        if (stored == null) {
            tell(sp, error("message.politicsmod.political_block.inactive"));
            return InteractionResult.CONSUME;
        }
        use(mgr, sp, country, mgr.getCityAt(chunk), stored, pos);
        return InteractionResult.CONSUME;
    }
}
