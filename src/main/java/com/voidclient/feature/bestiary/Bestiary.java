package com.voidclient.feature.bestiary;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.voidclient.VoidClientMod;
import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * BLACK_MILK Feature 2 (BESTIARY) — the encounter encyclopedia.
 *
 * <p>»Vanilla advancements only covers KILLS. This tracks ENCOUNTERS.«
 * Every mob the player has ever seen gets an entry: name, first
 * encounter timestamp, kill count, last-seen coordinates (for the
 * detail view). Player-local — never transmitted, per the plan's
 * no-data-leak constraint.</p>
 *
 * <p>Entity-class names are pinned as the key (the plan's risk note:
 * »mob identity drift across game versions — pin entity class names;
 * tolerate failures gracefully«), so a game update that renames a mob
 * starts a fresh entry rather than crashing or misattributing.</p>
 */
public final class Bestiary {

    private Bestiary() {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type MAP_TYPE = new TypeToken<Map<String, MobEntry>>() {}.getType();
    /** Soft cap on entries — hostile worlds can't balloon the file. */
    static final int MAX_ENTRIES = 512;

    /** One mob's record. Coordinates are last-seen, for the detail view. */
    public static class MobEntry {
        public String name;          // display name at first encounter
        public String entityClass;  // pinned identity key
        public long firstSeen;
        public long lastSeen;
        public int encounters;      // session-distinct sightings
        public int kills;
        public double lastX, lastY, lastZ;
        public String biome = "unknown";
    }

    // ---------------- state ----------------

    private static Map<String, MobEntry> entries;
    private static boolean loaded;

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir()
            .resolve("voidclient/bestiary.json");
    }

    /** Load (once) from voidclient/bestiary.json. Tolerates missing/corrupt. */
    public static synchronized Map<String, MobEntry> all() {
        if (!loaded) {
            loaded = true;
            entries = new HashMap<>();
            try {
                if (Files.exists(file())) {
                    Map<String, MobEntry> m = GSON.fromJson(Files.readString(file()), MAP_TYPE);
                    if (m != null) entries.putAll(m);
                }
            } catch (Exception e) {
                VoidClientMod.LOGGER.warn("[Bestiary] load failed, starting fresh: " + e.getMessage());
            }
        }
        return entries;
    }

    // ---------------- recording ----------------

    /**
     * Record an encounter with a living entity. Cheap + defensive: called
     * from the entity-tick mixin, so any failure just skips the record.
     * Encounters increment at most once per session per mob (the mixin
     * gates on first-tick-per-entity).
     */
    public static synchronized void recordEncounter(String entityClass, String displayName,
                                                    double x, double y, double z, String biome) {
        try {
            Map<String, MobEntry> all = all();
            MobEntry e = all.get(entityClass);
            if (e == null) {
                if (all.size() >= MAX_ENTRIES) return; // cap; unknown mobs lose priority
                e = new MobEntry();
                e.entityClass = entityClass;
                e.name = displayName == null ? entityClass : displayName;
                e.firstSeen = System.currentTimeMillis();
                all.put(entityClass, e);
            }
            e.lastSeen = System.currentTimeMillis();
            e.encounters++;
            e.lastX = x; e.lastY = y; e.lastZ = z;
            if (biome != null && !"unknown".equals(biome)) e.biome = biome;
            save();
        } catch (Throwable ignored) {
            // The plan: tolerate failures gracefully — the bestiary must
            // never disturb the game.
        }
    }

    /** Record a kill (called from the living-entity mixin's death path). */
    public static synchronized void recordKill(String entityClass) {
        try {
            MobEntry e = all().get(entityClass);
            if (e != null) {
                e.kills++;
                save();
            }
        } catch (Throwable ignored) {}
    }

    // ---------------- queries ----------------

    /** Entries sorted by first-seen (the encyclopedia order). */
    public static List<MobEntry> sorted() {
        List<MobEntry> out = new ArrayList<>(all().values());
        out.sort(Comparator.comparingLong(e -> e.firstSeen));
        return out;
    }

    public static int distinctCount() {
        return all().size();
    }

    public static int totalEncounters() {
        return all().values().stream().mapToInt(e -> e.encounters).sum();
    }

    public static int totalKills() {
        return all().values().stream().mapToInt(e -> e.kills).sum();
    }

    // ---------------- persistence ----------------

    private static void save() {
        try {
            Path p = file();
            Files.createDirectories(p.getParent());
            Files.writeString(p, GSON.toJson(all()));
        } catch (Exception e) {
            VoidClientMod.LOGGER.debug("[Bestiary] save failed: " + e.getMessage());
        }
    }

    /** Wipe the bestiary (the /voidfall bestiary clear path). */
    public static synchronized void clear() {
        all().clear();
        save();
    }
}