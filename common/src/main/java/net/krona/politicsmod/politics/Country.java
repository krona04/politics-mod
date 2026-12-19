package net.krona.politicsmod.politics;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class Country {
    private final String name;
    private final Map<UUID, CountryRole> members = new HashMap<>();
    public final List<Long> taxBlocks = new ArrayList<>();

    // Economy and visuals
    public int balance;
    public String capital = "";
    public String flagUrl = "";

    // Cities
    public final List<String>            cities       = new ArrayList<>();
    public final Map<String, Integer>    cityColors   = new HashMap<>();

    // City treasuries and autonomy
    public final Map<String, Integer>    cityBalances = new HashMap<>();
    public final Map<String, UUID>       cityMayors   = new HashMap<>();
    public int federalTaxRate = 15; // % of city income -> federal treasury

    // Salaries paid from the treasury every economy cycle, and the income tax taken from them
    public final Map<UUID, Integer> salaries = new HashMap<>();
    public int incomeTaxRate = net.krona.politicsmod.config.PoliticsConfig.get().defaultIncomeTaxPercent;

    // Protection flag overrides: country-wide and per city (missing = inherit)
    public final Map<net.krona.politicsmod.protection.ProtectionFlag, Boolean> flags =
            new java.util.EnumMap<>(net.krona.politicsmod.protection.ProtectionFlag.class);
    public final Map<String, Map<net.krona.politicsmod.protection.ProtectionFlag, Boolean>> cityFlags = new HashMap<>();

    // Laws in force and when they last changed (ms)
    public final java.util.Set<Law> laws = java.util.EnumSet.noneOf(Law.class);
    public long lawChangedAt = 0L;

    // Elections: the running one, citizens asking for a new leader, and when the last one ended (ms)
    public Election election = null;
    public final java.util.Set<UUID> petition = new java.util.HashSet<>();
    public long lastElectionAt = 0L;

    /** Set by the economy cycle, so going bankrupt and recovering are announced once. */
    public boolean bankrupt = false;

    // Realm (0.5): how stable, recognised and respected the country is
    /** −3…+3. */
    public int stability = net.krona.politicsmod.config.PoliticsConfig.get().startingStability;
    /** Points toward the next stability level up (positive) or down (negative). */
    public int stabilityProgress = 0;
    /** 0–100: how much the citizens accept the leader. */
    public float legitimacy = 50f;
    /** −100…100: the weight of the country in the world. */
    public float prestige = 0f;
    /** Development levels bought for each city. */
    public final Map<String, Integer> cityDevelopment = new HashMap<>();
    /** Modifiers stored for a while (lost wars, server events). */
    public final List<net.krona.politicsmod.realm.TimedModifier> modifiers = new ArrayList<>();
    /** When the leader last restored order (ms). */
    public long stabilizedAt = 0L;
    /** Cities already announced as close to rebellion; not saved, so a restart may announce them again. */
    public final java.util.Set<String> restlessCities = new java.util.HashSet<>();
    /** Modifiers of one city (events): UNREST in points, TAX_INCOME in percent. */
    public final Map<String, List<net.krona.politicsmod.realm.TimedModifier>> cityModifiers = new HashMap<>();

    // Statecraft (0.5.1): rank, events, decisions, goals
    public net.krona.politicsmod.statecraft.CountryStatecraft statecraft = new net.krona.politicsmod.statecraft.CountryStatecraft();
    /** Orders and awards (0.5.3). */
    public net.krona.politicsmod.honors.CountryHonors honors = new net.krona.politicsmod.honors.CountryHonors();
    /** The country's motto, "" for none (0.5.3). */
    public String motto = "";
    /** Economy cycle the country was founded in; -1 for countries from before 0.5.1. */
    public long foundedCycle = -1;

    // Villagers living in the cities (0.5.1)
    public final Map<UUID, net.krona.politicsmod.villagers.VillagerCitizen> villagers = new HashMap<>();
    /** City -> the villager elected its mayor. A city has either a player mayor (cityMayors) or a villager one. */
    public final Map<String, net.krona.politicsmod.villagers.VillagerMayor> villagerMayors = new HashMap<>();

    // Ideologies (0.5.2)
    /** Position on the four axes, in net.krona.politicsmod.ideology.Axis order. */
    public float[] axes = net.krona.politicsmod.ideology.Views.zero();
    /** The ideology closest to the position; refreshed by IdeologyService. */
    public String ideology = "";
    /** Ideology the leader proclaimed, "" for none. */
    public String officialIdeology = "";
    /** Economy cycle of the last proclamation, for the cooldown. */
    public long ideologyProclaimedCycle = -1_000_000L;
    /** Percent of citizens with views who agree with the ideology; -1 when too few have views. */
    public int ideologyAgreement = -1;
    public final List<net.krona.politicsmod.ideology.Party> parties = new ArrayList<>();

    /** The party of that name (case doesn't matter), or null. */
    public net.krona.politicsmod.ideology.Party party(String name) {
        for (net.krona.politicsmod.ideology.Party p : parties) if (p.name.equalsIgnoreCase(name)) return p;
        return null;
    }

    /** The party the player belongs to, or null. */
    public net.krona.politicsmod.ideology.Party partyOf(UUID player) {
        for (net.krona.politicsmod.ideology.Party p : parties) if (p.members.contains(player)) return p;
        return null;
    }

    /** Takes a player out of their party; the oldest member becomes its leader, an empty party is gone. */
    public void leaveParty(UUID player) {
        for (java.util.Iterator<net.krona.politicsmod.ideology.Party> it = parties.iterator(); it.hasNext(); ) {
            net.krona.politicsmod.ideology.Party p = it.next();
            if (!p.members.remove(player)) continue;
            if (p.members.isEmpty()) it.remove();
            else if (p.leader.equals(player)) p.leader = p.members.iterator().next();
        }
    }

    /** Villagers living in a city. */
    public int villagersIn(String city) {
        int n = 0;
        for (net.krona.politicsmod.villagers.VillagerCitizen v : villagers.values()) if (v.city.equals(city)) n++;
        return n;
    }

    // Infrastructure blocks
    public final List<Long>           embassyBlocks = new ArrayList<>();
    public final java.util.Map<Long, String> embassyLinks  = new java.util.HashMap<>();
    public final List<Long>           radarBlocks   = new ArrayList<>();
    public final List<Long>           vaultBlocks   = new ArrayList<>();
    /**
     * Political blocks of 0.5.2 by position: "press", "tribune", "monument" or "hq:" + party name.
     * See ideology/PoliticalBlocks.
     */
    public final java.util.Map<Long, String> politicalBlocks = new java.util.LinkedHashMap<>();
    /** Cities whose printing press was paid for in the last cycle (not saved). */
    public final java.util.Set<String> pressCities = new java.util.HashSet<>();
    /** Cities with a tribune at the last cycle, counted for legitimacy (not saved). */
    public int tribuneCities;

    public Country(String name, UUID founder) {
        this.name = name;
        this.balance = net.krona.politicsmod.config.PoliticsConfig.get().startingTreasury;
        if (founder != null) this.members.put(founder, CountryRole.LEADER);
    }

    public String getName() { return name; }

    public boolean hasLaw(Law law) { return laws.contains(law); }

    public boolean isBankrupt() { return balance < 0; }

    /** The member who leads the country, or null. */
    public UUID getLeader() {
        for (Map.Entry<UUID, CountryRole> e : members.entrySet()) if (e.getValue() == CountryRole.LEADER) return e.getKey();
        return null;
    }

    /** A stable colour for maps, picked from the name so every country looks different. */
    public static int mapColor(String name) {
        float hue = (name.hashCode() & 0xFFFF) / 65536f;
        return net.minecraft.util.Mth.hsvToRgb(hue, 0.65f, 0.9f) & 0xFFFFFF;
    }

    public void setRole(UUID player, CountryRole role) {
        if (role == CountryRole.GUEST) {
            members.remove(player);
            salaries.remove(player);
            petition.remove(player);
            cityMayors.values().removeIf(player::equals);
            leaveParty(player);
        } else {
            members.put(player, role);
        }
    }
    public CountryRole getRole(UUID player) { return members.getOrDefault(player, CountryRole.GUEST); }
    public Map<UUID, CountryRole> getMembers() { return members; }

    // ── NBT SAVE ─────────────────────────────────────────────────────────

    public CompoundTag save(CompoundTag tag) {
        tag.putString("name", this.name);
        tag.putInt("balance", this.balance);
        tag.putString("capital", this.capital != null ? this.capital : "");
        tag.putString("flagUrl", this.flagUrl != null ? this.flagUrl : "");
        tag.putInt("federalTaxRate", this.federalTaxRate);
        tag.putInt("incomeTaxRate", this.incomeTaxRate);

        ListTag salaryList = new ListTag();
        for (Map.Entry<UUID, Integer> e : salaries.entrySet()) {
            CompoundTag st = new CompoundTag();
            st.putUUID("player", e.getKey());
            st.putInt("amount", e.getValue());
            salaryList.add(st);
        }
        tag.put("salaries", salaryList);

        // Members
        ListTag membersList = new ListTag();
        for (Map.Entry<UUID, CountryRole> e : members.entrySet()) {
            CompoundTag m = new CompoundTag();
            m.putUUID("UUID", e.getKey());
            m.putString("Role", e.getValue().name());
            membersList.add(m);
        }
        tag.put("Members", membersList);

        // Cities (name + color)
        ListTag citiesTag = new ListTag();
        for (String city : cities) {
            CompoundTag ct = new CompoundTag();
            ct.putString("n", city);
            if (cityColors.containsKey(city)) ct.putInt("color", cityColors.get(city));
            citiesTag.add(ct);
        }
        tag.put("cities", citiesTag);

        // TaxBlocks
        ListTag taxList = new ListTag();
        for (Long pos : taxBlocks) {
            CompoundTag pt = new CompoundTag();
            pt.putLong("pos", pos);
            taxList.add(pt);
        }
        tag.put("taxBlocks", taxList);

        // City treasuries
        CompoundTag balTag = new CompoundTag();
        for (Map.Entry<String, Integer> e : cityBalances.entrySet()) balTag.putInt(e.getKey(), e.getValue());
        tag.put("cityBalances", balTag);

        // City mayors
        ListTag mayorList = new ListTag();
        for (Map.Entry<String, UUID> e : cityMayors.entrySet()) {
            CompoundTag mt = new CompoundTag();
            mt.putString("city", e.getKey());
            mt.putUUID("mayor", e.getValue());
            mayorList.add(mt);
        }
        tag.put("cityMayors", mayorList);

        // Embassy blocks + links
        ListTag embassyList = new ListTag();
        for (Long pos : embassyBlocks) {
            CompoundTag pt = new CompoundTag();
            pt.putLong("pos", pos);
            String link = embassyLinks.get(pos);
            if (link != null) pt.putString("link", link);
            embassyList.add(pt);
        }
        tag.put("embassyBlocks", embassyList);

        // Radar blocks
        ListTag radarList = new ListTag();
        for (Long pos : radarBlocks) { CompoundTag pt = new CompoundTag(); pt.putLong("pos", pos); radarList.add(pt); }
        tag.put("radarBlocks", radarList);

        ListTag politicalList = new ListTag();
        for (java.util.Map.Entry<Long, String> e : politicalBlocks.entrySet()) {
            CompoundTag pt = new CompoundTag();
            pt.putLong("pos", e.getKey());
            pt.putString("kind", e.getValue());
            politicalList.add(pt);
        }
        tag.put("politicalBlocks", politicalList);

        // Vault blocks
        ListTag vaultList = new ListTag();
        for (Long pos : vaultBlocks) { CompoundTag pt = new CompoundTag(); pt.putLong("pos", pos); vaultList.add(pt); }
        tag.put("vaultBlocks", vaultList);

        // Laws
        ListTag lawList = new ListTag();
        for (Law law : laws) lawList.add(net.minecraft.nbt.StringTag.valueOf(law.key()));
        tag.put("laws", lawList);
        tag.putLong("lawChangedAt", lawChangedAt);

        // Elections
        if (election != null) tag.put("election", election.save());
        ListTag petitionList = new ListTag();
        for (UUID id : petition) {
            CompoundTag pt = new CompoundTag();
            pt.putUUID("id", id);
            petitionList.add(pt);
        }
        tag.put("petition", petitionList);
        tag.putLong("lastElectionAt", lastElectionAt);
        tag.putBoolean("bankrupt", bankrupt);

        // Realm
        tag.putInt("stability", stability);
        tag.putInt("stabilityProgress", stabilityProgress);
        tag.putFloat("legitimacy", legitimacy);
        tag.putFloat("prestige", prestige);
        tag.putLong("stabilizedAt", stabilizedAt);
        CompoundTag devTag = new CompoundTag();
        for (Map.Entry<String, Integer> e : cityDevelopment.entrySet()) devTag.putInt(e.getKey(), e.getValue());
        tag.put("cityDevelopment", devTag);
        ListTag modifierList = new ListTag();
        for (net.krona.politicsmod.realm.TimedModifier m : modifiers) modifierList.add(m.save());
        tag.put("modifiers", modifierList);
        CompoundTag cityModTag = new CompoundTag();
        for (Map.Entry<String, List<net.krona.politicsmod.realm.TimedModifier>> e : cityModifiers.entrySet()) {
            if (e.getValue().isEmpty()) continue;
            ListTag list = new ListTag();
            for (net.krona.politicsmod.realm.TimedModifier m : e.getValue()) list.add(m.save());
            cityModTag.put(e.getKey(), list);
        }
        tag.put("cityModifiers", cityModTag);

        // Statecraft and villagers
        tag.put("statecraft", statecraft.save());
        tag.put("honors", honors.save());
        tag.putString("motto", motto);
        tag.putLong("foundedCycle", foundedCycle);
        ListTag villagerList = new ListTag();
        for (net.krona.politicsmod.villagers.VillagerCitizen v : villagers.values()) villagerList.add(v.save());
        tag.put("villagers", villagerList);
        ListTag vMayorList = new ListTag();
        for (Map.Entry<String, net.krona.politicsmod.villagers.VillagerMayor> e : villagerMayors.entrySet()) {
            vMayorList.add(e.getValue().save(e.getKey()));
        }
        tag.put("villagerMayors", vMayorList);

        // Ideologies
        net.krona.politicsmod.ideology.Views.save(tag, "axes", axes);
        tag.putString("ideology", ideology);
        tag.putString("officialIdeology", officialIdeology);
        tag.putLong("ideologyProclaimed", ideologyProclaimedCycle);
        tag.putInt("ideologyAgreement", ideologyAgreement);
        ListTag partyList = new ListTag();
        for (net.krona.politicsmod.ideology.Party p : parties) partyList.add(p.save());
        tag.put("parties", partyList);

        // Protection flags
        tag.put("flags", saveFlags(flags));
        CompoundTag cityFlagTag = new CompoundTag();
        for (Map.Entry<String, Map<net.krona.politicsmod.protection.ProtectionFlag, Boolean>> e : cityFlags.entrySet()) {
            if (!e.getValue().isEmpty()) cityFlagTag.put(e.getKey(), saveFlags(e.getValue()));
        }
        tag.put("cityFlags", cityFlagTag);

        return tag;
    }

    // ── NBT LOAD ─────────────────────────────────────────────────────────

    public static Country load(CompoundTag tag) {
        Country country = new Country(tag.getString("name"), null);

        country.balance       = tag.getInt("balance");
        country.capital       = tag.getString("capital");
        country.flagUrl       = tag.getString("flagUrl");
        country.federalTaxRate = tag.contains("federalTaxRate") ? tag.getInt("federalTaxRate") : 15;
        if (tag.contains("incomeTaxRate")) country.incomeTaxRate = tag.getInt("incomeTaxRate");
        ListTag salaryList = tag.getList("salaries", Tag.TAG_COMPOUND);
        for (int i = 0; i < salaryList.size(); i++) {
            CompoundTag st = salaryList.getCompound(i);
            if (st.hasUUID("player")) country.salaries.put(st.getUUID("player"), st.getInt("amount"));
        }

        // Backward compatibility
        if (tag.hasUUID("owner")) country.members.put(tag.getUUID("owner"), CountryRole.LEADER);

        if (tag.contains("Members")) {
            ListTag ml = tag.getList("Members", Tag.TAG_COMPOUND);
            for (int i = 0; i < ml.size(); i++) {
                CompoundTag m = ml.getCompound(i);
                country.members.put(m.getUUID("UUID"), CountryRole.valueOf(m.getString("Role")));
            }
        }

        ListTag cl = tag.getList("cities", Tag.TAG_COMPOUND);
        for (int i = 0; i < cl.size(); i++) {
            CompoundTag ct = cl.getCompound(i);
            String cityName = ct.getString("n");
            country.cities.add(cityName);
            if (ct.contains("color")) country.cityColors.put(cityName, ct.getInt("color"));
        }

        if (tag.contains("taxBlocks")) {
            ListTag tl = tag.getList("taxBlocks", Tag.TAG_COMPOUND);
            for (int i = 0; i < tl.size(); i++) country.taxBlocks.add(tl.getCompound(i).getLong("pos"));
        }

        if (tag.contains("cityBalances")) {
            CompoundTag bt = tag.getCompound("cityBalances");
            for (String key : bt.getAllKeys()) country.cityBalances.put(key, bt.getInt(key));
        }

        if (tag.contains("cityMayors")) {
            ListTag ml = tag.getList("cityMayors", Tag.TAG_COMPOUND);
            for (int i = 0; i < ml.size(); i++) {
                CompoundTag mt = ml.getCompound(i);
                country.cityMayors.put(mt.getString("city"), mt.getUUID("mayor"));
            }
        }

        if (tag.contains("embassyBlocks")) {
            ListTag el = tag.getList("embassyBlocks", Tag.TAG_COMPOUND);
            for (int i = 0; i < el.size(); i++) {
                CompoundTag pt = el.getCompound(i);
                long pos = pt.getLong("pos");
                country.embassyBlocks.add(pos);
                if (pt.contains("link")) country.embassyLinks.put(pos, pt.getString("link"));
            }
        }
        if (tag.contains("radarBlocks")) {
            ListTag rl = tag.getList("radarBlocks", Tag.TAG_COMPOUND);
            for (int i = 0; i < rl.size(); i++) country.radarBlocks.add(rl.getCompound(i).getLong("pos"));
        }
        if (tag.contains("politicalBlocks")) {
            ListTag pl = tag.getList("politicalBlocks", Tag.TAG_COMPOUND);
            for (int i = 0; i < pl.size(); i++) country.politicalBlocks.put(pl.getCompound(i).getLong("pos"), pl.getCompound(i).getString("kind"));
        }
        if (tag.contains("vaultBlocks")) {
            ListTag vl = tag.getList("vaultBlocks", Tag.TAG_COMPOUND);
            for (int i = 0; i < vl.size(); i++) country.vaultBlocks.add(vl.getCompound(i).getLong("pos"));
        }

        ListTag lawList = tag.getList("laws", Tag.TAG_STRING);
        for (int i = 0; i < lawList.size(); i++) {
            Law law = Law.byKey(lawList.getString(i));
            if (law != null) country.laws.add(law);
        }
        country.lawChangedAt = tag.getLong("lawChangedAt");
        if (tag.contains("election")) country.election = Election.load(tag.getCompound("election"));
        ListTag petitionList = tag.getList("petition", Tag.TAG_COMPOUND);
        for (int i = 0; i < petitionList.size(); i++) {
            if (petitionList.getCompound(i).hasUUID("id")) country.petition.add(petitionList.getCompound(i).getUUID("id"));
        }
        country.lastElectionAt = tag.getLong("lastElectionAt");
        country.bankrupt = tag.getBoolean("bankrupt");

        // Realm: countries from before 0.5 start where a new one would
        if (tag.contains("stability")) {
            country.stability = Math.max(-3, Math.min(3, tag.getInt("stability")));
            country.stabilityProgress = tag.getInt("stabilityProgress");
            country.legitimacy = tag.getFloat("legitimacy");
            country.prestige = tag.getFloat("prestige");
            country.stabilizedAt = tag.getLong("stabilizedAt");
        }
        CompoundTag devTag = tag.getCompound("cityDevelopment");
        for (String city : devTag.getAllKeys()) country.cityDevelopment.put(city, devTag.getInt(city));
        ListTag modifierList = tag.getList("modifiers", Tag.TAG_COMPOUND);
        for (int i = 0; i < modifierList.size(); i++) {
            net.krona.politicsmod.realm.TimedModifier m = net.krona.politicsmod.realm.TimedModifier.load(modifierList.getCompound(i));
            if (m != null) country.modifiers.add(m);
        }
        CompoundTag cityModTag = tag.getCompound("cityModifiers");
        for (String city : cityModTag.getAllKeys()) {
            ListTag list = cityModTag.getList(city, Tag.TAG_COMPOUND);
            List<net.krona.politicsmod.realm.TimedModifier> mods = new ArrayList<>();
            for (int i = 0; i < list.size(); i++) {
                net.krona.politicsmod.realm.TimedModifier m = net.krona.politicsmod.realm.TimedModifier.load(list.getCompound(i));
                if (m != null) mods.add(m);
            }
            if (!mods.isEmpty()) country.cityModifiers.put(city, mods);
        }

        country.statecraft = net.krona.politicsmod.statecraft.CountryStatecraft.load(tag.getCompound("statecraft"));
        country.honors = net.krona.politicsmod.honors.CountryHonors.load(tag.getCompound("honors"));
        country.motto = tag.getString("motto");
        country.foundedCycle = tag.contains("foundedCycle") ? tag.getLong("foundedCycle") : -1;
        ListTag villagerList = tag.getList("villagers", Tag.TAG_COMPOUND);
        for (int i = 0; i < villagerList.size(); i++) {
            net.krona.politicsmod.villagers.VillagerCitizen v = net.krona.politicsmod.villagers.VillagerCitizen.load(villagerList.getCompound(i));
            if (v != null && country.cities.contains(v.city)) country.villagers.put(v.id, v);
        }
        ListTag vMayorList = tag.getList("villagerMayors", Tag.TAG_COMPOUND);
        for (int i = 0; i < vMayorList.size(); i++) {
            CompoundTag mt = vMayorList.getCompound(i);
            net.krona.politicsmod.villagers.VillagerMayor vm = net.krona.politicsmod.villagers.VillagerMayor.load(mt);
            String city = mt.getString("city");
            if (vm != null && country.cities.contains(city)) country.villagerMayors.put(city, vm);
        }

        country.axes = net.krona.politicsmod.ideology.Views.load(tag, "axes");
        country.ideology = tag.getString("ideology");
        country.officialIdeology = tag.getString("officialIdeology");
        if (tag.contains("ideologyProclaimed")) country.ideologyProclaimedCycle = tag.getLong("ideologyProclaimed");
        if (tag.contains("ideologyAgreement")) country.ideologyAgreement = tag.getInt("ideologyAgreement");
        ListTag partyList = tag.getList("parties", Tag.TAG_COMPOUND);
        for (int i = 0; i < partyList.size(); i++) {
            net.krona.politicsmod.ideology.Party p = net.krona.politicsmod.ideology.Party.load(partyList.getCompound(i));
            if (p != null) country.parties.add(p);
        }

        loadFlags(tag.getCompound("flags"), country.flags);
        CompoundTag cityFlagTag = tag.getCompound("cityFlags");
        for (String city : cityFlagTag.getAllKeys()) {
            Map<net.krona.politicsmod.protection.ProtectionFlag, Boolean> m =
                    new java.util.EnumMap<>(net.krona.politicsmod.protection.ProtectionFlag.class);
            loadFlags(cityFlagTag.getCompound(city), m);
            country.cityFlags.put(city, m);
        }

        return country;
    }

    private static CompoundTag saveFlags(Map<net.krona.politicsmod.protection.ProtectionFlag, Boolean> flags) {
        CompoundTag t = new CompoundTag();
        for (Map.Entry<net.krona.politicsmod.protection.ProtectionFlag, Boolean> e : flags.entrySet()) {
            t.putBoolean(e.getKey().key(), e.getValue());
        }
        return t;
    }

    private static void loadFlags(CompoundTag t, Map<net.krona.politicsmod.protection.ProtectionFlag, Boolean> into) {
        for (String key : t.getAllKeys()) {
            net.krona.politicsmod.protection.ProtectionFlag flag = net.krona.politicsmod.protection.ProtectionFlag.byKey(key);
            if (flag != null) into.put(flag, t.getBoolean(key));
        }
    }
}
