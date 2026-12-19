package net.krona.politicsmod.honors;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Orders a country has founded and the awards it has given (0.5.3). */
public final class CountryHonors {

    /** @param id lowercase key used in commands; name as the leader wrote it; color RGB */
    public record Order(String id, String name, int color) {
    }

    /** One award: who got which order, why, and when (epoch millis). */
    public record Award(String order, UUID player, String playerName, String reason, long time) {
    }

    public final List<Order> orders = new ArrayList<>();
    public final List<Award> awards = new ArrayList<>();

    public Order order(String id) {
        for (Order o : orders) if (o.id().equalsIgnoreCase(id) || o.name().equalsIgnoreCase(id)) return o;
        return null;
    }

    public List<Award> of(UUID player) {
        List<Award> out = new ArrayList<>();
        for (Award a : awards) if (a.player().equals(player)) out.add(a);
        return out;
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        ListTag o = new ListTag();
        for (Order order : orders) {
            CompoundTag c = new CompoundTag();
            c.putString("id", order.id());
            c.putString("name", order.name());
            c.putInt("color", order.color());
            o.add(c);
        }
        t.put("orders", o);
        ListTag a = new ListTag();
        for (Award award : awards) {
            CompoundTag c = new CompoundTag();
            c.putString("order", award.order());
            c.putUUID("player", award.player());
            c.putString("name", award.playerName());
            c.putString("reason", award.reason());
            c.putLong("time", award.time());
            a.add(c);
        }
        t.put("awards", a);
        return t;
    }

    public static CountryHonors load(CompoundTag t) {
        CountryHonors h = new CountryHonors();
        ListTag o = t.getList("orders", Tag.TAG_COMPOUND);
        for (int i = 0; i < o.size(); i++) {
            CompoundTag c = o.getCompound(i);
            h.orders.add(new Order(c.getString("id"), c.getString("name"), c.getInt("color")));
        }
        ListTag a = t.getList("awards", Tag.TAG_COMPOUND);
        for (int i = 0; i < a.size(); i++) {
            CompoundTag c = a.getCompound(i);
            if (!c.hasUUID("player")) continue;
            h.awards.add(new Award(c.getString("order"), c.getUUID("player"), c.getString("name"), c.getString("reason"),
                    c.getLong("time")));
        }
        return h;
    }
}
