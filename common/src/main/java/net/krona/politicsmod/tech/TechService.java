package net.krona.politicsmod.tech;

import net.krona.politicsmod.PoliticsManager;
import net.krona.politicsmod.politics.Country;
import net.krona.politicsmod.politics.CountryRole;
import net.krona.politicsmod.politics.NewsEntry;
import net.krona.politicsmod.politics.Notify;
import net.krona.politicsmod.realm.Breakdown;
import net.krona.politicsmod.realm.ModifierType;
import net.krona.politicsmod.statecraft.CountryStatecraft;
import net.krona.politicsmod.statecraft.Line;
import net.krona.politicsmod.statecraft.Scope;
import net.krona.politicsmod.statecraft.StatecraftService;
import net.minecraft.ChatFormatting;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The reform tree of a country (0.5.3): knowledge points every cycle, the reform being researched, and the
 * modifiers of researched reforms. The state lives in {@link CountryStatecraft} (techs, researching, techProgress).
 */
public final class TechService {

    public static final int DONE = 0, RESEARCHING = 1, AVAILABLE = 2, LOCKED = 3;

    private TechService() {
    }

    // ── Knowledge ────────────────────────────────────────────────────────

    /** Knowledge points per cycle, part by part: a base, cities, development, embassies, then percent bonuses. */
    public static Breakdown points(PoliticsManager mgr, Country c) {
        Breakdown.Builder b = Breakdown.builder();
        Scope s = new Scope(mgr, c, null);
        b.add(2, "tech.politicsmod.points.base");
        if (!c.cities.isEmpty()) b.add(c.cities.size(), "tech.politicsmod.points.cities", String.valueOf(c.cities.size()));
        int development = s.totalDevelopment() / 2;
        if (development > 0) b.add(development, "tech.politicsmod.points.development", String.valueOf(s.totalDevelopment()));
        int embassies = s.activeEmbassies();
        if (embassies > 0) b.add(embassies, "tech.politicsmod.points.embassies", String.valueOf(embassies));
        int flat = 0;
        for (Breakdown.Part p : b.build().parts()) flat += p.value();
        for (String id : c.statecraft.techs) {
            Technology t = Technologies.get(id);
            if (t == null || t.research() == 0) continue;
            int extra = Math.round(flat * t.research() / 100f);
            if (extra != 0) b.add(extra, "tech.politicsmod.points.reform", StatecraftService.tr(t.name()), String.valueOf(t.research()));
        }
        return b.build();
    }

    public static int state(Country c, Technology t) {
        CountryStatecraft st = c.statecraft;
        if (st.techs.contains(t.id())) return DONE;
        if (t.id().equals(st.researching)) return RESEARCHING;
        for (String r : t.requires()) if (!st.techs.contains(r)) return LOCKED;
        return AVAILABLE;
    }

    /** Every cycle: the reform being researched gets the country's knowledge points. */
    public static void cycle(PoliticsManager mgr) {
        for (Country c : mgr.getCountries().values()) {
            CountryStatecraft st = c.statecraft;
            Technology t = Technologies.get(st.researching);
            if (t == null || st.techs.contains(t.id())) {
                st.researching = "";
                continue;
            }
            int progress = st.techProgress.getOrDefault(t.id(), 0) + Math.max(0, points(mgr, c).total());
            if (progress < t.cost()) {
                st.techProgress.put(t.id(), progress);
                continue;
            }
            st.techProgress.remove(t.id());
            st.techs.add(t.id());
            st.researching = "";
            mgr.postNews("news.politicsmod.tech_done", List.of(c.getName()), c.getName(), StatecraftService.tr(t.name()));
            Notify.members(c, Component.translatable("message.politicsmod.tech.done",
                    Component.translatable(t.name()).withStyle(ChatFormatting.WHITE)).withStyle(ChatFormatting.GOLD));
        }
        mgr.setDirty();
    }

    /** The leader picks the next reform; progress already made on a reform is kept when switching. */
    public static int research(PoliticsManager mgr, ServerPlayer player, String id) {
        String name = mgr.getPlayerCountry(player.getUUID());
        Country c = name == null ? null : mgr.getCountry(name);
        if (c == null) {
            player.sendSystemMessage(Component.translatable("message.politicsmod.no_state").withStyle(ChatFormatting.RED));
            return 0;
        }
        if (c.getRole(player.getUUID()) != CountryRole.LEADER) {
            player.sendSystemMessage(Component.translatable("message.politicsmod.tech.leader_only").withStyle(ChatFormatting.RED));
            return 0;
        }
        Technology t = Technologies.get(id);
        if (t == null) {
            player.sendSystemMessage(Component.translatable("message.politicsmod.tech.unknown", id).withStyle(ChatFormatting.RED));
            return 0;
        }
        int state = state(c, t);
        if (state == DONE) {
            player.sendSystemMessage(Component.translatable("message.politicsmod.tech.already",
                    Component.translatable(t.name())).withStyle(ChatFormatting.YELLOW));
            return 0;
        }
        if (state == LOCKED) {
            player.sendSystemMessage(Component.translatable("message.politicsmod.tech.locked",
                    Component.translatable(t.name())).withStyle(ChatFormatting.RED));
            return 0;
        }
        c.statecraft.researching = t.id();
        mgr.setDirty();
        Notify.members(c, Component.translatable("message.politicsmod.tech.started", Component.translatable(t.name())
                .withStyle(ChatFormatting.WHITE), cyclesLeft(mgr, c, t)).withStyle(ChatFormatting.AQUA));
        return 1;
    }

    private static int cyclesLeft(PoliticsManager mgr, Country c, Technology t) {
        int points = Math.max(1, points(mgr, c).total());
        int left = t.cost() - c.statecraft.techProgress.getOrDefault(t.id(), 0);
        return Math.max(1, (left + points - 1) / points);
    }

    // ── Modifiers ────────────────────────────────────────────────────────

    /** Adds the modifiers of researched reforms to a breakdown (percent, or unrest points). */
    public static void explain(Country c, ModifierType type, Breakdown.Builder b) {
        for (String id : c.statecraft.techs) {
            Technology t = Technologies.get(id);
            if (t == null) continue;
            Integer v = t.modifiers().get(type);
            if (v != null && v != 0) b.add(v, "tech.politicsmod.source", StatecraftService.tr(t.name()));
        }
    }

    /** What a reform gives, as explanation lines. */
    public static List<Line> effects(Technology t) {
        List<Line> out = new ArrayList<>();
        for (Map.Entry<ModifierType, Integer> e : t.modifiers().entrySet()) {
            ModifierType type = e.getKey();
            int v = e.getValue();
            boolean good = (v > 0) == (type != ModifierType.UNREST && type != ModifierType.UPKEEP && type != ModifierType.LAND_PRICE);
            out.add(Line.of("ideology.politicsmod.effect.modifier", good ? Line.GOOD : Line.BAD,
                    NewsEntry.TRANSLATE_PREFIX + type.nameKey(), Breakdown.format(v, 1) + (type == ModifierType.UNREST ? "" : "%")));
        }
        if (t.research() != 0) out.add(Line.of("tech.politicsmod.effect.research", t.research() > 0 ? Line.GOOD : Line.BAD,
                Breakdown.format(t.research(), 1)));
        return out;
    }

    // ── The menu ─────────────────────────────────────────────────────────

    public record Node(String id, String branch, int tier, String name, String desc, int cost, int progress, int state,
                       List<Line> requires, List<Line> effects) {
    }

    public record View(boolean canResearch, Breakdown points, String researching, List<String> branches, List<Node> nodes) {
        public static final View EMPTY = new View(false, Breakdown.EMPTY, "", List.of(), List.of());
    }

    public static View view(PoliticsManager mgr, Country c, UUID viewer) {
        List<Node> nodes = new ArrayList<>();
        for (Technology t : Technologies.all()) {
            int state = state(c, t);
            List<Line> req = new ArrayList<>();
            for (String r : t.requires()) {
                Technology rt = Technologies.get(r);
                if (rt != null) req.add(Line.of("tech.politicsmod.need", c.statecraft.techs.contains(r) ? Line.MET : Line.UNMET,
                        StatecraftService.tr(rt.name())));
            }
            int progress = state == DONE ? t.cost() : c.statecraft.techProgress.getOrDefault(t.id(), 0);
            nodes.add(new Node(t.id(), t.branch(), t.tier(), t.name(), t.desc(), t.cost(), progress, state, req, effects(t)));
        }
        return new View(c.getRole(viewer) == CountryRole.LEADER, points(mgr, c), c.statecraft.researching,
                Technologies.branches(), nodes);
    }

    public static void write(FriendlyByteBuf buf, View v) {
        buf.writeBoolean(v.canResearch());
        Breakdown.write(buf, v.points());
        buf.writeUtf(v.researching());
        buf.writeCollection(v.branches(), FriendlyByteBuf::writeUtf);
        buf.writeCollection(v.nodes(), (b, n) -> {
            b.writeUtf(n.id());
            b.writeUtf(n.branch());
            b.writeVarInt(n.tier());
            b.writeUtf(n.name());
            b.writeUtf(n.desc());
            b.writeVarInt(n.cost());
            b.writeVarInt(n.progress());
            b.writeVarInt(n.state());
            b.writeCollection(n.requires(), Line::write);
            b.writeCollection(n.effects(), Line::write);
        });
    }

    public static View read(FriendlyByteBuf buf) {
        return new View(buf.readBoolean(), Breakdown.read(buf), buf.readUtf(), buf.readList(FriendlyByteBuf::readUtf),
                buf.readList(b -> new Node(b.readUtf(), b.readUtf(), b.readVarInt(), b.readUtf(), b.readUtf(), b.readVarInt(),
                        b.readVarInt(), b.readVarInt(), b.readList(Line::read), b.readList(Line::read))));
    }
}
