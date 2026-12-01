package net.krona.politicsmod.ideology;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.architectury.registry.ReloadListenerRegistry;
import net.krona.politicsmod.Politicsmod;
import net.krona.politicsmod.config.PoliticsConfig;
import net.krona.politicsmod.politics.Country;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The ideologies of the world, from datapacks, and which of them a person or a country holds.
 *
 * Two modes (config ideologyMode): classic — a dozen ideologies with fixed effects, and a position takes the closest;
 * dynamic — many zones on the axes, a position takes the name of its zone and the effects follow the position itself.
 */
public final class Ideologies {

    private static Map<String, Ideology> classic = Map.of(), zones = Map.of();
    private static List<Ideology> classicOrdered = List.of(), zonesOrdered = List.of();

    private Ideologies() {
    }

    public static boolean enabled() {
        return PoliticsConfig.get().ideologiesEnabled && !all().isEmpty();
    }

    /** Whether the dynamic mode is in play (configured, and its zones loaded). */
    public static boolean dynamic() {
        return PoliticsConfig.get().isDynamicIdeologies() && !zones.isEmpty();
    }

    /** The ideologies of the current mode: the classic ones or the zones. */
    public static List<Ideology> all() {
        return dynamic() ? zonesOrdered : classicOrdered;
    }

    public static Ideology get(String id) {
        if (id == null || id.isEmpty()) return null;
        return (dynamic() ? zones : classic).get(id.contains(":") ? id : Politicsmod.MODID + ":" + id);
    }

    /** The zone of a position in the dynamic mode, or null when no zone contains it. */
    public static Ideology zoneAt(float[] position) {
        return Zones.pick(zonesOrdered, Ideology::min, Ideology::max, Ideology::fallback, Views.round(position));
    }

    /** The ideology of a person's position (dynamic: its zone; classic: the closest), or null when there are none. */
    public static Ideology nearest(float[] position) {
        if (dynamic()) {
            Ideology zone = zoneAt(position);
            if (zone != null) return zone;
        }
        Ideology best = null;
        float bestDistance = Float.MAX_VALUE;
        for (Ideology i : all()) {
            float d = Views.distance(position, i.position());
            if (d < bestDistance) {
                best = i;
                bestDistance = d;
            }
        }
        return best;
    }

    /** Whether a country meets the requirements (rank, flag) of an ideology. */
    public static boolean open(Country c, Ideology i, long cycle) {
        return c.statecraft.rank >= i.minRank() && (i.flag().isEmpty() || c.statecraft.hasFlag(i.flag(), cycle));
    }

    /**
     * The ideology of a country: the one its leader proclaimed, otherwise the closest to its position among those it
     * qualifies for. The cached value is refreshed by IdeologyService every cycle and after proclaiming.
     */
    public static Ideology of(Country c) {
        if (!enabled()) return null;
        Ideology official = get(c.officialIdeology);
        if (official != null) return official;
        // A new country (or one whose ideology a datapack removed) is named without waiting for the next cycle
        if (get(c.ideology) == null) refresh(c, 0);
        return get(c.ideology);
    }

    /** Works out the closest ideology a country qualifies for and caches it in Country.ideology. */
    public static void refresh(Country c, long cycle) {
        if (dynamic()) {
            Ideology zone = nearest(c.axes);
            c.ideology = zone == null ? "" : zone.id();
            return;
        }
        Ideology best = null;
        float bestDistance = Float.MAX_VALUE;
        for (Ideology i : classicOrdered) {
            if (!open(c, i, cycle)) continue;
            float d = Views.distance(c.axes, i.position());
            if (d < bestDistance) {
                best = i;
                bestDistance = d;
            }
        }
        c.ideology = best == null ? "" : best.id();
    }

    // ── Loading ──────────────────────────────────────────────────────────

    public static void register() {
        ReloadListenerRegistry.register(PackType.SERVER_DATA, new Loader(false),
                ResourceLocation.fromNamespaceAndPath(Politicsmod.MODID, "ideologies"));
        ReloadListenerRegistry.register(PackType.SERVER_DATA, new Loader(true),
                ResourceLocation.fromNamespaceAndPath(Politicsmod.MODID, "ideology_zones"));
    }

    private static final class Loader extends SimpleJsonResourceReloadListener {
        private final boolean zoneFiles;

        Loader(boolean zoneFiles) {
            super(new Gson(), zoneFiles ? "politicsmod/ideology_zones" : "politicsmod/ideologies");
            this.zoneFiles = zoneFiles;
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
            Map<String, Ideology> loaded = new LinkedHashMap<>();
            for (Map.Entry<ResourceLocation, JsonElement> e : files.entrySet()) {
                String id = e.getKey().toString();
                try {
                    JsonObject o = e.getValue().getAsJsonObject();
                    if (o.has("enabled") && !o.get("enabled").getAsBoolean()) continue;
                    loaded.put(id, zoneFiles ? Ideology.parseZone(id, o) : Ideology.parse(id, o));
                } catch (RuntimeException ex) {
                    Politicsmod.LOGGER.error("Skipping ideology {} {}: {}", zoneFiles ? "zone" : "", id, ex.getMessage());
                }
            }
            List<Ideology> list = new ArrayList<>(loaded.values());
            list.sort(Comparator.comparingInt(Ideology::order).thenComparing(Ideology::id));
            if (zoneFiles) {
                zones = Collections.unmodifiableMap(loaded);
                zonesOrdered = Collections.unmodifiableList(list);
                Politicsmod.LOGGER.info("Loaded {} ideology zones", loaded.size());
            } else {
                classic = Collections.unmodifiableMap(loaded);
                classicOrdered = Collections.unmodifiableList(list);
                Politicsmod.LOGGER.info("Loaded {} ideologies", loaded.size());
            }
        }
    }
}
