package net.krona.politicsmod.symbols;

import net.krona.politicsmod.PoliticsManager;
import net.krona.politicsmod.politics.Country;
import net.krona.politicsmod.politics.CountryRole;
import net.krona.politicsmod.politics.Notify;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/** The country's motto (0.5.3); the flag design itself is in {@link FlagDesign}. */
public final class Symbols {

    public static final int MAX_MOTTO = 64;

    private Symbols() {
    }

    public static int setMotto(PoliticsManager mgr, ServerPlayer p, String text) {
        String name = mgr.getPlayerCountry(p.getUUID());
        Country c = name == null ? null : mgr.getCountry(name);
        if (c == null) {
            p.sendSystemMessage(Component.translatable("message.politicsmod.no_state").withStyle(ChatFormatting.RED));
            return 0;
        }
        if (c.getRole(p.getUUID()) != CountryRole.LEADER) {
            p.sendSystemMessage(Component.translatable("message.politicsmod.motto.leader_only").withStyle(ChatFormatting.RED));
            return 0;
        }
        text = text.trim().replaceAll("\\s+", " ");
        if (text.length() > MAX_MOTTO) {
            p.sendSystemMessage(Component.translatable("message.politicsmod.motto.too_long", MAX_MOTTO).withStyle(ChatFormatting.RED));
            return 0;
        }
        c.motto = text;
        mgr.setDirty();
        if (text.isEmpty()) {
            Notify.members(c, Component.translatable("message.politicsmod.motto.cleared").withStyle(ChatFormatting.GRAY));
        } else {
            mgr.postNews("news.politicsmod.motto", List.of(c.getName()), c.getName(), text);
            Notify.members(c, Component.translatable("message.politicsmod.motto.set",
                    Component.literal("« " + text + " »").withStyle(ChatFormatting.ITALIC, ChatFormatting.WHITE)).withStyle(ChatFormatting.GOLD));
        }
        return 1;
    }

    public static void show(PoliticsManager mgr, ServerPlayer p) {
        String name = mgr.getPlayerCountry(p.getUUID());
        Country c = name == null ? null : mgr.getCountry(name);
        if (c == null) {
            p.sendSystemMessage(Component.translatable("message.politicsmod.no_state").withStyle(ChatFormatting.RED));
            return;
        }
        p.sendSystemMessage(c.motto.isEmpty() ? Component.translatable("message.politicsmod.motto.none").withStyle(ChatFormatting.GRAY)
                : Component.literal("« " + c.motto + " »").withStyle(ChatFormatting.ITALIC, ChatFormatting.GOLD));
    }
}
