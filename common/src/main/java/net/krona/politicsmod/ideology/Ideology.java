package net.krona.politicsmod.ideology;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.krona.politicsmod.politics.Law;
import net.krona.politicsmod.realm.ModifierType;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * A political ideology: a point on the four axes, and what a country that follows it gets. Loaded from datapacks,
 * data/&lt;namespace&gt;/politicsmod/ideologies/*.json.
 *
 * @param color     RGB, for maps and menus
 * @param modifiers modifiers a country of this ideology has (percent; UNREST in points)
 * @param likes     laws that raise legitimacy under this ideology
 * @param dislikes  laws that lower it
 * @param minRank   a country needs this rank for the ideology (0 = any)
 * @param flag      a country needs this statecraft flag for the ideology ("" = none)
 * @param prestige  prestige per economy cycle, in tenths of a point
 * @param min       lower corner of a zone of the dynamic mode, null for an ideology of the classic mode
 * @param max       upper corner of the zone
 * @param fallback  a base zone: only used where no other zone fits
 */
public record Ideology(String id, String name, String desc, int order, int color, float[] position,
                       Map<ModifierType, Integer> modifiers, Set<Law> likes, Set<Law> dislikes, int minRank, String flag,
                       int prestige, int[] min, int[] max, boolean fallback) {

    public boolean isZone() {
        return min != null;
    }

    /**
     * A zone of the dynamic mode, data/&lt;namespace&gt;/politicsmod/ideology_zones/*.json: a range [low, high] for each
     * axis it limits ("economy", "diplomacy", "state", "society"), "fallback" for base zones, optional "color".
     * Its effects are not in the file: they follow the country's position.
     */
    static Ideology parseZone(String id, JsonObject o) {
        String base = "ideology." + id.replace(':', '.').replace('/', '.');
        int[] min = new int[Axis.COUNT], max = new int[Axis.COUNT];
        float[] center = new float[Axis.COUNT];
        for (Axis a : Axis.values()) {
            int lo = Axis.MIN, hi = Axis.MAX;
            if (o.has(a.key())) {
                JsonArray r = o.getAsJsonArray(a.key());
                if (r == null || r.size() != 2) throw new JsonParseException("'" + a.key() + "' needs two numbers: [low, high]");
                lo = Math.max(Axis.MIN, r.get(0).getAsInt());
                hi = Math.min(Axis.MAX, r.get(1).getAsInt());
                if (lo > hi) throw new JsonParseException("'" + a.key() + "': low is above high");
            }
            min[a.ordinal()] = lo;
            max[a.ordinal()] = hi;
            center[a.ordinal()] = (lo + hi) / 2f;
        }
        int color = o.has("color") ? color(o.get("color").getAsString()) : Zones.color(center);
        return new Ideology(id, o.has("name") ? o.get("name").getAsString() : base + ".name",
                o.has("description") ? o.get("description").getAsString() : "",
                o.has("order") ? o.get("order").getAsInt() : 100, color, center, Map.of(), Set.of(), Set.of(), 0, "", 0,
                min, max, o.has("fallback") && o.get("fallback").getAsBoolean());
    }

    private static int color(String raw) {
        String hex = raw.replace("#", "");
        try {
            return Integer.parseInt(hex, 16) & 0xFFFFFF;
        } catch (NumberFormatException e) {
            throw new JsonParseException("Bad color '" + hex + "'");
        }
    }

    static Ideology parse(String id, JsonObject o) {
        String base = "ideology." + id.replace(':', '.').replace('/', '.');
        JsonArray pos = o.getAsJsonArray("position");
        if (pos == null || pos.size() != Axis.COUNT) throw new JsonParseException("'position' needs 4 numbers: economy, diplomacy, state, society");
        float[] position = new float[Axis.COUNT];
        for (int i = 0; i < Axis.COUNT; i++) position[i] = Views.clamp(pos.get(i).getAsFloat());
        int color = o.has("color") ? color(o.get("color").getAsString()) : 0xAAAAAA;
        Map<ModifierType, Integer> modifiers = new EnumMap<>(ModifierType.class);
        if (o.has("modifiers")) {
            for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("modifiers").entrySet()) {
                ModifierType type = ModifierType.byKey(e.getKey());
                if (type == null) throw new JsonParseException("Unknown modifier '" + e.getKey() + "'");
                modifiers.put(type, e.getValue().getAsInt());
            }
        }
        return new Ideology(id, o.has("name") ? o.get("name").getAsString() : base + ".name",
                o.has("description") ? o.get("description").getAsString() : base + ".desc",
                o.has("order") ? o.get("order").getAsInt() : 100, color, position, modifiers, laws(o, "likes"), laws(o, "dislikes"),
                o.has("min_rank") ? o.get("min_rank").getAsInt() : 0, o.has("flag") ? o.get("flag").getAsString() : "",
                o.has("prestige") ? o.get("prestige").getAsInt() : 0, null, null, false);
    }

    private static Set<Law> laws(JsonObject o, String key) {
        Set<Law> set = EnumSet.noneOf(Law.class);
        if (!o.has(key)) return set;
        for (JsonElement e : o.getAsJsonArray(key)) {
            Law law = Law.byKey(e.getAsString());
            if (law == null) throw new JsonParseException("Unknown law '" + e.getAsString() + "'");
            set.add(law);
        }
        return set;
    }
}
