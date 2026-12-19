package net.krona.politicsmod.expo;

import net.krona.politicsmod.PoliticsManager;
import net.krona.politicsmod.config.PoliticsConfig;
import net.krona.politicsmod.politics.Country;
import net.krona.politicsmod.politics.NewsEntry;
import net.krona.politicsmod.politics.Notify;
import net.krona.politicsmod.realm.ModifierType;
import net.krona.politicsmod.realm.Realm;
import net.krona.politicsmod.realm.TimedModifier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The World Expo (0.5.3). Every few hours of server time it opens for a while: countries show exhibits in their
 * pavilions (each kind of item once, rarer ones score more), players vote for other countries, and the best country
 * gets prestige and a bonus to embassy income; it hosts the next expo.
 */
public final class ExpoService {

    public static final int MAX_EXHIBITS = 27;
    /** Cycles the winner's embassy bonus lasts. */
    public static final int LAURELS_CYCLES = 40;

    /** Extra points of items worth showing off; everything else counts by its rarity. */
    private static final Map<String, Integer> VALUE = new HashMap<>();

    static {
        String[][] table = {
                {"diamond", "4"}, {"emerald", "3"}, {"gold_ingot", "2"}, {"amethyst_shard", "2"}, {"lapis_lazuli", "1"},
                {"netherite_ingot", "10"}, {"netherite_scrap", "6"}, {"ancient_debris", "6"}, {"nether_star", "15"},
                {"dragon_egg", "20"}, {"elytra", "10"}, {"totem_of_undying", "8"}, {"heart_of_the_sea", "6"},
                {"nautilus_shell", "2"}, {"trident", "6"}, {"echo_shard", "4"}, {"shulker_shell", "4"},
                {"diamond_block", "8"}, {"emerald_block", "6"}, {"gold_block", "4"}, {"beacon", "12"},
                {"conduit", "10"}, {"sculk_catalyst", "4"}, {"recovery_compass", "6"}, {"wither_skeleton_skull", "6"},
                {"golden_apple", "3"}, {"enchanted_golden_apple", "8"}, {"spyglass", "2"}, {"clock", "2"}, {"compass", "1"},
                {"sniffer_egg", "6"}, {"turtle_egg", "3"}, {"music_disc_pigstep", "6"}, {"music_disc_otherside", "6"}};
        for (String[] e : table) VALUE.put("minecraft:" + e[0], Integer.parseInt(e[1]));
    }

    private ExpoService() {
    }

    public static boolean enabled() {
        return PoliticsConfig.get().expoEnabled;
    }

    /** Points of one exhibit: 1 for showing anything, more for rarity and for valuable items. */
    public static int value(ItemStack stack) {
        int points = 1 + switch (stack.getRarity()) {
            case UNCOMMON -> 2;
            case RARE -> 4;
            case EPIC -> 7;
            default -> 0;
        };
        points += VALUE.getOrDefault(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), 0);
        if (stack.isEnchanted()) points += 2;
        return points;
    }

    public static Map<String, Integer> scores(Expo x) {
        Map<String, Integer> score = new LinkedHashMap<>();
        for (Map.Entry<String, Map<String, Integer>> e : x.exhibits.entrySet()) {
            int sum = 0;
            for (int v : e.getValue().values()) sum += v;
            score.merge(e.getKey(), sum, Integer::sum);
        }
        int vote = PoliticsConfig.get().expoVotePoints;
        for (String c : x.votes.values()) score.merge(c, vote, Integer::sum);
        return score;
    }

    private static List<Map.Entry<String, Integer>> standings(PoliticsManager mgr, Expo x) {
        List<Map.Entry<String, Integer>> list = new ArrayList<>();
        for (Map.Entry<String, Integer> e : scores(x).entrySet()) {
            if (mgr.getCountry(e.getKey()) != null && e.getValue() > 0) list.add(e);
        }
        list.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        return list;
    }

    // ── The cycle ────────────────────────────────────────────────────────

    public static void cycle(PoliticsManager mgr) {
        if (!enabled()) return;
        Expo x = mgr.expo();
        long now = mgr.getCycleCount();
        PoliticsConfig cfg = PoliticsConfig.get();
        if (x.nextCycle == 0 && !x.open) {
            // The first expo of a world opens soon, so players meet it
            x.nextCycle = now + Math.max(1, cfg.expoIntervalCycles / 8);
            mgr.setDirty();
        }
        if (!x.open && now >= x.nextCycle) {
            if (mgr.getCountries().size() < 2) {
                x.nextCycle = now + 20;
            } else {
                open(mgr, x, now);
            }
            mgr.setDirty();
        } else if (x.open && now >= x.endCycle) {
            close(mgr, x, now);
            mgr.setDirty();
        }
    }

    private static void open(PoliticsManager mgr, Expo x, long now) {
        x.open = true;
        x.endCycle = now + Math.max(1, PoliticsConfig.get().expoDurationCycles);
        x.exhibits.clear();
        x.votes.clear();
        x.host = mgr.getCountry(x.lastWinner) != null ? x.lastWinner : "";
        mgr.postNews(x.host.isEmpty() ? "news.politicsmod.expo_open" : "news.politicsmod.expo_open_host", List.of(), x.host);
        Notify.everyone(Component.translatable(x.host.isEmpty() ? "message.politicsmod.expo.open" : "message.politicsmod.expo.open_host",
                Component.literal(x.host).withStyle(ChatFormatting.WHITE), minutes(x.endCycle - now)).withStyle(ChatFormatting.GOLD)
                .append(" ").append(link()));
    }

    private static void close(PoliticsManager mgr, Expo x, long now) {
        x.open = false;
        x.nextCycle = now + Math.max(1, PoliticsConfig.get().expoIntervalCycles);
        List<Map.Entry<String, Integer>> top = standings(mgr, x);
        if (top.isEmpty()) {
            mgr.postNews("news.politicsmod.expo_empty", List.of());
            Notify.everyone(Component.translatable("message.politicsmod.expo.empty").withStyle(ChatFormatting.GRAY));
            return;
        }
        int[] prestige = {PoliticsConfig.get().expoWinnerPrestige, PoliticsConfig.get().expoWinnerPrestige / 2,
                PoliticsConfig.get().expoWinnerPrestige / 5};
        for (int i = 0; i < Math.min(3, top.size()); i++) {
            Country c = mgr.getCountry(top.get(i).getKey());
            if (c != null && prestige[i] > 0) Realm.addPrestige(c, prestige[i]);
        }
        Country winner = mgr.getCountry(top.get(0).getKey());
        x.lastWinner = winner.getName();
        long expires = System.currentTimeMillis() + LAURELS_CYCLES * (long) PoliticsConfig.get().economyCycleTicks * 50L;
        winner.modifiers.add(new TimedModifier("expo-" + now, NewsEntry.TRANSLATE_PREFIX + "expo.politicsmod.laurels",
                ModifierType.EMBASSY_INCOME, 10, expires));
        mgr.postNews("news.politicsmod.expo_won", List.of(winner.getName()), winner.getName(), String.valueOf(top.get(0).getValue()));
        MutableComponent msg = Component.translatable("message.politicsmod.expo.won",
                Component.literal(winner.getName()).withStyle(ChatFormatting.WHITE), top.get(0).getValue()).withStyle(ChatFormatting.GOLD);
        for (int i = 1; i < Math.min(3, top.size()); i++) {
            msg.append(Component.literal("  " + (i + 1) + ". " + top.get(i).getKey() + " (" + top.get(i).getValue() + ")")
                    .withStyle(ChatFormatting.GRAY));
        }
        Notify.everyone(msg);
    }

    /** Operators: open the expo now (for a server event) or close it now with the results so far. */
    public static int force(PoliticsManager mgr, ServerPlayer p, boolean start) {
        Expo x = mgr.expo();
        long now = mgr.getCycleCount();
        if (start == x.open) {
            p.sendSystemMessage(Component.translatable(start ? "message.politicsmod.expo.already_open" : "message.politicsmod.expo.closed")
                    .withStyle(ChatFormatting.YELLOW));
            return 0;
        }
        if (start) open(mgr, x, now);
        else close(mgr, x, now);
        mgr.setDirty();
        return 1;
    }

    private static int minutes(long cycles) {
        return (int) Math.max(1, Math.round(cycles * PoliticsConfig.get().economyCycleTicks / 1200.0));
    }

    private static Component link() {
        return Component.translatable("message.politicsmod.expo.link").withStyle(s -> s.withColor(ChatFormatting.AQUA)
                .withUnderlined(true).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/politicsmod expo")));
    }

    // ── Players ──────────────────────────────────────────────────────────

    /** An item held up to a pavilion becomes an exhibit of the player's country (one of each kind). */
    public static boolean exhibit(PoliticsManager mgr, ServerPlayer p, ItemStack stack) {
        Expo x = mgr.expo();
        if (!enabled()) return false;
        if (!x.open) {
            status(mgr, p);
            return false;
        }
        String country = mgr.getPlayerCountry(p.getUUID());
        if (country == null) {
            p.sendSystemMessage(Component.translatable("message.politicsmod.no_state").withStyle(ChatFormatting.RED));
            return false;
        }
        Map<String, Integer> mine = x.exhibits.computeIfAbsent(country, k -> new LinkedHashMap<>());
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        if (mine.containsKey(id)) {
            p.displayClientMessage(Component.translatable("message.politicsmod.expo.already", stack.getHoverName())
                    .withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        if (mine.size() >= MAX_EXHIBITS) {
            p.displayClientMessage(Component.translatable("message.politicsmod.expo.full", MAX_EXHIBITS).withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        int points = value(stack);
        mine.put(id, points);
        mgr.setDirty();
        p.displayClientMessage(Component.translatable("message.politicsmod.expo.exhibited", stack.getHoverName(), points,
                scores(x).getOrDefault(country, 0)).withStyle(ChatFormatting.GREEN), true);
        return true;
    }

    public static int vote(PoliticsManager mgr, ServerPlayer p, String country) {
        Expo x = mgr.expo();
        if (!enabled() || !x.open) {
            p.sendSystemMessage(Component.translatable("message.politicsmod.expo.closed").withStyle(ChatFormatting.RED));
            return 0;
        }
        Country c = mgr.getCountry(country);
        if (c == null || !x.exhibits.containsKey(c.getName())) {
            p.sendSystemMessage(Component.translatable("message.politicsmod.expo.no_entry", country).withStyle(ChatFormatting.RED));
            return 0;
        }
        if (c.getName().equals(mgr.getPlayerCountry(p.getUUID()))) {
            p.sendSystemMessage(Component.translatable("message.politicsmod.expo.own").withStyle(ChatFormatting.RED));
            return 0;
        }
        x.votes.put(p.getUUID(), c.getName());
        mgr.setDirty();
        p.sendSystemMessage(Component.translatable("message.politicsmod.expo.voted", c.getName()).withStyle(ChatFormatting.GREEN));
        return 1;
    }

    public static void status(PoliticsManager mgr, ServerPlayer p) {
        Expo x = mgr.expo();
        long now = mgr.getCycleCount();
        if (!enabled()) {
            p.sendSystemMessage(Component.translatable("message.politicsmod.expo.disabled").withStyle(ChatFormatting.GRAY));
            return;
        }
        if (!x.open) {
            p.sendSystemMessage(Component.translatable("message.politicsmod.expo.next", minutes(Math.max(1, x.nextCycle - now)))
                    .withStyle(ChatFormatting.GOLD));
            if (!x.lastWinner.isEmpty()) {
                p.sendSystemMessage(Component.translatable("message.politicsmod.expo.last", x.lastWinner).withStyle(ChatFormatting.GRAY));
            }
            return;
        }
        p.sendSystemMessage(Component.translatable("message.politicsmod.expo.status", minutes(x.endCycle - now))
                .withStyle(ChatFormatting.GOLD));
        String own = mgr.getPlayerCountry(p.getUUID());
        String voted = x.votes.get(p.getUUID());
        int place = 1;
        for (Map.Entry<String, Integer> e : standings(mgr, x)) {
            Map<String, Integer> items = x.exhibits.getOrDefault(e.getKey(), Map.of());
            MutableComponent line = Component.literal(place++ + ". ").withStyle(ChatFormatting.GRAY)
                    .append(Component.literal(e.getKey()).withStyle(e.getKey().equals(own) ? ChatFormatting.GREEN : ChatFormatting.WHITE))
                    .append(Component.literal("  " + e.getValue()).withStyle(ChatFormatting.GOLD))
                    .append(Component.translatable("message.politicsmod.expo.exhibits", items.size()).withStyle(ChatFormatting.GRAY));
            List<Component> names = new ArrayList<>();
            for (String id : items.keySet()) {
                names.add(Component.translatable(BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.tryParse(id))
                        .getDescriptionId()));
            }
            if (!names.isEmpty()) {
                MutableComponent tip = Component.empty();
                for (int i = 0; i < names.size(); i++) tip.append(i == 0 ? Component.empty() : Component.literal("\n")).append(names.get(i));
                line.withStyle(s -> s.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, tip)));
            }
            if (!e.getKey().equals(own)) {
                boolean mineVote = e.getKey().equals(voted);
                line.append(" ").append(Component.translatable(mineVote ? "message.politicsmod.expo.your_vote" : "message.politicsmod.expo.vote")
                        .withStyle(s -> mineVote ? s.withColor(ChatFormatting.GREEN) : s.withColor(ChatFormatting.AQUA).withUnderlined(true)
                                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/politicsmod expo vote " + e.getKey()))));
            }
            p.sendSystemMessage(line);
        }
        if (place == 1) p.sendSystemMessage(Component.translatable("message.politicsmod.expo.no_entries").withStyle(ChatFormatting.GRAY));
        p.sendSystemMessage(Component.translatable("message.politicsmod.expo.how").withStyle(ChatFormatting.GRAY));
    }

    /** Players who voted for countries (used to drop votes of players who leave). */
    public static void forget(PoliticsManager mgr, UUID player) {
        mgr.expo().votes.remove(player);
    }
}
