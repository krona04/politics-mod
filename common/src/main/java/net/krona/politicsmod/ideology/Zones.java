package net.krona.politicsmod.ideology;

import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Zones of the dynamic ideology mode: boxes on the four axes, each with its own name. Shared by the server and the
 * dashboard so both name a position the same way.
 */
public final class Zones {

    private Zones() {
    }

    public static boolean contains(int[] min, int[] max, int[] p) {
        for (int i = 0; i < Axis.COUNT; i++) if (p[i] < min[i] || p[i] > max[i]) return false;
        return true;
    }

    public static long volume(int[] min, int[] max) {
        long v = 1;
        for (int i = 0; i < Axis.COUNT; i++) v *= max[i] - min[i] + 1L;
        return v;
    }

    /**
     * The zone of a position: the smallest ordinary zone that contains it, otherwise the first fallback zone that does;
     * among zones of the same size the first in the list wins. Null when none contains it.
     */
    public static <T> T pick(List<T> zones, Function<T, int[]> min, Function<T, int[]> max, Predicate<T> fallback, int[] p) {
        T best = null, base = null;
        long bestVolume = Long.MAX_VALUE;
        for (T z : zones) {
            int[] lo = min.apply(z), hi = max.apply(z);
            if (lo == null || hi == null || !contains(lo, hi, p)) continue;
            if (fallback.test(z)) {
                if (base == null) base = z;
                continue;
            }
            long v = volume(lo, hi);
            if (v < bestVolume) {
                best = z;
                bestVolume = v;
            }
        }
        return best != null ? best : base;
    }

    /** Colour of a point: red, blue, green and yellow corners on economy × state, lighter toward progress. */
    public static int color(float[] p) {
        double e = (p[Axis.ECONOMY.ordinal()] + 100) / 200.0, s = (p[Axis.STATE.ordinal()] + 100) / 200.0;
        int[] authLeft = {0xD9, 0x3A, 0x2B}, authRight = {0x2E, 0x5F, 0xB8}, libLeft = {0x4C, 0xAF, 0x50}, libRight = {0xF2, 0xC2, 0x30};
        double strength = Math.min(1, Math.hypot(p[0], p[2]) / 60.0);
        double light = p[Axis.SOCIETY.ordinal()] / 100.0 * 0.25;
        int rgb = 0;
        for (int c = 0; c < 3; c++) {
            double v = (authLeft[c] * (1 - e) + authRight[c] * e) * (1 - s) + (libLeft[c] * (1 - e) + libRight[c] * e) * s;
            v = v * strength + 0xA8 * (1 - strength);
            v = light >= 0 ? v + (255 - v) * light : v * (1 + light);
            rgb = rgb << 8 | (int) Math.max(0, Math.min(255, Math.round(v)));
        }
        return rgb;
    }

    /** "Economy: −100…−34" for each axis the zone limits; nothing for a whole axis. */
    public static List<Component> describe(int[] min, int[] max) {
        List<Component> lines = new ArrayList<>();
        if (min == null || max == null) return lines;
        for (Axis a : Axis.values()) {
            int lo = min[a.ordinal()], hi = max[a.ordinal()];
            if (lo <= Axis.MIN && hi >= Axis.MAX) continue;
            lines.add(Component.translatable("ideology.politicsmod.zone.range", Component.translatable(a.nameKey()),
                    signed(lo), signed(hi)));
        }
        return lines;
    }

    private static String signed(int v) {
        return v > 0 ? "+" + v : String.valueOf(v);
    }
}
