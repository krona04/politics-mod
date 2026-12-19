package net.krona.politicsmod.tech;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.krona.politicsmod.realm.ModifierType;
import net.krona.politicsmod.statecraft.Statecraft;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * One reform of the tree (0.5.3), read from a datapack: data/&lt;namespace&gt;/politicsmod/technologies/*.json.
 * A researched reform gives the country its modifiers for good.
 *
 * @param branch    one of {@link Technologies#BRANCHES} (or a datapack's own branch)
 * @param tier      row in the tree, 1 at the top
 * @param cost      knowledge points it takes
 * @param requires  reforms that must be researched first
 * @param research  percent more knowledge points per cycle
 * @param name      translation key or plain text
 */
public record Technology(String id, String branch, int tier, int order, int cost, List<String> requires,
                         Map<ModifierType, Integer> modifiers, int research, String name, String desc) {

    static Technology parse(String id, JsonObject o) {
        String base = "tech." + Statecraft.namespaced(id);
        if (!o.has("branch")) throw new JsonParseException("A technology needs a 'branch'");
        List<String> requires = new ArrayList<>();
        JsonArray req = o.getAsJsonArray("requires");
        if (req != null) for (JsonElement e : req) requires.add(Statecraft.id(e.getAsString()));
        Map<ModifierType, Integer> modifiers = new EnumMap<>(ModifierType.class);
        JsonObject mods = o.getAsJsonObject("modifiers");
        if (mods != null) {
            for (Map.Entry<String, JsonElement> e : mods.entrySet()) {
                ModifierType type = ModifierType.byKey(e.getKey());
                if (type == null) throw new JsonParseException("Unknown modifier " + e.getKey());
                modifiers.put(type, e.getValue().getAsInt());
            }
        }
        int tier = Math.max(1, o.has("tier") ? o.get("tier").getAsInt() : 1);
        return new Technology(id, o.get("branch").getAsString(), tier, o.has("order") ? o.get("order").getAsInt() : 100,
                Math.max(1, o.has("cost") ? o.get("cost").getAsInt() : 100), Collections.unmodifiableList(requires),
                Collections.unmodifiableMap(modifiers), o.has("research") ? o.get("research").getAsInt() : 0,
                o.has("name") ? o.get("name").getAsString() : base + ".name",
                o.has("description") ? o.get("description").getAsString() : base + ".desc");
    }
}
