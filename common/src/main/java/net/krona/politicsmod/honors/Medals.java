package net.krona.politicsmod.honors;

import net.krona.politicsmod.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.item.component.ItemLore;

import it.unimi.dsi.fastutil.ints.IntList;

import java.util.ArrayList;
import java.util.List;

/**
 * Medal items and the anniversary fireworks. The one place that writes item data, which 1.21 keeps in data
 * components and 1.20 in NBT: the 1.20.1 branch has its own version of this class.
 */
public final class Medals {

    public static final int DEFAULT_COLOR = 0xC8102E;

    private Medals() {
    }

    private static Component plain(Component c, ChatFormatting color) {
        return c.copy().withStyle(s -> s.withItalic(false).withColor(color));
    }

    /** The medal of an order, with the name of the order, who got it from which country, and why. */
    public static ItemStack award(CountryHonors.Order order, String country, String recipient, String reason) {
        ItemStack stack = new ItemStack(ModItems.MEDAL.get());
        stack.set(DataComponents.ITEM_NAME, Component.literal(order.name()));
        stack.set(DataComponents.DYED_COLOR, new DyedItemColor(order.color(), false));
        List<Component> lore = new ArrayList<>();
        lore.add(plain(Component.translatable("item.politicsmod.medal.awarded", recipient, country), ChatFormatting.GRAY));
        if (!reason.isEmpty()) lore.add(plain(Component.literal("“" + reason + "”"), ChatFormatting.GOLD));
        stack.set(DataComponents.LORE, new ItemLore(lore));
        return stack;
    }

    /** The anniversary medal, with the player's name and which birthday of the mod it marks. */
    public static ItemStack anniversary(String player, int year) {
        ItemStack stack = new ItemStack(ModItems.ANNIVERSARY_MEDAL.get());
        stack.set(DataComponents.LORE, new ItemLore(List.of(
                plain(Component.translatable("item.politicsmod.anniversary_medal.year", year), ChatFormatting.GOLD),
                plain(Component.translatable("item.politicsmod.medal.given", player), ChatFormatting.GRAY))));
        return stack;
    }

    public static int color(ItemStack stack) {
        DyedItemColor c = stack.get(DataComponents.DYED_COLOR);
        return c == null ? DEFAULT_COLOR : c.rgb();
    }

    /** A few rockets above the player, in festive colours. */
    public static void celebrate(ServerPlayer player) {
        int[][] colors = {{0xE0B040, 0xFFFFFF}, {0xC8102E, 0xE0B040}, {0x1F5AA6, 0x5BD16B}};
        for (int i = 0; i < colors.length; i++) {
            ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
            FireworkExplosion boom = new FireworkExplosion(i == 1 ? FireworkExplosion.Shape.STAR : FireworkExplosion.Shape.LARGE_BALL,
                    IntList.of(colors[i]), IntList.of(0xFFFFFF), true, true);
            rocket.set(DataComponents.FIREWORKS, new Fireworks(1 + i % 2, List.of(boom)));
            double dx = (i - 1) * 2.5;
            player.level().addFreshEntity(new FireworkRocketEntity(player.level(), player.getX() + dx, player.getY() + 1,
                    player.getZ() + (i == 1 ? 2 : -1), rocket));
        }
    }
}
