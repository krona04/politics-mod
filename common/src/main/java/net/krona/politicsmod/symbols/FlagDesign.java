package net.krona.politicsmod.symbols;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A flag drawn in the game's editor (0.5.3): a background, up to {@link #MAX_LAYERS} pattern layers like those of
 * banners, and an emblem. It is stored where a flag link goes, as "pmflag:bg=…;p=pattern.color;…;e=emblem.color", so
 * every place that shows a flag (menu, flagpoles, panel) takes it without changes; the client draws it instead of
 * downloading it. Pure maths, no game classes: the server checks designs with it too.
 */
public final class FlagDesign {

    public static final String PREFIX = "pmflag:";
    public static final int MAX_LAYERS = 6;
    public static final int WIDTH = 96, HEIGHT = 64;

    /** Colours of the editor, named like the vanilla dyes plus a few heraldic ones. */
    public static final String[] COLOR_NAMES = {"white", "light_gray", "gray", "black", "red", "crimson", "orange", "gold",
            "yellow", "lime", "green", "forest", "cyan", "light_blue", "blue", "navy", "purple", "magenta", "pink", "brown"};
    public static final int[] COLORS = {0xF0F0F0, 0xA0A4AA, 0x5A5F69, 0x1E1F23, 0xD0202E, 0x8E1022, 0xE5781B, 0xD4A017,
            0xF5D33A, 0x7BC23A, 0x2E8B57, 0x1F5A33, 0x1E9AA6, 0x5AB0E8, 0x1F5AA6, 0x14285E, 0x6A2C91, 0xB43C9C, 0xE58BB0,
            0x7A4B2A};

    public static final String[] PATTERNS = {"top", "bottom", "left", "right", "band_h", "band_v", "half_top", "half_left",
            "cross", "nordic", "saltire", "bend", "bend_sinister", "canton", "hoist_triangle", "chevron", "border", "disc",
            "stripes", "quarters"};
    public static final String[] EMBLEMS = {"none", "star", "stars", "sun", "crescent", "crown", "tower", "tree", "anchor",
            "shield", "wheel", "mountain", "book", "sword", "wheat", "diamond", "ring"};

    public record Layer(int pattern, int color) {
    }

    public int background = 14;
    public final List<Layer> layers = new ArrayList<>();
    public int emblem = 0;
    public int emblemColor = 7;

    public static boolean isDesign(String flag) {
        return flag != null && flag.startsWith(PREFIX);
    }

    // ── Text form ────────────────────────────────────────────────────────

    public String encode() {
        StringBuilder sb = new StringBuilder(PREFIX).append("bg=").append(COLOR_NAMES[background]);
        for (Layer l : layers) sb.append(";p=").append(PATTERNS[l.pattern()]).append('.').append(COLOR_NAMES[l.color()]);
        if (emblem > 0) sb.append(";e=").append(EMBLEMS[emblem]).append('.').append(COLOR_NAMES[emblemColor]);
        return sb.toString();
    }

    /** The design of a stored flag, or null when it is a link or broken. */
    public static FlagDesign parse(String flag) {
        if (!isDesign(flag)) return null;
        FlagDesign d = new FlagDesign();
        try {
            for (String part : flag.substring(PREFIX.length()).split(";")) {
                String[] kv = part.split("=", 2);
                if (kv.length != 2) return null;
                String[] v = kv[1].toLowerCase(Locale.ROOT).split("\\.");
                switch (kv[0]) {
                    case "bg" -> d.background = index(COLOR_NAMES, v[0]);
                    case "p" -> {
                        if (d.layers.size() >= MAX_LAYERS) return null;
                        d.layers.add(new Layer(index(PATTERNS, v[0]), index(COLOR_NAMES, v[1])));
                    }
                    case "e" -> {
                        d.emblem = index(EMBLEMS, v[0]);
                        d.emblemColor = index(COLOR_NAMES, v[1]);
                    }
                    default -> {
                        return null;
                    }
                }
            }
        } catch (RuntimeException e) {
            return null;
        }
        return d;
    }

    private static int index(String[] names, String name) {
        for (int i = 0; i < names.length; i++) if (names[i].equals(name)) return i;
        throw new IllegalArgumentException(name);
    }

    public FlagDesign copy() {
        FlagDesign d = new FlagDesign();
        d.background = background;
        d.layers.addAll(layers);
        d.emblem = emblem;
        d.emblemColor = emblemColor;
        return d;
    }

    // ── Drawing ──────────────────────────────────────────────────────────

    /** ARGB pixels, WIDTH × HEIGHT, row by row; edges are smoothed with 3×3 samples. */
    public int[] render() {
        int[] out = new int[WIDTH * HEIGHT];
        int n = 3;
        for (int y = 0; y < HEIGHT; y++) {
            for (int x = 0; x < WIDTH; x++) {
                int r = 0, g = 0, b = 0;
                for (int sy = 0; sy < n; sy++) {
                    for (int sx = 0; sx < n; sx++) {
                        // u, v in 0..1 across the flag
                        double u = (x + (sx + 0.5) / n) / WIDTH, v = (y + (sy + 0.5) / n) / HEIGHT;
                        int c = colorAt(u, v);
                        r += (c >> 16) & 0xFF;
                        g += (c >> 8) & 0xFF;
                        b += c & 0xFF;
                    }
                }
                int s = n * n;
                out[y * WIDTH + x] = 0xFF000000 | (r / s) << 16 | (g / s) << 8 | (b / s);
            }
        }
        return out;
    }

    private int colorAt(double u, double v) {
        int c = COLORS[background];
        for (Layer l : layers) if (pattern(l.pattern(), u, v)) c = COLORS[l.color()];
        if (emblem > 0 && emblem(emblem, u, v)) c = COLORS[emblemColor];
        return c;
    }

    /** Whether a pattern covers the point (u, v), both 0..1; the flag is 3:2. */
    static boolean pattern(int p, double u, double v) {
        double ar = (double) WIDTH / HEIGHT;
        double x = u * ar, y = v; // in flag heights
        return switch (PATTERNS[p]) {
            case "top" -> v < 1 / 3.0;
            case "bottom" -> v >= 2 / 3.0;
            case "left" -> u < 1 / 3.0;
            case "right" -> u >= 2 / 3.0;
            case "band_h" -> v >= 1 / 3.0 && v < 2 / 3.0;
            case "band_v" -> u >= 1 / 3.0 && u < 2 / 3.0;
            case "half_top" -> v < 0.5;
            case "half_left" -> u < 0.5;
            case "cross" -> Math.abs(u - 0.5) * ar < 0.1 || Math.abs(v - 0.5) < 0.1;
            case "nordic" -> Math.abs(x - 0.6) < 0.1 || Math.abs(v - 0.5) < 0.1;
            case "saltire" -> Math.abs(v - u) * Math.min(1, ar) < 0.08 || Math.abs(v - (1 - u)) * Math.min(1, ar) < 0.08;
            case "bend" -> Math.abs(v - u) < 0.12;
            case "bend_sinister" -> Math.abs(v - (1 - u)) < 0.12;
            case "canton" -> u < 0.5 && v < 0.5;
            case "hoist_triangle" -> x < 0.6 * (1 - Math.abs(v - 0.5) * 2) + 1e-9;
            case "chevron" -> x < 0.75 * (1 - Math.abs(v - 0.5) * 2) && x > 0.75 * (1 - Math.abs(v - 0.5) * 2) - 0.25;
            case "border" -> x < 0.08 || x > ar - 0.08 || y < 0.08 || y > 0.92;
            case "disc" -> Math.hypot(x - ar / 2, y - 0.5) < 0.3;
            case "stripes" -> ((int) (v * 7)) % 2 == 0;
            case "quarters" -> (u < 0.5) == (v < 0.5);
            default -> false;
        };
    }

    /** Whether the emblem, centred on the flag (or in the canton when there is one), covers (u, v). */
    boolean emblem(int e, double u, double v) {
        double ar = (double) WIDTH / HEIGHT;
        boolean canton = false;
        for (Layer l : layers) if (PATTERNS[l.pattern()].equals("canton")) canton = true;
        double cx = canton ? ar / 4 : ar / 2, cy = canton ? 0.25 : 0.5, size = canton ? 0.2 : 0.32;
        double x = (u * ar - cx) / size, y = (v - cy) / size; // emblem space: -1..1
        return switch (EMBLEMS[e]) {
            case "star" -> star(x, y, 5, 1, 0.42);
            case "stars" -> {
                boolean hit = false;
                for (int i = 0; i < 5; i++) {
                    double a = -Math.PI / 2 + i * 2 * Math.PI / 5;
                    hit |= star((x - Math.cos(a) * 0.7) / 0.3, (y - Math.sin(a) * 0.7) / 0.3, 5, 1, 0.42);
                }
                yield hit;
            }
            case "sun" -> {
                double r = Math.hypot(x, y), a = Math.atan2(y, x);
                yield r < 0.45 || (r < 0.95 && Math.cos(a * 12) > 0.55 && r > 0.5);
            }
            case "crescent" -> Math.hypot(x, y) < 0.8 && Math.hypot(x - 0.32, y) > 0.66;
            case "crown" -> (y > 0.2 && y < 0.55 && Math.abs(x) < 0.8)
                    || polygon(x, y, -0.8, 0.25, -0.8, -0.45, -0.4, 0.0, 0.0, -0.6, 0.4, 0.0, 0.8, -0.45, 0.8, 0.25)
                    || Math.hypot(x + 0.8, y + 0.55) < 0.12 || Math.hypot(x, y + 0.72) < 0.12 || Math.hypot(x - 0.8, y + 0.55) < 0.12;
            case "tower" -> (Math.abs(x) < 0.5 && y > -0.45 && y < 0.85 && !(Math.abs(x) < 0.15 && y > 0.45))
                    || (y > -0.8 && y <= -0.45 && Math.abs(x) < 0.7 && ((int) Math.floor((x + 0.7) / 0.28)) % 2 == 0);
            case "tree" -> (Math.abs(x) < 0.12 && y > 0.4 && y < 0.9) || (y < 0.45 && Math.abs(x) < (y + 0.9) * 0.6);
            case "anchor" -> (Math.abs(x) < 0.08 && y > -0.55 && y < 0.8) || (Math.abs(y + 0.45) < 0.07 && Math.abs(x) < 0.4)
                    || (Math.abs(Math.hypot(x, y + 0.75) - 0.15) < 0.07)
                    || (Math.abs(Math.hypot(x, y - 0.15) - 0.65) < 0.08 && y > 0.35);
            case "shield" -> Math.abs(x) < 0.7 && y > -0.75 && (y < 0.1 || Math.abs(x) < 0.7 * (1 - (y - 0.1) / 0.8));
            case "wheel" -> {
                double r = Math.hypot(x, y), a = Math.atan2(y, x);
                yield Math.abs(r - 0.78) < 0.1 || r < 0.15 || (r < 0.75 && Math.abs(Math.sin(a * 4)) < 0.12 * 0.75 / Math.max(r, 0.1));
            }
            case "mountain" -> polygon(x, y, -0.95, 0.7, -0.35, -0.55, 0.05, 0.15, 0.35, -0.2, 0.95, 0.7)
                    && !(y < -0.25 && polygon(x, y, -0.55, -0.15, -0.35, -0.55, -0.15, -0.15));
            case "book" -> (Math.abs(x) < 0.85 && y > -0.5 && y < 0.55 && Math.abs(x) > 0.05)
                    && !(Math.abs(x) > 0.2 && Math.abs(x) < 0.7 && ((int) ((y + 0.35) / 0.18)) % 2 == 1 && y > -0.35 && y < 0.4);
            case "sword" -> (Math.abs(x) < 0.08 && y > -0.95 && y < 0.45) || (Math.abs(y - 0.45) < 0.07 && Math.abs(x) < 0.4)
                    || (Math.abs(x) < 0.07 && y > 0.45 && y < 0.8) || Math.hypot(x, y - 0.85) < 0.1;
            case "wheat" -> {
                boolean hit = Math.abs(x) < 0.05 && y > -0.7 && y < 0.9;
                for (int i = 0; i < 4; i++) {
                    double gy = -0.55 + i * 0.27;
                    hit |= Math.hypot((x - 0.14) / 0.12, (y - gy) / 0.17) < 1 || Math.hypot((x + 0.14) / 0.12, (y - gy) / 0.17) < 1;
                }
                yield hit || Math.hypot(x / 0.09, (y + 0.78) / 0.16) < 1;
            }
            case "diamond" -> Math.abs(x) + Math.abs(y) * 0.75 < 0.75;
            case "ring" -> Math.abs(Math.hypot(x, y) - 0.65) < 0.14;
            default -> false;
        };
    }

    /** A regular star with the given points, pointing up; outer radius r, inner radius r·k. */
    private static boolean star(double x, double y, int points, double r, double k) {
        double[] p = new double[points * 4];
        for (int i = 0; i < points * 2; i++) {
            double a = -Math.PI / 2 + i * Math.PI / points;
            double rr = i % 2 == 0 ? r : r * k;
            p[i * 2] = Math.cos(a) * rr;
            p[i * 2 + 1] = Math.sin(a) * rr;
        }
        return polygon(x, y, p);
    }

    /** Point in polygon (even-odd), vertices as x0, y0, x1, y1, … */
    private static boolean polygon(double x, double y, double... p) {
        boolean in = false;
        int n = p.length / 2;
        for (int i = 0, j = n - 1; i < n; j = i++) {
            double xi = p[i * 2], yi = p[i * 2 + 1], xj = p[j * 2], yj = p[j * 2 + 1];
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) in = !in;
        }
        return in;
    }
}
