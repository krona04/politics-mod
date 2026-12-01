package net.krona.politicsmod.ideology;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/** A party of players inside a country. The leader is also a member. */
public final class Party {
    public final String name;
    /** Ideology id the party stands for. */
    public String ideology;
    public UUID leader;
    public final Set<UUID> members = new LinkedHashSet<>();
    /** Votes the party's candidates got in the last election that had one. */
    public int lastVotes = 0;

    public Party(String name, String ideology, UUID leader) {
        this.name = name;
        this.ideology = ideology;
        this.leader = leader;
        this.members.add(leader);
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putString("name", name);
        t.putString("ideology", ideology);
        t.putUUID("leader", leader);
        t.putInt("lastVotes", lastVotes);
        ListTag list = new ListTag();
        for (UUID id : members) {
            CompoundTag m = new CompoundTag();
            m.putUUID("id", id);
            list.add(m);
        }
        t.put("members", list);
        return t;
    }

    /** Null for broken data. */
    public static Party load(CompoundTag t) {
        if (!t.hasUUID("leader")) return null;
        Party p = new Party(t.getString("name"), t.getString("ideology"), t.getUUID("leader"));
        p.lastVotes = t.getInt("lastVotes");
        ListTag list = t.getList("members", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) if (list.getCompound(i).hasUUID("id")) p.members.add(list.getCompound(i).getUUID("id"));
        return p;
    }
}
