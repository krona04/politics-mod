package net.krona.politicsmod.ideology;

import net.krona.politicsmod.PoliticsManager;
import net.krona.politicsmod.config.PoliticsConfig;
import net.krona.politicsmod.politics.Country;
import net.krona.politicsmod.politics.CountryRole;
import net.krona.politicsmod.politics.Law;
import net.krona.politicsmod.politics.NewsEntry;
import net.krona.politicsmod.politics.Notify;
import net.krona.politicsmod.realm.Breakdown;
import net.krona.politicsmod.realm.ModifierType;
import net.krona.politicsmod.statecraft.Line;
import net.krona.politicsmod.villagers.VillagerCitizen;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What the dashboard shows about ideologies.
 *
 * @param countryAxes     position of the viewer's country
 * @param trends          what moves it each cycle, in tenths, per axis
 * @param ideology        the country's ideology id, "" for none
 * @param official        the proclaimed one, "" for none
 * @param agreement       percent of citizens who agree with it, -1 when too few have views
 * @param myIdeology      the viewer's ideology id, "" while they have no views
 * @param testMinutes     minutes until the viewer may change their views, 0 = now
 * @param dynamic         the dynamic mode: ideologies are zones, effects follow the country's position
 * @param countryEffects  what the country's ideology does to it, with the reason of each number in the dynamic mode
 */
public record IdeologyView(boolean enabled, boolean dynamic, List<Line> countryEffects, int[] countryAxes, List<Breakdown> trends, String ideology, String official,
                           int agreement, int proclaimCost, int proclaimMinutes, boolean leader, int[] myAxes,
                           String myIdeology, int testMinutes, List<Entry> ideologies, List<Person> people,
                           List<Nation> nations, List<PartyView> parties, int partyCost, int maxParties) {

    /**
     * One ideology of the world.
     *
     * @param open    whether the viewer's country may proclaim it
     * @param effects what a country of this ideology gets, and what it requires
     * @param min     lower corner of the zone (dynamic mode), null otherwise
     */
    public record Entry(String id, String name, String desc, int color, int[] position, boolean open, List<Line> effects,
                        int players, int villagers, int[] min, int[] max, boolean fallback) {
    }

    /** A citizen with views; city is set for villagers only, party for party members only. */
    public record Person(String name, boolean villager, String city, int[] axes, String ideology, String party) {
    }

    /** Every country: position, ideology and the point it stands for (embassy bonus), for the compass, map, ledger, diplomacy. */
    public record Nation(String country, int[] axes, String ideology, int[] stance) {
    }

    public record PartyView(String name, String ideology, String leader, int members, int lastVotes, boolean mine, boolean leads) {
    }

    /** At most this many citizens are sent for the compass and the citizen lists. */
    private static final int PEOPLE_SENT = 300;

    public static final IdeologyView OFF = new IdeologyView(false, false, List.of(), new int[Axis.COUNT], List.of(), "", "", -1, 0, 0, false,
            new int[Axis.COUNT], "", 0, List.of(), List.of(), List.of(), List.of(), 0, 0);

    public Entry entry(String id) {
        for (Entry e : ideologies) if (e.id().equals(id)) return e;
        return null;
    }

    /** The zone of a position (dynamic mode), or null. */
    public Entry zoneAt(int[] position) {
        return Zones.pick(ideologies, Entry::min, Entry::max, Entry::fallback, position);
    }

    /**
     * The ideologies worth listing: all in the classic mode; in the dynamic mode only those someone holds — the
     * country, the viewer, citizens and parties.
     */
    public List<Entry> choices() {
        if (!dynamic) return ideologies;
        java.util.Set<String> wanted = new java.util.HashSet<>(List.of(ideology, official, myIdeology));
        for (PartyView p : parties) wanted.add(p.ideology());
        List<Entry> list = new ArrayList<>();
        for (Entry e : ideologies) if (e.players() + e.villagers() > 0 || wanted.contains(e.id())) list.add(e);
        return list;
    }

    public Nation nation(String country) {
        for (Nation n : nations) if (n.country().equals(country)) return n;
        return null;
    }

    /** The citizen of that name; city narrows it to a villager of that city, null = players first. */
    public Person person(String name, String city) {
        for (Person p : people) {
            if (p.name().equals(name) && (city == null ? true : p.villager() && p.city().equals(city))) return p;
        }
        return null;
    }

    // ── Server-side build ────────────────────────────────────────────────

    public static IdeologyView of(PoliticsManager mgr, Country c, UUID viewer) {
        if (!Ideologies.enabled()) return OFF;
        PoliticsConfig cfg = PoliticsConfig.get();
        long cycle = mgr.getCycleCount();

        List<Breakdown> trends = new ArrayList<>();
        for (Axis a : Axis.values()) trends.add(IdeologyService.axisTrend(mgr, c, a));

        Map<Ideology, int[]> popularity = IdeologyService.popularity(mgr, c);
        List<Entry> entries = new ArrayList<>();
        for (Ideology i : Ideologies.all()) {
            int[] n = popularity.getOrDefault(i, new int[2]);
            entries.add(new Entry(i.id(), i.name(), i.desc(), i.color(), Views.round(i.position()),
                    Ideologies.open(c, i, cycle), i.isZone() ? List.of() : effects(c, i, cycle), n[0], n[1], i.min(), i.max(),
                    i.fallback()));
        }

        List<Person> people = new ArrayList<>();
        for (UUID id : c.getMembers().keySet()) {
            PersonViews v = mgr.getViews(id);
            Party party = c.partyOf(id);
            Ideology own = v == null ? null : v.ideology();
            if (own == null && party == null) continue;
            people.add(new Person(Notify.nameOf(id), false, "", Views.round(v == null ? Views.zero() : v.position),
                    own == null ? "" : own.id(), party == null ? "" : party.name));
        }
        List<VillagerCitizen> villagers = new ArrayList<>(c.villagers.values());
        villagers.sort(Comparator.comparing((VillagerCitizen v) -> v.city, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(v -> v.name, String.CASE_INSENSITIVE_ORDER));
        for (VillagerCitizen v : villagers) {
            if (people.size() >= PEOPLE_SENT) break;
            float[] views = IdeologyService.views(v);
            Ideology own = Ideologies.nearest(views);
            people.add(new Person(v.name, true, v.city, Views.round(views), own == null ? "" : own.id(), ""));
        }

        List<Nation> nations = new ArrayList<>();
        for (Country other : mgr.getCountries().values()) {
            Ideology i = Ideologies.of(other);
            float[] stance = IdeologyService.stance(other);
            nations.add(new Nation(other.getName(), Views.round(other.axes), i == null ? "" : i.id(),
                    stance == null ? null : Views.round(stance)));
        }

        List<PartyView> parties = new ArrayList<>();
        for (Party p : c.parties) {
            parties.add(new PartyView(p.name, p.ideology, Notify.nameOf(p.leader), p.members.size(), p.lastVotes,
                    p.members.contains(viewer), p.leader.equals(viewer)));
        }

        PersonViews mine = mgr.getViews(viewer);
        Ideology myIdeology = mine == null ? null : mine.ideology();
        Ideology state = Ideologies.of(c);
        IdeologyEffects own = IdeologyEffects.of(c);
        List<Line> countryEffects = own == null ? List.of() : own.source() != null ? effects(c, own.source(), cycle) : lines(own);
        return new IdeologyView(true, Ideologies.dynamic(), countryEffects, Views.round(c.axes), trends, state == null ? "" : state.id(), c.officialIdeology,
                c.ideologyAgreement, cfg.ideologyProclaimCost, minutes(IdeologyService.proclaimCooldown(mgr, c)),
                c.getRole(viewer) == CountryRole.LEADER, Views.round(mine == null ? Views.zero() : mine.position),
                myIdeology == null ? "" : myIdeology.id(), minutes(IdeologyService.viewsCooldown(mgr, viewer)),
                entries, people, nations, parties, cfg.partyCreationCost, cfg.maxPartiesPerCountry);
    }

    private static int minutes(long cycles) {
        return cycles <= 0 ? 0 : net.krona.politicsmod.statecraft.Effect.minutes((int) Math.min(Integer.MAX_VALUE / 100, cycles));
    }

    /** Lower unrest, upkeep and land prices are good for the country. */
    private static boolean good(ModifierType type, int value) {
        return (value > 0) == (type != ModifierType.UNREST && type != ModifierType.UPKEEP && type != ModifierType.LAND_PRICE);
    }

    private static String amount(ModifierType type, int value) {
        return Breakdown.format(value, 1) + (type == ModifierType.UNREST ? "" : "%");
    }

    /** The dynamic table: one line per axis side and modifier, then the laws. */
    private static List<Line> lines(IdeologyEffects fx) {
        List<Line> lines = new ArrayList<>();
        for (IdeologyEffects.Part part : fx.parts()) {
            String what = part.type() == null ? NewsEntry.TRANSLATE_PREFIX + "ideology.politicsmod.effect.prestige_short"
                    : NewsEntry.TRANSLATE_PREFIX + part.type().nameKey();
            String value = part.type() == null ? Breakdown.format(part.amount(), 10) : amount(part.type(), part.amount());
            boolean good = part.type() == null ? part.amount() > 0 : good(part.type(), part.amount());
            if (part.axis() == null) {
                lines.add(Line.of("ideology.politicsmod.effect.balance", good ? Line.GOOD : Line.BAD, what, value));
            } else {
                lines.add(Line.of("ideology.politicsmod.effect.axis", good ? Line.GOOD : Line.BAD,
                        NewsEntry.TRANSLATE_PREFIX + part.axis().poleKey(part.value() > 0), String.valueOf(Math.abs(part.value())),
                        what, value));
            }
        }
        if (fx.parts().isEmpty()) lines.add(Line.of("ideology.politicsmod.effect.none", Line.NEUTRAL));
        for (Law law : fx.likes()) lines.add(Line.of("ideology.politicsmod.effect.likes", Line.NEUTRAL,
                NewsEntry.TRANSLATE_PREFIX + law.nameKey()));
        for (Law law : fx.dislikes()) lines.add(Line.of("ideology.politicsmod.effect.dislikes", Line.NEUTRAL,
                NewsEntry.TRANSLATE_PREFIX + law.nameKey()));
        return lines;
    }

    private static List<Line> effects(Country c, Ideology i, long cycle) {
        List<Line> lines = new ArrayList<>();
        for (Map.Entry<ModifierType, Integer> e : i.modifiers().entrySet()) {
            ModifierType type = e.getKey();
            int value = e.getValue();
            lines.add(Line.of("ideology.politicsmod.effect.modifier", good(type, value) ? Line.GOOD : Line.BAD,
                    NewsEntry.TRANSLATE_PREFIX + type.nameKey(), amount(type, value)));
        }
        if (i.prestige() != 0) lines.add(Line.of("ideology.politicsmod.effect.prestige", i.prestige() > 0 ? Line.GOOD : Line.BAD,
                Breakdown.format(i.prestige(), 10)));
        for (Law law : i.likes()) lines.add(Line.of("ideology.politicsmod.effect.likes", Line.NEUTRAL,
                NewsEntry.TRANSLATE_PREFIX + law.nameKey()));
        for (Law law : i.dislikes()) lines.add(Line.of("ideology.politicsmod.effect.dislikes", Line.NEUTRAL,
                NewsEntry.TRANSLATE_PREFIX + law.nameKey()));
        if (i.minRank() > 0) lines.add(Line.of("ideology.politicsmod.effect.needs_rank",
                c.statecraft.rank >= i.minRank() ? Line.MET : Line.UNMET, net.krona.politicsmod.realm.Realm.rankKey(i.minRank())));
        if (!i.flag().isEmpty()) lines.add(Line.of("ideology.politicsmod.effect.needs_" + i.flag(),
                c.statecraft.hasFlag(i.flag(), cycle) ? Line.MET : Line.UNMET));
        return lines;
    }

    // ── Network ──────────────────────────────────────────────────────────

    private static void writeAxes(FriendlyByteBuf buf, int[] axes) {
        for (int i = 0; i < Axis.COUNT; i++) buf.writeByte(axes[i]);
    }

    private static int[] readAxes(FriendlyByteBuf buf) {
        int[] axes = new int[Axis.COUNT];
        for (int i = 0; i < Axis.COUNT; i++) axes[i] = buf.readByte();
        return axes;
    }

    private static void writeOptionalAxes(FriendlyByteBuf buf, int[] axes) {
        buf.writeBoolean(axes != null);
        if (axes != null) writeAxes(buf, axes);
    }

    private static int[] readOptionalAxes(FriendlyByteBuf buf) {
        return buf.readBoolean() ? readAxes(buf) : null;
    }

    public static void write(FriendlyByteBuf buf, IdeologyView v) {
        buf.writeBoolean(v.enabled);
        buf.writeBoolean(v.dynamic);
        buf.writeCollection(v.countryEffects, Line::write);
        writeAxes(buf, v.countryAxes);
        buf.writeCollection(v.trends, Breakdown::write);
        buf.writeUtf(v.ideology);
        buf.writeUtf(v.official);
        buf.writeInt(v.agreement);
        buf.writeVarInt(v.proclaimCost);
        buf.writeVarInt(v.proclaimMinutes);
        buf.writeBoolean(v.leader);
        writeAxes(buf, v.myAxes);
        buf.writeUtf(v.myIdeology);
        buf.writeVarInt(v.testMinutes);
        buf.writeCollection(v.ideologies, (b, e) -> {
            b.writeUtf(e.id);
            b.writeUtf(e.name);
            b.writeUtf(e.desc);
            b.writeInt(e.color);
            writeAxes(b, e.position);
            b.writeBoolean(e.open);
            b.writeCollection(e.effects, Line::write);
            b.writeVarInt(e.players);
            b.writeVarInt(e.villagers);
            writeOptionalAxes(b, e.min);
            writeOptionalAxes(b, e.max);
            b.writeBoolean(e.fallback);
        });
        buf.writeCollection(v.people, (b, p) -> {
            b.writeUtf(p.name);
            b.writeBoolean(p.villager);
            b.writeUtf(p.city);
            writeAxes(b, p.axes);
            b.writeUtf(p.ideology);
            b.writeUtf(p.party);
        });
        buf.writeCollection(v.nations, (b, n) -> {
            b.writeUtf(n.country);
            writeAxes(b, n.axes);
            b.writeUtf(n.ideology);
            writeOptionalAxes(b, n.stance);
        });
        buf.writeCollection(v.parties, (b, p) -> {
            b.writeUtf(p.name);
            b.writeUtf(p.ideology);
            b.writeUtf(p.leader);
            b.writeVarInt(p.members);
            b.writeVarInt(p.lastVotes);
            b.writeBoolean(p.mine);
            b.writeBoolean(p.leads);
        });
        buf.writeVarInt(v.partyCost);
        buf.writeVarInt(v.maxParties);
    }

    public static IdeologyView read(FriendlyByteBuf buf) {
        return new IdeologyView(buf.readBoolean(), buf.readBoolean(), buf.readList(Line::read), readAxes(buf), buf.readList(Breakdown::read), buf.readUtf(), buf.readUtf(),
                buf.readInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), readAxes(buf), buf.readUtf(),
                buf.readVarInt(),
                buf.readList(b -> new Entry(b.readUtf(), b.readUtf(), b.readUtf(), b.readInt(), readAxes(b), b.readBoolean(),
                        b.readList(Line::read), b.readVarInt(), b.readVarInt(), readOptionalAxes(b), readOptionalAxes(b),
                        b.readBoolean())),
                buf.readList(b -> new Person(b.readUtf(), b.readBoolean(), b.readUtf(), readAxes(b), b.readUtf(), b.readUtf())),
                buf.readList(b -> new Nation(b.readUtf(), readAxes(b), b.readUtf(), readOptionalAxes(b))),
                buf.readList(b -> new PartyView(b.readUtf(), b.readUtf(), b.readUtf(), b.readVarInt(), b.readVarInt(),
                        b.readBoolean(), b.readBoolean())),
                buf.readVarInt(), buf.readVarInt());
    }
}
