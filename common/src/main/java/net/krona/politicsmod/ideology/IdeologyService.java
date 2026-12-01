package net.krona.politicsmod.ideology;

import net.krona.politicsmod.PoliticsManager;
import net.krona.politicsmod.config.PoliticsConfig;
import net.krona.politicsmod.economy.WalletService;
import net.krona.politicsmod.politics.Country;
import net.krona.politicsmod.politics.CountryRole;
import net.krona.politicsmod.politics.DiplomacyStatus;
import net.krona.politicsmod.politics.Election;
import net.krona.politicsmod.politics.Law;
import net.krona.politicsmod.politics.NewsEntry;
import net.krona.politicsmod.politics.Notify;
import net.krona.politicsmod.realm.Breakdown;
import net.krona.politicsmod.realm.Realm;
import net.krona.politicsmod.villagers.VillagerCitizen;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import dev.architectury.utils.GameInstance;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Ideologies in play (0.5.2).
 *
 * - A country has a position on the four axes. Every economy cycle its laws, taxes, wars, allies and development push
 *   it, the proclaimed ideology pulls it, and it slowly relaxes toward the centre.
 * - Citizens have views of their own: players from the political test or by choice, villagers from their profession.
 *   A majority that shares the country's ideology raises legitimacy, a majority far from it lowers it, and a city of
 *   disagreeing villagers is more restless.
 * - Players form parties; countries with close ideologies earn more from their embassies.
 */
public final class IdeologyService {

    /** A citizen this close to the country's ideology (distance on the axes) agrees with it. */
    public static final int AGREE_DISTANCE = 110;
    /** Fewer citizens with views than this say nothing about the people's mood. */
    public static final int MIN_CITIZENS = 3;
    /** Embassy partners whose ideologies are this close earn more, farther than DISTANT less. */
    public static final int CLOSE = 70, DISTANT = 190, EMBASSY_PERCENT = 20;
    public static final int MAX_PARTY_NAME = 24;

    private IdeologyService() {
    }

    private static Realm.Result ok(String key, Object... args) {
        return new Realm.Result(true, Component.translatable(key, args).withStyle(ChatFormatting.GREEN));
    }

    private static Realm.Result error(String key, Object... args) {
        return new Realm.Result(false, Component.translatable(key, args).withStyle(ChatFormatting.RED));
    }

    private static String tr(Ideology i) {
        return NewsEntry.TRANSLATE_PREFIX + i.name();
    }

    // ── The country ──────────────────────────────────────────────────────

    /** Where the country is heading on one axis each cycle, in tenths of a point, and why. */
    public static Breakdown axisTrend(PoliticsManager mgr, Country c, Axis axis) {
        if (!Ideologies.enabled()) return Breakdown.EMPTY;
        Breakdown.Builder b = Breakdown.builder();
        int allies = 0, wars = 0;
        for (String other : mgr.getCountries().keySet()) {
            if (other.equals(c.getName())) continue;
            DiplomacyStatus s = mgr.getDiplomacy(c.getName(), other);
            if (s == DiplomacyStatus.ALLIANCE) allies++;
            else if (s == DiplomacyStatus.WAR) wars++;
        }
        int rank = c.statecraft.rank;
        switch (axis) {
            case ECONOMY -> {
                b.add((20 - c.federalTaxRate) / 5, "ideology.politicsmod.reason.federal_tax", String.valueOf(c.federalTaxRate));
                b.add((10 - c.incomeTaxRate) / 5, "ideology.politicsmod.reason.income_tax", String.valueOf(c.incomeTaxRate));
                if (c.hasLaw(Law.FREE_TRADE)) law(b, 4, Law.FREE_TRADE);
                if (!c.salaries.isEmpty()) b.add(-2, "ideology.politicsmod.reason.salaries");
            }
            case DIPLOMACY -> {
                if (c.hasLaw(Law.CLOSED_BORDERS)) law(b, -4, Law.CLOSED_BORDERS);
                if (c.hasLaw(Law.FREE_TRADE)) law(b, 2, Law.FREE_TRADE);
                b.add(-3 * Math.min(2, wars), "ideology.politicsmod.reason.war", String.valueOf(wars));
                b.add(Math.min(3, allies), "ideology.politicsmod.reason.allies", String.valueOf(allies));
                int embassies = 0;
                for (String partner : c.embassyLinks.values()) {
                    if (mgr.getCountry(partner) != null && !mgr.isAtWar(c.getName(), partner)) embassies++;
                }
                b.add(Math.min(3, embassies), "ideology.politicsmod.reason.embassies", String.valueOf(embassies));
            }
            case STATE -> {
                if (c.hasLaw(Law.MARTIAL_LAW)) law(b, -6, Law.MARTIAL_LAW);
                else b.add(1, "ideology.politicsmod.reason.civil_rule");
                if (c.hasLaw(Law.CLOSED_BORDERS)) law(b, -2, Law.CLOSED_BORDERS);
                if (c.federalTaxRate >= 50) b.add(-2, "ideology.politicsmod.reason.heavy_hand", String.valueOf(c.federalTaxRate));
                b.add(-2 * rank, "ideology.politicsmod.reason.rank", Realm.rankKey(rank));
                if (c.lastElectionAt > 0 && System.currentTimeMillis() - c.lastElectionAt < 2L * 60 * 60 * 1000) {
                    b.add(2, "ideology.politicsmod.reason.election");
                }
            }
            case SOCIETY -> {
                if (!c.cities.isEmpty()) {
                    int development = Realm.totalDevelopment(mgr, c) / c.cities.size();
                    if (development >= 1) b.add(Math.min(4, development), "ideology.politicsmod.reason.development",
                            String.valueOf(development));
                    else b.add(-1, "ideology.politicsmod.reason.undeveloped");
                }
                b.add(-2 * rank, "ideology.politicsmod.reason.rank", Realm.rankKey(rank));
                if (c.villagers.size() >= 5 && c.villagers.size() > c.getMembers().size() * 3) {
                    b.add(-1, "ideology.politicsmod.reason.rural");
                }
                if (wars > 0) b.add(-1, "ideology.politicsmod.reason.war", String.valueOf(wars));
            }
        }
        float value = c.axes[axis.ordinal()];
        Ideology official = Ideologies.get(c.officialIdeology);
        if (official != null) {
            int pull = Math.max(-10, Math.min(10, Math.round((official.position()[axis.ordinal()] - value) / 2)));
            b.add(pull, "ideology.politicsmod.reason.official", tr(official));
        }
        b.add(-Math.round(value / 10), "ideology.politicsmod.reason.moderation");
        return b.build();
    }

    private static void law(Breakdown.Builder b, int value, Law law) {
        b.add(value, "realm.politicsmod.source.law", NewsEntry.TRANSLATE_PREFIX + law.nameKey());
    }

    /** Immediate change of the country's position (events and decisions). */
    public static void shift(PoliticsManager mgr, Country c, Axis axis, float amount) {
        c.axes[axis.ordinal()] = Views.clamp(c.axes[axis.ordinal()] + amount);
        Ideologies.refresh(c, mgr.getCycleCount());
        refreshAgreement(mgr, c);
        mgr.setDirty();
    }

    /** Makes an ideology official ("" for none) without cost or checks. */
    public static void setOfficial(PoliticsManager mgr, Country c, String id) {
        Ideology i = Ideologies.get(id);
        c.officialIdeology = i == null ? "" : i.id();
        Ideologies.refresh(c, mgr.getCycleCount());
        refreshAgreement(mgr, c);
        mgr.setDirty();
    }

    /** Every cycle: positions move, ideologies are named again and villagers' views drift. */
    public static void cycle(PoliticsManager mgr) {
        if (!Ideologies.enabled()) return;
        long cycle = mgr.getCycleCount();
        for (Country c : mgr.getCountries().values()) {
            Ideology previous = Ideologies.of(c);
            float[] next = Views.copy(c.axes);
            for (Axis a : Axis.values()) next[a.ordinal()] = Views.clamp(next[a.ordinal()] + axisTrend(mgr, c, a).total() / 10f);
            c.axes = next;

            // An official ideology the country no longer qualifies for (a lost flag or rank) stops being official
            Ideology official = Ideologies.get(c.officialIdeology);
            if (official != null && !Ideologies.open(c, official, cycle)) {
                c.officialIdeology = "";
                mgr.postNews("news.politicsmod.ideology_dropped", List.of(c.getName()), c.getName(), tr(official));
            }
            Ideologies.refresh(c, cycle);
            Ideology now = Ideologies.of(c);
            if (now != null && previous != null && !previous.id().equals(now.id())) {
                Notify.members(c, Component.translatable("message.politicsmod.ideology.changed",
                        Component.translatable(now.name())).withStyle(ChatFormatting.GOLD));
            }
            IdeologyEffects effects = IdeologyEffects.of(c);
            if (effects != null && effects.prestige() != 0) Realm.addPrestige(c, effects.prestige() / 10f);

            // Villagers slowly take on the views of the country they live in
            for (VillagerCitizen v : c.villagers.values()) {
                float[] views = views(v);
                float[] base = VillagerViews.initial(v);
                for (int i = 0; i < Axis.COUNT; i++) {
                    views[i] = Views.clamp(views[i] + (c.axes[i] - views[i]) * 0.01f + (base[i] - views[i]) * 0.005f);
                }
            }
            ServerLevel level = GameInstance.getServer() == null ? null : GameInstance.getServer().overworld();
            if (level != null) PoliticalBlocks.cycle(mgr, level, c);
            refreshAgreement(mgr, c);
        }
    }

    // ── Citizens ─────────────────────────────────────────────────────────

    /** A villager's views, made up from its profession the first time. */
    public static float[] views(VillagerCitizen v) {
        if (v.views == null) v.views = VillagerViews.initial(v);
        return v.views;
    }

    /** Moves every villager of the country a share of the way (percent) toward the country's ideology. */
    public static void sway(PoliticsManager mgr, Country c, int percent) {
        float[] target = stance(c);
        if (target == null) return;
        for (VillagerCitizen v : c.villagers.values()) {
            float[] views = views(v);
            for (int a = 0; a < Axis.COUNT; a++) views[a] = Views.clamp(views[a] + (target[a] - views[a]) * percent / 100f);
        }
        refreshAgreement(mgr, c);
        mgr.setDirty();
    }

    /**
     * The point the country stands for: its ideology's position, or in the dynamic mode its own position unless an
     * ideology is proclaimed. Null when it has no ideology.
     */
    public static float[] stance(Country c) {
        Ideology i = Ideologies.enabled() ? Ideologies.of(c) : null;
        if (i == null) return null;
        return Ideologies.dynamic() && Ideologies.get(c.officialIdeology) == null ? c.axes : i.position();
    }

    /** Whether someone with these views agrees with an ideology that stands at that point. */
    public static boolean agrees(float[] views, Ideology ideology, float[] stance) {
        Ideology own = Ideologies.nearest(views);
        return (own != null && own.id().equals(ideology.id())) || Views.distance(views, stance) <= AGREE_DISTANCE;
    }

    /** Works out Country.ideologyAgreement: percent of citizens with views who agree; -1 when too few have views. */
    public static void refreshAgreement(PoliticsManager mgr, Country c) {
        Ideology i = Ideologies.of(c);
        float[] stance = stance(c);
        int agree = 0, total = 0;
        if (i != null && stance != null) {
            for (UUID id : c.getMembers().keySet()) {
                PersonViews v = mgr.getViews(id);
                if (v == null) continue;
                total++;
                if (agrees(v.position, i, stance)) agree++;
            }
            for (VillagerCitizen v : c.villagers.values()) {
                total++;
                if (agrees(views(v), i, stance)) agree++;
            }
        }
        c.ideologyAgreement = total < MIN_CITIZENS ? -1 : agree * 100 / total;
    }

    /** Players [0] and villagers [1] of a country holding each ideology, the most popular first. */
    public static Map<Ideology, int[]> popularity(PoliticsManager mgr, Country c) {
        Map<Ideology, int[]> counts = new LinkedHashMap<>();
        for (UUID id : c.getMembers().keySet()) {
            PersonViews v = mgr.getViews(id);
            Ideology i = v == null ? null : v.ideology();
            if (i != null) counts.computeIfAbsent(i, k -> new int[2])[0]++;
        }
        for (VillagerCitizen v : c.villagers.values()) {
            Ideology i = Ideologies.nearest(views(v));
            if (i != null) counts.computeIfAbsent(i, k -> new int[2])[1]++;
        }
        Map<Ideology, int[]> sorted = new LinkedHashMap<>();
        counts.entrySet().stream()
                .sorted((a, b) -> (b.getValue()[0] + b.getValue()[1]) - (a.getValue()[0] + a.getValue()[1]))
                .forEach(e -> sorted.put(e.getKey(), e.getValue()));
        return sorted;
    }

    /** Percent of the citizens with views who hold an ideology. */
    public static int share(PoliticsManager mgr, Country c, Ideology ideology) {
        int mine = 0, total = 0;
        for (Map.Entry<Ideology, int[]> e : popularity(mgr, c).entrySet()) {
            int n = e.getValue()[0] + e.getValue()[1];
            total += n;
            if (e.getKey().equals(ideology)) mine = n;
        }
        return total == 0 ? 0 : mine * 100 / total;
    }

    /** Unrest of a city whose villagers disagree with the country's ideology, or calm when they agree. */
    public static void cityUnrest(Country c, String city, Breakdown.Builder b) {
        Ideology i = Ideologies.enabled() ? Ideologies.of(c) : null;
        float[] stance = stance(c);
        if (i == null || stance == null) return;
        int against = 0, total = 0;
        for (VillagerCitizen v : c.villagers.values()) {
            if (!v.city.equals(city)) continue;
            total++;
            if (!agrees(views(v), i, stance)) against++;
        }
        if (total < MIN_CITIZENS) return;
        int percent = against * 100 / total;
        if (percent > 50) {
            int unrest = Math.max(1, (percent - 50) / 5);
            b.add(unrest, "ideology.politicsmod.unrest.disagree", String.valueOf(percent));
            // The city's printing press explains the course
            if (c.pressCities.contains(city)) b.add(-(unrest / 2), "ideology.politicsmod.unrest.press");
        }
        else if (percent <= 20) b.add(-3, "ideology.politicsmod.unrest.agree");
    }

    /** Legitimacy per cycle (tenths): the people's agreement and the laws the ideology likes or dislikes. */
    public static void legitimacy(Country c, Breakdown.Builder b) {
        IdeologyEffects i = IdeologyEffects.of(c);
        if (i == null) return;
        if (c.ideologyAgreement >= 60) {
            b.add(2, "ideology.politicsmod.legitimacy.agree", String.valueOf(c.ideologyAgreement));
        } else if (c.ideologyAgreement >= 0 && c.ideologyAgreement <= 30) {
            b.add(-3, "ideology.politicsmod.legitimacy.disagree", String.valueOf(c.ideologyAgreement));
        }
        PoliticalBlocks.legitimacy(c, b);
        for (Law law : c.laws) {
            if (i.likes().contains(law)) b.add(1, "ideology.politicsmod.legitimacy.likes", NewsEntry.TRANSLATE_PREFIX + law.nameKey());
            if (i.dislikes().contains(law)) b.add(-2, "ideology.politicsmod.legitimacy.dislikes",
                    NewsEntry.TRANSLATE_PREFIX + law.nameKey());
        }
    }

    /** Change of the embassy income with a partner, percent: close ideologies get a bonus, distant ones friction. */
    public static int embassyPercent(Country c, Country partner) {
        if (!Ideologies.enabled() || partner == null) return 0;
        float[] a = stance(c), b = stance(partner);
        if (a == null || b == null) return 0;
        return embassyPercent(Views.round(a), Views.round(b));
    }

    /** The same from two ideology positions; used by the client too. 0 when either is unknown. */
    public static int embassyPercent(int[] a, int[] b) {
        if (a == null || b == null) return 0;
        double sum = 0;
        for (int i = 0; i < Axis.COUNT; i++) sum += (a[i] - b[i]) * (double) (a[i] - b[i]);
        double d = Math.sqrt(sum);
        return d <= CLOSE ? EMBASSY_PERCENT : d >= DISTANT ? -EMBASSY_PERCENT : 0;
    }

    // ── Player actions ───────────────────────────────────────────────────

    /** Cycles until the player may take the test or choose again. */
    public static long viewsCooldown(PoliticsManager mgr, UUID player) {
        PersonViews v = mgr.getViews(player);
        if (v == null) return 0;
        return Math.max(0, v.changedCycle + PoliticsConfig.get().ideologyTestCooldownCycles - mgr.getCycleCount());
    }

    public static Realm.Result test(PoliticsManager mgr, ServerPlayer player, String answers) {
        float[] position = IdeologyTest.score(answers);
        if (position == null) return error("message.politicsmod.ideology.bad_answers", IdeologyTest.STATEMENTS.size());
        return setViews(mgr, player, position, "");
    }

    public static Realm.Result choose(PoliticsManager mgr, ServerPlayer player, String id) {
        Ideology i = Ideologies.get(id);
        if (i == null) return error("message.politicsmod.ideology.unknown", id);
        return setViews(mgr, player, Views.copy(i.position()), i.id());
    }

    private static Realm.Result setViews(PoliticsManager mgr, ServerPlayer player, float[] position, String chosen) {
        if (!Ideologies.enabled()) return error("message.politicsmod.ideology.disabled");
        long cd = viewsCooldown(mgr, player.getUUID());
        if (cd > 0) return error("message.politicsmod.ideology.cooldown", minutes(cd));
        PersonViews v = new PersonViews();
        v.position = position;
        v.chosen = chosen;
        v.changedCycle = mgr.getCycleCount();
        mgr.setViews(player.getUUID(), v);
        Country country = countryOf(mgr, player.getUUID());
        if (country != null) refreshAgreement(mgr, country);
        return ok("message.politicsmod.ideology.yours", Component.translatable(v.ideology().name()));
    }

    private static int minutes(long cycles) {
        return net.krona.politicsmod.statecraft.Effect.minutes((int) Math.min(Integer.MAX_VALUE / 100, cycles));
    }

    public static long proclaimCooldown(PoliticsManager mgr, Country c) {
        return Math.max(0, c.ideologyProclaimedCycle + PoliticsConfig.get().ideologyProclaimCooldownCycles - mgr.getCycleCount());
    }

    /** The leader proclaims the official ideology ("none" drops it): it costs money, stability and a long wait. */
    public static Realm.Result proclaim(PoliticsManager mgr, ServerPlayer player, Country c, String id) {
        if (!Ideologies.enabled()) return error("message.politicsmod.ideology.disabled");
        if (c.getRole(player.getUUID()) != CountryRole.LEADER) return error("message.politicsmod.ideology.leader_only");
        boolean none = id.equals("none");
        Ideology i = none ? null : Ideologies.get(id);
        if (!none && i == null) return error("message.politicsmod.ideology.unknown", id);
        if (none && c.officialIdeology.isEmpty()) return error("message.politicsmod.ideology.no_official");
        if (!none && i.id().equals(c.officialIdeology)) return error("message.politicsmod.ideology.already");
        if (!none && !Ideologies.open(c, i, mgr.getCycleCount())) {
            return error("message.politicsmod.ideology.locked", Component.translatable(i.name()));
        }
        long cd = proclaimCooldown(mgr, c);
        if (cd > 0) return error("message.politicsmod.ideology.proclaim_cooldown", minutes(cd));
        int cost = none ? 0 : PoliticsConfig.get().ideologyProclaimCost;
        if (cost > 0 && c.balance < cost) return error("message.politicsmod.realm.no_funds", cost);
        c.balance -= cost;
        c.ideologyProclaimedCycle = mgr.getCycleCount();
        Realm.shock(mgr, c, none ? -10 : -20);
        setOfficial(mgr, c, none ? "" : i.id());
        if (none) {
            mgr.postNews("news.politicsmod.ideology_abandoned", List.of(c.getName()), c.getName());
            return ok("message.politicsmod.ideology.abandoned");
        }
        mgr.postNews("news.politicsmod.ideology_proclaimed", List.of(c.getName()), c.getName(), tr(i));
        Notify.members(c, Component.translatable("message.politicsmod.ideology.proclaimed",
                Component.translatable(i.name())).withStyle(ChatFormatting.GOLD));
        return ok("message.politicsmod.ideology.proclaim_done", cost);
    }

    // ── Parties ──────────────────────────────────────────────────────────

    private static Country countryOf(PoliticsManager mgr, UUID player) {
        String name = mgr.getPlayerCountry(player);
        return name == null ? null : mgr.getCountry(name);
    }

    public static Realm.Result createParty(PoliticsManager mgr, ServerPlayer player, String ideology, String rawName) {
        if (!Ideologies.enabled()) return error("message.politicsmod.ideology.disabled");
        PoliticsConfig cfg = PoliticsConfig.get();
        Country c = countryOf(mgr, player.getUUID());
        if (c == null) return error("message.politicsmod.party.no_country");
        Ideology i = Ideologies.get(ideology);
        if (i == null) return error("message.politicsmod.ideology.unknown", ideology);
        String name = rawName.strip().replaceAll("\\s+", " ");
        if (name.isEmpty() || name.length() > MAX_PARTY_NAME || name.contains("§") || name.startsWith("#")) {
            return error("message.politicsmod.party.bad_name", MAX_PARTY_NAME);
        }
        if (c.partyOf(player.getUUID()) != null) return error("message.politicsmod.party.already_member");
        if (c.party(name) != null) return error("message.politicsmod.party.exists", name);
        if (c.parties.size() >= cfg.maxPartiesPerCountry) return error("message.politicsmod.party.limit", cfg.maxPartiesPerCountry);
        int cost = Math.max(0, cfg.partyCreationCost);
        if (cost > 0) {
            // The fee goes to the treasury
            if (WalletService.donate(mgr, player.getUUID(), c, cost) != WalletService.Result.OK) {
                return error("message.politicsmod.party.no_funds", cost);
            }
        }
        c.parties.add(new Party(name, i.id(), player.getUUID()));
        mgr.postNews("news.politicsmod.party_founded", List.of(c.getName()), name, c.getName(), tr(i));
        mgr.setDirty();
        return ok("message.politicsmod.party.created", name, cost);
    }

    public static Realm.Result joinParty(PoliticsManager mgr, ServerPlayer player, String name) {
        if (!Ideologies.enabled()) return error("message.politicsmod.ideology.disabled");
        Country c = countryOf(mgr, player.getUUID());
        if (c == null) return error("message.politicsmod.party.no_country");
        Party p = c.party(name);
        if (p == null) return error("message.politicsmod.party.not_found", name);
        if (c.partyOf(player.getUUID()) != null) return error("message.politicsmod.party.already_member");
        p.members.add(player.getUUID());
        mgr.setDirty();
        return ok("message.politicsmod.party.joined", p.name);
    }

    public static Realm.Result leaveParty(PoliticsManager mgr, ServerPlayer player) {
        Country c = countryOf(mgr, player.getUUID());
        Party p = c == null ? null : c.partyOf(player.getUUID());
        if (p == null) return error("message.politicsmod.party.not_member");
        c.leaveParty(player.getUUID());
        mgr.setDirty();
        return ok("message.politicsmod.party.left", p.name);
    }

    /** The party leader dissolves their own party (name null); the country leader may dissolve any. */
    public static Realm.Result disbandParty(PoliticsManager mgr, ServerPlayer player, String name) {
        Country c = countryOf(mgr, player.getUUID());
        if (c == null) return error("message.politicsmod.party.no_country");
        Party p = name == null ? c.partyOf(player.getUUID()) : c.party(name);
        if (p == null) {
            return name == null ? error("message.politicsmod.party.not_member") : error("message.politicsmod.party.not_found", name);
        }
        if (!p.leader.equals(player.getUUID()) && c.getRole(player.getUUID()) != CountryRole.LEADER) {
            return error("message.politicsmod.party.leader_only");
        }
        c.parties.remove(p);
        mgr.postNews("news.politicsmod.party_disbanded", List.of(c.getName()), p.name, c.getName());
        mgr.setDirty();
        return ok("message.politicsmod.party.disbanded", p.name);
    }

    public static Realm.Result kickFromParty(PoliticsManager mgr, ServerPlayer player, UUID target, String targetName) {
        Country c = countryOf(mgr, player.getUUID());
        Party p = c == null ? null : c.partyOf(player.getUUID());
        if (p == null) return error("message.politicsmod.party.not_member");
        if (!p.leader.equals(player.getUUID())) return error("message.politicsmod.party.leader_only");
        if (target.equals(player.getUUID()) || !p.members.contains(target)) {
            return error("message.politicsmod.party.not_in_party", targetName);
        }
        p.members.remove(target);
        mgr.setDirty();
        return ok("message.politicsmod.party.kicked", targetName, p.name);
    }

    /** Votes each party's candidates got, remembered for the parties list. */
    public static void tallyParties(Country c, Election e) {
        for (Party p : c.parties) {
            int votes = 0;
            boolean ran = false;
            for (UUID candidate : e.candidates.keySet()) {
                if (!p.members.contains(candidate)) continue;
                ran = true;
                votes += e.votesFor(candidate);
            }
            if (ran) p.lastVotes = votes;
        }
    }
}
