package net.krona.politicsmod.ideology;

import net.krona.politicsmod.politics.Country;
import net.krona.politicsmod.politics.Law;
import net.krona.politicsmod.politics.NewsEntry;
import net.krona.politicsmod.realm.Breakdown;
import net.krona.politicsmod.realm.ModifierType;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What a country's ideology does to it. Classic mode: the fixed table of its ideology. Dynamic mode: each axis adds the
 * effects of its side, the stronger the farther from the centre, and every part remembers which axis it came from.
 *
 * @param source   the classic ideology the table comes from; null in the dynamic mode
 * @param prestige prestige per cycle, tenths
 * @param parts    where each number comes from (dynamic mode only)
 */
public record IdeologyEffects(Ideology source, Map<ModifierType, Integer> modifiers, Set<Law> likes, Set<Law> dislikes,
                              int prestige, List<Part> parts) {

    /**
     * One number of the dynamic table.
     *
     * @param axis  null for the bonus of a balanced course
     * @param value the country's value on that axis
     * @param type  null for prestige (tenths)
     */
    public record Part(Axis axis, int value, ModifierType type, int amount) {
    }

    /** An axis closer to the centre than this gives nothing; at ±100 a side gives its full effect. */
    public static final int THRESHOLD = 20;
    /** Laws are liked or disliked from this far out. */
    public static final int LAW_THRESHOLD = 34;
    /** Bonus of a course with every axis inside THRESHOLD: unrest points. */
    public static final int BALANCE_UNREST = -3;

    private record Side(Axis axis, boolean high, ModifierType type, int full) {
    }

    /** Full effects of each side at ±100; prestige (type null) in tenths. */
    private static final List<Side> SIDES = List.of(
            new Side(Axis.ECONOMY, true, ModifierType.EMBASSY_INCOME, 30),
            new Side(Axis.ECONOMY, true, ModifierType.TAX_INCOME, -10),
            new Side(Axis.ECONOMY, false, ModifierType.TAX_INCOME, 15),
            new Side(Axis.ECONOMY, false, ModifierType.EMBASSY_INCOME, -15),
            new Side(Axis.DIPLOMACY, true, ModifierType.EMBASSY_INCOME, 20),
            new Side(Axis.DIPLOMACY, true, ModifierType.SIEGE_DEFENSE, -20),
            new Side(Axis.DIPLOMACY, false, ModifierType.SIEGE_DEFENSE, 50),
            new Side(Axis.DIPLOMACY, false, ModifierType.EMBASSY_INCOME, -20),
            new Side(Axis.DIPLOMACY, false, null, 2),
            new Side(Axis.STATE, true, ModifierType.UPKEEP, -20),
            new Side(Axis.STATE, true, ModifierType.TAX_INCOME, -10),
            new Side(Axis.STATE, false, ModifierType.SIEGE_DEFENSE, 25),
            new Side(Axis.STATE, false, ModifierType.TAX_INCOME, 10),
            new Side(Axis.STATE, false, ModifierType.UNREST, 5),
            new Side(Axis.SOCIETY, true, ModifierType.UPKEEP, -20),
            new Side(Axis.SOCIETY, true, ModifierType.UNREST, 4),
            new Side(Axis.SOCIETY, false, ModifierType.UNREST, -8),
            new Side(Axis.SOCIETY, false, ModifierType.LAND_PRICE, 10),
            new Side(Axis.SOCIETY, false, null, 3));

    /** The effects on a country, or null when ideologies are off or it has none. */
    public static IdeologyEffects of(Country c) {
        if (!Ideologies.enabled()) return null;
        if (Ideologies.dynamic()) return fromAxes(c.axes);
        Ideology i = Ideologies.of(c);
        return i == null ? null : new IdeologyEffects(i, i.modifiers(), i.likes(), i.dislikes(), i.prestige(), List.of());
    }

    /** The dynamic table of a position. */
    public static IdeologyEffects fromAxes(float[] axes) {
        int[] p = Views.round(axes);
        Map<ModifierType, Integer> modifiers = new EnumMap<>(ModifierType.class);
        List<Part> parts = new ArrayList<>();
        int prestige = 0;
        boolean balanced = true;
        for (Side side : SIDES) {
            int v = p[side.axis.ordinal()];
            if (Math.abs(v) >= THRESHOLD) balanced = false;
            if ((v > 0) != side.high || Math.abs(v) < THRESHOLD) continue;
            int amount = Math.round(side.full * (Math.abs(v) - THRESHOLD) / (float) (Axis.MAX - THRESHOLD));
            if (amount == 0) continue;
            parts.add(new Part(side.axis, v, side.type, amount));
            if (side.type == null) prestige += amount;
            else modifiers.merge(side.type, amount, Integer::sum);
        }
        if (balanced) {
            parts.add(new Part(null, 0, ModifierType.UNREST, BALANCE_UNREST));
            modifiers.merge(ModifierType.UNREST, BALANCE_UNREST, Integer::sum);
        }

        Set<Law> likes = EnumSet.noneOf(Law.class), dislikes = EnumSet.noneOf(Law.class);
        law(p[Axis.ECONOMY.ordinal()], Law.FREE_TRADE, likes, dislikes);
        law(-p[Axis.DIPLOMACY.ordinal()], Law.CLOSED_BORDERS, likes, dislikes);
        law(-p[Axis.STATE.ordinal()], Law.MARTIAL_LAW, likes, dislikes);
        return new IdeologyEffects(null, modifiers, likes, dislikes, prestige, parts);
    }

    /** A position this far toward the law's side likes it, this far away dislikes it. */
    private static void law(int toward, Law law, Set<Law> likes, Set<Law> dislikes) {
        if (toward >= LAW_THRESHOLD) likes.add(law);
        else if (toward <= -LAW_THRESHOLD) dislikes.add(law);
    }

    /** Adds the modifier of this type to a breakdown, with one line per axis in the dynamic mode. */
    public void explain(ModifierType type, Breakdown.Builder b) {
        if (source != null) {
            b.add(modifiers.getOrDefault(type, 0), "realm.politicsmod.source.ideology", NewsEntry.TRANSLATE_PREFIX + source.name());
            return;
        }
        for (Part part : parts) {
            if (part.type != type) continue;
            if (part.axis == null) b.add(part.amount, "realm.politicsmod.source.balance");
            else b.add(part.amount, "realm.politicsmod.source.axis", NewsEntry.TRANSLATE_PREFIX + part.axis.poleKey(part.value > 0),
                    String.valueOf(Math.abs(part.value)));
        }
    }
}
