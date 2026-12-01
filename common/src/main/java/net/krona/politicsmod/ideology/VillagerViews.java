package net.krona.politicsmod.ideology;

import net.krona.politicsmod.villagers.VillagerCitizen;

import java.util.Random;

/** The views a villager starts with: what its trade tends to think, plus a character of its own. */
public final class VillagerViews {

    /** How far a villager's character may take it from its trade's views, per axis. */
    private static final int SPREAD = 35;

    private VillagerViews() {
    }

    /** The same villager with the same trade always gets the same views. */
    public static float[] initial(VillagerCitizen v) {
        float[] base = switch (v.profession) {
            case "farmer" -> new float[]{-10, -25, 0, -40};
            case "librarian" -> new float[]{0, 25, 25, 45};
            case "cartographer" -> new float[]{15, 45, 20, 25};
            case "cleric" -> new float[]{-15, -10, -30, -55};
            case "armorer", "weaponsmith" -> new float[]{-15, -35, -20, -5};
            case "toolsmith", "mason" -> new float[]{-35, 0, 0, 0};
            case "butcher", "leatherworker" -> new float[]{25, -10, 5, -20};
            case "fisherman", "fletcher", "shepherd" -> new float[]{0, -5, 20, -25};
            case "nitwit" -> new float[]{0, 0, 35, 0};
            default -> new float[]{-10, 0, 5, 0};
        };
        Random random = new Random(v.id.getMostSignificantBits() ^ v.id.getLeastSignificantBits());
        for (int i = 0; i < Axis.COUNT; i++) base[i] = Views.clamp(base[i] + random.nextInt(2 * SPREAD + 1) - SPREAD);
        return base;
    }
}
