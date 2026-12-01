package net.krona.politicsmod.ideology;

import java.util.Locale;

/**
 * The four axes of political views, as in the 8values and Political Compass tests. Positions run from −100 to +100;
 * the positive end is the second pole of the name.
 */
public enum Axis {
    /** Equality (−) ↔ Market (+). */
    ECONOMY,
    /** Nation (−) ↔ World (+). */
    DIPLOMACY,
    /** Authority (−) ↔ Liberty (+). */
    STATE,
    /** Tradition (−) ↔ Progress (+). */
    SOCIETY;

    public static final int COUNT = 4;
    public static final int MIN = -100, MAX = 100;

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String nameKey() {
        return "ideology.politicsmod.axis." + key();
    }

    /** Name of the negative (false) or positive (true) pole. */
    public String poleKey(boolean positive) {
        return "ideology.politicsmod.axis." + key() + (positive ? ".high" : ".low");
    }

    public static Axis byKey(String key) {
        for (Axis a : values()) if (a.key().equals(key)) return a;
        return null;
    }
}
