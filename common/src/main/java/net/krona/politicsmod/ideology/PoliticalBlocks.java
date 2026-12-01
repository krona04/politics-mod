package net.krona.politicsmod.ideology;

import net.krona.politicsmod.PoliticsManager;
import net.krona.politicsmod.block.entity.MonumentEntity;
import net.krona.politicsmod.config.PoliticsConfig;
import net.krona.politicsmod.politics.Country;
import net.krona.politicsmod.realm.Breakdown;
import net.krona.politicsmod.realm.Realm;
import net.krona.politicsmod.villagers.VillagerCitizen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Effects of the political blocks (0.5.2), every economy cycle:
 * - party headquarters: villagers of its city drift toward the party's ideology;
 * - printing press: costs the treasury; villagers of its city drift toward the country's ideology, and their
 *   disagreement makes the city half as restless;
 * - tribune: legitimacy for each city that has one;
 * - monument (one per city): prestige, villagers drift toward the official ideology; it shows the ideology's colour.
 */
public final class PoliticalBlocks {

    public static final String PRESS = "press", TRIBUNE = "tribune", MONUMENT = "monument", HQ = "hq:";
    /** Share of the way villagers move each cycle, percent. */
    public static final float HQ_SWAY = 1f, PRESS_SWAY = 2f, MONUMENT_SWAY = 0.5f;
    /** Legitimacy per city with a tribune, tenths per cycle, and the most cities that count. */
    public static final int TRIBUNE_LEGITIMACY = 1, MAX_TRIBUNE_CITIES = 5;
    /** Prestige per city with a monument, tenths per cycle, and the most cities that count. */
    public static final int MONUMENT_PRESTIGE = 1, MAX_MONUMENT_CITIES = 5;

    private PoliticalBlocks() {
    }

    /** The city of a block that still stands on this country's land, or null. */
    public static String cityOf(PoliticsManager mgr, Country c, long pos) {
        ChunkPos chunk = new ChunkPos(BlockPos.of(pos));
        if (!c.getName().equals(mgr.getCountryNameAt(chunk))) return null;
        return mgr.getCityAt(chunk);
    }

    /** Cities of the country that have a block of this kind. */
    public static Set<String> cities(PoliticsManager mgr, Country c, String kind) {
        Set<String> out = new HashSet<>();
        for (Map.Entry<Long, String> e : c.politicalBlocks.entrySet()) {
            if (!e.getValue().equals(kind)) continue;
            String city = cityOf(mgr, c, e.getKey());
            if (city != null) out.add(city);
        }
        return out;
    }

    /** Whether the party already has headquarters in this city. */
    public static boolean hasHq(PoliticsManager mgr, Country c, String party, String city) {
        for (Map.Entry<Long, String> e : c.politicalBlocks.entrySet()) {
            if (e.getValue().equals(HQ + party) && city.equals(cityOf(mgr, c, e.getKey()))) return true;
        }
        return false;
    }

    /** Villagers of one city move a share (percent) of the way toward a position. */
    private static void swayCity(Country c, String city, float[] target, float percent) {
        for (VillagerCitizen v : c.villagers.values()) {
            if (!v.city.equals(city)) continue;
            float[] views = IdeologyService.views(v);
            for (int a = 0; a < Axis.COUNT; a++) views[a] = Views.clamp(views[a] + (target[a] - views[a]) * percent / 100f);
        }
    }

    public static void cycle(PoliticsManager mgr, ServerLevel level, Country c) {
        c.pressCities.clear();
        c.tribuneCities = 0;
        if (c.politicalBlocks.isEmpty()) return;
        int cost = Math.max(0, PoliticsConfig.get().printingPressCost);
        float[] stance = IdeologyService.stance(c);
        Ideology official = Ideologies.get(c.officialIdeology);
        Set<String> monumentCities = new HashSet<>();
        Set<Long> working = new HashSet<>();
        for (Map.Entry<Long, String> e : c.politicalBlocks.entrySet()) {
            String city = cityOf(mgr, c, e.getKey());
            if (city == null) continue;
            String kind = e.getValue();
            if (kind.startsWith(HQ)) {
                Party party = c.party(kind.substring(HQ.length()));
                Ideology i = party == null ? null : Ideologies.get(party.ideology);
                if (i != null) swayCity(c, city, i.position(), HQ_SWAY);
            } else if (kind.equals(PRESS)) {
                // One press per city does the work; a second one costs nothing and does nothing more
                if (c.pressCities.contains(city) || stance == null || c.balance < cost) continue;
                c.balance -= cost;
                c.pressCities.add(city);
                working.add(e.getKey());
                swayCity(c, city, stance, PRESS_SWAY);
            } else if (kind.equals(MONUMENT)) {
                if (!monumentCities.add(city)) continue;
                if (official != null) swayCity(c, city, official.position(), MONUMENT_SWAY);
            }
        }
        c.tribuneCities = Math.min(MAX_TRIBUNE_CITIES, cities(mgr, c, TRIBUNE).size());
        int counted = Math.min(MAX_MONUMENT_CITIES, monumentCities.size());
        if (counted > 0) Realm.addPrestige(c, counted * MONUMENT_PRESTIGE / 10f);
        refreshMonuments(mgr, level, c);
        // Working presses move on the clients
        for (Map.Entry<Long, String> e : c.politicalBlocks.entrySet()) {
            if (!e.getValue().equals(PRESS)) continue;
            BlockPos pos = BlockPos.of(e.getKey());
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof net.krona.politicsmod.block.entity.PrintingPressEntity p) {
                p.setActive(working.contains(e.getKey()));
            }
        }
    }

    /**
     * A press set up between two cycles starts at once: it pays for the current cycle and moves, instead of standing
     * still until the next cycle. A city with a working press already keeps just that one.
     */
    public static void startPress(PoliticsManager mgr, ServerLevel level, Country c, String city, BlockPos pos) {
        if (c.pressCities.contains(city)) return;
        float[] stance = IdeologyService.stance(c);
        int cost = Math.max(0, PoliticsConfig.get().printingPressCost);
        if (stance == null || c.balance < cost) return;
        c.balance -= cost;
        c.pressCities.add(city);
        swayCity(c, city, stance, PRESS_SWAY);
        mgr.setDirty();
        if (level.getBlockEntity(pos) instanceof net.krona.politicsmod.block.entity.PrintingPressEntity p) p.setActive(true);
    }

    /** Monuments take the colour of the country's ideology. */
    public static void refreshMonuments(PoliticsManager mgr, ServerLevel level, Country c) {
        Ideology i = Ideologies.enabled() ? Ideologies.of(c) : null;
        int color = i == null ? MonumentEntity.NO_COLOR : i.color();
        for (Map.Entry<Long, String> e : c.politicalBlocks.entrySet()) {
            if (!e.getValue().equals(MONUMENT)) continue;
            BlockPos pos = BlockPos.of(e.getKey());
            if (!level.isLoaded(pos)) continue;
            if (level.getBlockEntity(pos) instanceof MonumentEntity m) m.setColor(color);
        }
    }

    /** Legitimacy from tribunes, tenths per cycle (cities counted at the last cycle). */
    public static void legitimacy(Country c, Breakdown.Builder b) {
        b.add(c.tribuneCities * TRIBUNE_LEGITIMACY, "ideology.politicsmod.legitimacy.tribunes", String.valueOf(c.tribuneCities));
    }
}
