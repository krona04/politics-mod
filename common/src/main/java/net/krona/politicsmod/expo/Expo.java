package net.krona.politicsmod.expo;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** The state of the World Expo on the server (0.5.3); see {@link ExpoService}. */
public final class Expo {

    public boolean open = false;
    /** Cycle the running expo ends, or the next one opens. */
    public long endCycle = 0, nextCycle = 0;
    /** Country that hosts it: the winner of the last expo, "" for the first. */
    public String host = "";
    public String lastWinner = "";
    /** Country -> item id -> points of that exhibit. */
    public final Map<String, Map<String, Integer>> exhibits = new HashMap<>();
    /** Player -> country they vote for. */
    public final Map<UUID, String> votes = new HashMap<>();

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putBoolean("open", open);
        t.putLong("endCycle", endCycle);
        t.putLong("nextCycle", nextCycle);
        t.putString("host", host);
        t.putString("lastWinner", lastWinner);
        CompoundTag ex = new CompoundTag();
        for (Map.Entry<String, Map<String, Integer>> e : exhibits.entrySet()) {
            CompoundTag items = new CompoundTag();
            for (Map.Entry<String, Integer> i : e.getValue().entrySet()) items.putInt(i.getKey(), i.getValue());
            ex.put(e.getKey(), items);
        }
        t.put("exhibits", ex);
        ListTag v = new ListTag();
        for (Map.Entry<UUID, String> e : votes.entrySet()) {
            CompoundTag c = new CompoundTag();
            c.putUUID("player", e.getKey());
            c.putString("country", e.getValue());
            v.add(c);
        }
        t.put("votes", v);
        return t;
    }

    public static Expo load(CompoundTag t) {
        Expo x = new Expo();
        if (t.isEmpty()) return x;
        x.open = t.getBoolean("open");
        x.endCycle = t.getLong("endCycle");
        x.nextCycle = t.getLong("nextCycle");
        x.host = t.getString("host");
        x.lastWinner = t.getString("lastWinner");
        CompoundTag ex = t.getCompound("exhibits");
        for (String country : ex.getAllKeys()) {
            CompoundTag items = ex.getCompound(country);
            Map<String, Integer> map = new LinkedHashMap<>();
            for (String id : items.getAllKeys()) map.put(id, items.getInt(id));
            x.exhibits.put(country, map);
        }
        ListTag v = t.getList("votes", Tag.TAG_COMPOUND);
        for (int i = 0; i < v.size(); i++) {
            CompoundTag c = v.getCompound(i);
            if (c.hasUUID("player")) x.votes.put(c.getUUID("player"), c.getString("country"));
        }
        return x;
    }
}
