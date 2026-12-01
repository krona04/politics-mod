package net.krona.politicsmod.ideology;

import net.minecraft.nbt.CompoundTag;

/** Helpers for positions on the four axes, kept as float[4] in Axis order. */
public final class Views {

    private Views() {
    }

    public static float[] zero() {
        return new float[Axis.COUNT];
    }

    public static float clamp(float v) {
        return Math.max(Axis.MIN, Math.min(Axis.MAX, v));
    }

    /** Euclidean distance between two positions; opposite corners are 400 apart. */
    public static float distance(float[] a, float[] b) {
        double sum = 0;
        for (int i = 0; i < Axis.COUNT; i++) sum += (a[i] - b[i]) * (a[i] - b[i]);
        return (float) Math.sqrt(sum);
    }

    public static float[] copy(float[] a) {
        return java.util.Arrays.copyOf(a, Axis.COUNT);
    }

    public static int[] round(float[] a) {
        int[] r = new int[Axis.COUNT];
        for (int i = 0; i < Axis.COUNT; i++) r[i] = Math.round(a[i]);
        return r;
    }

    public static void save(CompoundTag tag, String key, float[] views) {
        CompoundTag t = new CompoundTag();
        for (Axis a : Axis.values()) t.putFloat(a.key(), views[a.ordinal()]);
        tag.put(key, t);
    }

    /** All zeros when the tag has none. */
    public static float[] load(CompoundTag tag, String key) {
        float[] v = zero();
        CompoundTag t = tag.getCompound(key);
        for (Axis a : Axis.values()) v[a.ordinal()] = clamp(t.getFloat(a.key()));
        return v;
    }
}
