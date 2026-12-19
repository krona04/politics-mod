package net.krona.politicsmod.honors;

import net.krona.politicsmod.PoliticsManager;
import net.krona.politicsmod.config.PoliticsConfig;
import net.krona.politicsmod.politics.Country;
import net.krona.politicsmod.politics.CountryRole;
import net.krona.politicsmod.politics.Notify;
import net.minecraft.ChatFormatting;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Orders and awards of countries, and the anniversary medal (0.5.3). */
public final class HonorsService {

    public static final int MAX_ORDERS = 6;
    public static final int MAX_NAME = 32, MAX_REASON = 100;
    /** The colours an order can have, named like the vanilla dyes (their names come from the game's translations). */
    public static final Map<String, Integer> COLORS = new LinkedHashMap<>();

    static {
        COLORS.put("red", 0xC8102E);
        COLORS.put("orange", 0xE07B1A);
        COLORS.put("yellow", 0xE0B040);
        COLORS.put("lime", 0x7BC23A);
        COLORS.put("green", 0x2E8B57);
        COLORS.put("cyan", 0x1E9AA6);
        COLORS.put("light_blue", 0x5AB0E8);
        COLORS.put("blue", 0x1F5AA6);
        COLORS.put("purple", 0x6A2C91);
        COLORS.put("magenta", 0xB43C9C);
        COLORS.put("pink", 0xE58BB0);
        COLORS.put("brown", 0x7A4B2A);
        COLORS.put("white", 0xEDEDED);
        COLORS.put("light_gray", 0x9AA0AA);
        COLORS.put("gray", 0x5A5F69);
        COLORS.put("black", 0x26282D);
    }

    /** The first release of PoliticsMod: 19 December 2025. */
    public static final LocalDate BIRTHDAY = LocalDate.of(2025, 12, 19);

    private HonorsService() {
    }

    private static void error(ServerPlayer p, String key, Object... args) {
        p.sendSystemMessage(Component.translatable(key, args).withStyle(ChatFormatting.RED));
    }

    /** The leader's country, or null after telling the player why not. */
    private static Country leaderCountry(PoliticsManager mgr, ServerPlayer p) {
        String name = mgr.getPlayerCountry(p.getUUID());
        Country c = name == null ? null : mgr.getCountry(name);
        if (c == null) {
            error(p, "message.politicsmod.no_state");
            return null;
        }
        if (c.getRole(p.getUUID()) != CountryRole.LEADER) {
            error(p, "message.politicsmod.order.leader_only");
            return null;
        }
        return c;
    }

    private static String slug(String name, Country c) {
        String s = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
        if (s.length() > 24) s = s.substring(0, 24);
        if (s.isEmpty() || c.honors.order(s) != null) {
            int n = 1;
            while (c.honors.order("order" + n) != null) n++;
            s = "order" + n;
        }
        return s;
    }

    public static int create(PoliticsManager mgr, ServerPlayer p, String color, String name) {
        Country c = leaderCountry(mgr, p);
        if (c == null) return 0;
        Integer rgb = COLORS.get(color.toLowerCase(Locale.ROOT));
        if (rgb == null) {
            error(p, "message.politicsmod.order.bad_color", String.join(", ", COLORS.keySet()));
            return 0;
        }
        name = name.trim();
        if (name.length() < 2 || name.length() > MAX_NAME) {
            error(p, "message.politicsmod.order.bad_name", MAX_NAME);
            return 0;
        }
        if (c.honors.orders.size() >= MAX_ORDERS) {
            error(p, "message.politicsmod.order.limit", MAX_ORDERS);
            return 0;
        }
        if (c.honors.order(name) != null) {
            error(p, "message.politicsmod.order.exists", name);
            return 0;
        }
        CountryHonors.Order order = new CountryHonors.Order(slug(name, c), name, rgb);
        c.honors.orders.add(order);
        mgr.setDirty();
        mgr.postNews("news.politicsmod.order_founded", List.of(c.getName()), c.getName(), name);
        Notify.members(c, Component.translatable("message.politicsmod.order.created", Component.literal(name)
                .withStyle(s -> s.withColor(rgb)), order.id()).withStyle(ChatFormatting.GOLD));
        return 1;
    }

    public static int award(PoliticsManager mgr, ServerPlayer p, ServerPlayer target, String orderId, String reason) {
        Country c = leaderCountry(mgr, p);
        if (c == null) return 0;
        CountryHonors.Order order = c.honors.order(orderId);
        if (order == null) {
            error(p, "message.politicsmod.order.unknown", orderId);
            return 0;
        }
        if (!c.getName().equals(mgr.getPlayerCountry(target.getUUID()))) {
            error(p, "message.politicsmod.order.not_citizen", target.getGameProfile().getName());
            return 0;
        }
        reason = reason.trim();
        if (reason.length() > MAX_REASON) reason = reason.substring(0, MAX_REASON);
        String who = target.getGameProfile().getName();
        c.honors.awards.add(new CountryHonors.Award(order.id(), target.getUUID(), who, reason, System.currentTimeMillis()));
        mgr.setDirty();
        ItemStack medal = Medals.award(order, c.getName(), who, reason);
        if (!target.getInventory().add(medal)) target.drop(medal, false);
        mgr.postNews("news.politicsmod.order_awarded", List.of(c.getName()), c.getName(), who, order.name());
        Notify.members(c, Component.translatable("message.politicsmod.order.awarded", Component.literal(who)
                .withStyle(ChatFormatting.WHITE), Component.literal(order.name()).withStyle(s -> s.withColor(order.color())),
                reason.isEmpty() ? "—" : reason).withStyle(ChatFormatting.GOLD));
        return 1;
    }

    public static int revoke(PoliticsManager mgr, ServerPlayer p, String playerName, String orderId) {
        Country c = leaderCountry(mgr, p);
        if (c == null) return 0;
        CountryHonors.Order order = c.honors.order(orderId);
        if (order == null) {
            error(p, "message.politicsmod.order.unknown", orderId);
            return 0;
        }
        boolean removed = c.honors.awards.removeIf(a -> a.order().equals(order.id()) && a.playerName().equalsIgnoreCase(playerName));
        if (!removed) {
            error(p, "message.politicsmod.order.no_award", playerName, order.name());
            return 0;
        }
        mgr.setDirty();
        Notify.members(c, Component.translatable("message.politicsmod.order.revoked", playerName, order.name())
                .withStyle(ChatFormatting.GRAY));
        return 1;
    }

    public static int disband(PoliticsManager mgr, ServerPlayer p, String orderId) {
        Country c = leaderCountry(mgr, p);
        if (c == null) return 0;
        CountryHonors.Order order = c.honors.order(orderId);
        if (order == null) {
            error(p, "message.politicsmod.order.unknown", orderId);
            return 0;
        }
        c.honors.orders.remove(order);
        c.honors.awards.removeIf(a -> a.order().equals(order.id()));
        mgr.setDirty();
        Notify.members(c, Component.translatable("message.politicsmod.order.disbanded", order.name()).withStyle(ChatFormatting.GRAY));
        return 1;
    }

    // ── The anniversary ──────────────────────────────────────────────────

    /** Which birthday of the mod is being celebrated today, or 0: from 19 December to 2 January. */
    public static int birthdayYear(LocalDate today) {
        int year = today.getMonthValue() == 12 ? today.getYear() : today.getYear() - 1;
        boolean window = (today.getMonthValue() == 12 && today.getDayOfMonth() >= 19)
                || (today.getMonthValue() == 1 && today.getDayOfMonth() <= 2);
        int age = year - BIRTHDAY.getYear();
        return window && age >= 1 ? age : 0;
    }

    /** On join during the birthday days: a medal once per player and year, and fireworks. */
    public static void onJoin(PoliticsManager mgr, ServerPlayer player) {
        if (!PoliticsConfig.get().anniversaryGifts) return;
        int age = birthdayYear(LocalDate.now());
        if (age == 0 || !mgr.markAnniversaryGiven(player.getUUID(), age)) return;
        ItemStack medal = Medals.anniversary(player.getGameProfile().getName(), age);
        if (!player.getInventory().add(medal)) player.drop(medal, false);
        player.sendSystemMessage(Component.translatable("message.politicsmod.anniversary", age).withStyle(ChatFormatting.GOLD));
        Medals.celebrate(player);
    }

    // ── The menu ─────────────────────────────────────────────────────────

    /** Orders, awards and the motto, for the menu. */
    public record View(List<CountryHonors.Order> orders, List<CountryHonors.Award> awards, String motto) {
        public static final View EMPTY = new View(List.of(), List.of(), "");
    }

    public static View view(Country c) {
        return new View(new ArrayList<>(c.honors.orders), new ArrayList<>(c.honors.awards), c.motto);
    }

    public static List<CountryHonors.Award> awardsOf(View v, UUID player) {
        List<CountryHonors.Award> out = new ArrayList<>();
        for (CountryHonors.Award a : v.awards()) if (a.player().equals(player)) out.add(a);
        return out;
    }

    public static CountryHonors.Order orderOf(View v, String id) {
        for (CountryHonors.Order o : v.orders()) if (o.id().equals(id)) return o;
        return null;
    }

    public static void write(FriendlyByteBuf buf, View v) {
        buf.writeCollection(v.orders(), (b, o) -> {
            b.writeUtf(o.id());
            b.writeUtf(o.name());
            b.writeInt(o.color());
        });
        buf.writeCollection(v.awards(), (b, a) -> {
            b.writeUtf(a.order());
            b.writeUUID(a.player());
            b.writeUtf(a.playerName());
            b.writeUtf(a.reason());
            b.writeLong(a.time());
        });
        buf.writeUtf(v.motto());
    }

    public static View read(FriendlyByteBuf buf) {
        return new View(buf.readList(b -> new CountryHonors.Order(b.readUtf(), b.readUtf(), b.readInt())),
                buf.readList(b -> new CountryHonors.Award(b.readUtf(), b.readUUID(), b.readUtf(), b.readUtf(), b.readLong())),
                buf.readUtf());
    }
}
