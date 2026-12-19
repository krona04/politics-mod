package net.krona.politicsmod.tech;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.architectury.registry.ReloadListenerRegistry;
import net.krona.politicsmod.Politicsmod;
import net.krona.politicsmod.statecraft.Statecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The reform tree, loaded from datapacks (politicsmod/technologies). */
public final class Technologies {

    /** The built-in branches, in the order of the tree's columns; datapacks may add their own after them. */
    public static final List<String> BRANCHES = List.of("treasury", "administration", "diplomacy", "military", "society");

    private static Map<String, Technology> all = Map.of();
    private static List<Technology> ordered = List.of();

    private Technologies() {
    }

    public static Technology get(String id) {
        if (id == null || id.isEmpty()) return null;
        Technology t = all.get(Statecraft.id(id));
        // "census" typed in a command arrives as minecraft:census
        if (t == null && id.startsWith("minecraft:")) t = all.get(Statecraft.id(id.substring("minecraft:".length())));
        return t;
    }

    /** By branch (built-in order first), then tier and order. */
    public static List<Technology> all() {
        return ordered;
    }

    /** Branches that have reforms, in column order. */
    public static List<String> branches() {
        List<String> out = new ArrayList<>();
        for (String b : BRANCHES) if (ordered.stream().anyMatch(t -> t.branch().equals(b))) out.add(b);
        for (Technology t : ordered) if (!out.contains(t.branch())) out.add(t.branch());
        return out;
    }

    private static int branchIndex(String branch) {
        int i = BRANCHES.indexOf(branch);
        return i < 0 ? BRANCHES.size() : i;
    }

    public static void register() {
        ReloadListenerRegistry.register(PackType.SERVER_DATA, new Loader(),
                ResourceLocation.fromNamespaceAndPath(Politicsmod.MODID, "technologies"));
    }

    private static final class Loader extends SimpleJsonResourceReloadListener {
        Loader() {
            super(new Gson(), "politicsmod/technologies");
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
            Map<String, Technology> loaded = new LinkedHashMap<>();
            for (Map.Entry<ResourceLocation, JsonElement> e : files.entrySet()) {
                String id = e.getKey().toString();
                try {
                    JsonObject o = e.getValue().getAsJsonObject();
                    if (o.has("enabled") && !o.get("enabled").getAsBoolean()) continue;
                    loaded.put(id, Technology.parse(id, o));
                } catch (RuntimeException ex) {
                    Politicsmod.LOGGER.error("Skipping technology {}: {}", id, ex.getMessage());
                }
            }
            List<Technology> list = new ArrayList<>(loaded.values());
            list.sort(Comparator.comparingInt((Technology t) -> branchIndex(t.branch())).thenComparing(Technology::branch)
                    .thenComparingInt(Technology::tier).thenComparingInt(Technology::order).thenComparing(Technology::id));
            all = Collections.unmodifiableMap(loaded);
            ordered = Collections.unmodifiableList(list);
            Politicsmod.LOGGER.info("Loaded {} technologies", loaded.size());
        }
    }
}
