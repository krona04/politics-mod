package net.krona.politicsmod.ideology;

import net.minecraft.nbt.CompoundTag;

/** A player's political views: the position from the test, or an ideology picked by hand. */
public final class PersonViews {
    public float[] position = Views.zero();
    /** Ideology picked by hand, "" when the position comes from the test. */
    public String chosen = "";
    /** Economy cycle of the last test or choice, for the cooldown. */
    public long changedCycle = -1_000_000L;

    /** The player's ideology: the picked one, otherwise the closest to the test position. */
    public Ideology ideology() {
        Ideology picked = Ideologies.get(chosen);
        return picked != null ? picked : Ideologies.nearest(position);
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        Views.save(t, "position", position);
        t.putString("chosen", chosen);
        t.putLong("changed", changedCycle);
        return t;
    }

    public static PersonViews load(CompoundTag t) {
        PersonViews v = new PersonViews();
        v.position = Views.load(t, "position");
        v.chosen = t.getString("chosen");
        if (t.contains("changed")) v.changedCycle = t.getLong("changed");
        return v;
    }
}
