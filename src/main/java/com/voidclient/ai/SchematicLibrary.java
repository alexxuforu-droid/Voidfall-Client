package com.voidclient.ai;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.voidclient.VoidClientMod;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Schematic library: ships with metadata for 30+ structures and JSON block
 * data for a few starter structures (small_house, watchtower, wall).
 * Block data files live in src/main/resources/voidclient/schematics/*.json.
 */
public class SchematicLibrary {

    private static SchematicLibrary instance;

    /** A schematic catalog entry with display info and material requirements. */
    public static class Schematic {
        public final String name;
        public final String displayName;
        public final String category;
        public final String description;
        public final int sizeX;
        public final int sizeY;
        public final int sizeZ;

        public Schematic(String name, String displayName, String category,
                         String description, int sizeX, int sizeY, int sizeZ) {
            this.name = name;
            this.displayName = displayName;
            this.category = category;
            this.description = description;
            this.sizeX = sizeX;
            this.sizeY = sizeY;
            this.sizeZ = sizeZ;
        }
    }

    /** A single block placement entry loaded from JSON. */
    public static class BlockEntry {
        public final int x, y, z;
        public final String block;

        public BlockEntry(int x, int y, int z, String block) {
            this.x = x; this.y = y; this.z = z;
            this.block = block;
        }
    }

    /** Catalog of all known schematics (metadata). */
    private static final Schematic[] CATALOG = new Schematic[]{
        // Shelters (8)
        new Schematic("small_house",  "Small House",   "shelters",  "A compact 7x6x7 starter home.",          7, 6, 7),
        new Schematic("medium_house", "Medium House",  "shelters",  "A roomy 9x7x9 family home.",            9, 7, 9),
        new Schematic("large_house",  "Large House",   "shelters",  "A spacious two-story villa.",          13, 9, 13),
        new Schematic("cottage",      "Cottage",       "shelters",  "A cozy thatched cottage with chimney.", 8, 6, 8),
        new Schematic("cabin",        "Cabin",         "shelters",  "A rustic log cabin in the woods.",      7, 5, 7),
        new Schematic("villa",        "Villa",         "shelters",  "An elegant stone villa with garden.",   15, 8, 15),
        new Schematic("manor",        "Manor",         "shelters",  "A grand estate with multiple wings.",  21, 10, 21),
        new Schematic("castle",       "Castle",        "shelters",  "A large stone castle with towers.",    32, 24, 32),
        // Tier 5 — small outposts / utilities (the ones the AI uses for PLAN chains)
        new Schematic("starter_shelter","Starter Shelter", "shelters",  "A minimal 5x4x5 emergency overnight shelter.", 5, 4, 5),
        new Schematic("village_house","Village House",   "shelters",  "A 7x6x7 small house in plains-village style.",  7, 6, 7),

        // Defensive (6)
        new Schematic("wall",         "Wall",          "defensive", "A 16-block-long stone wall section.",   16, 5, 1),
        new Schematic("watchtower",   "Watchtower",    "defensive", "A 10-block-tall guard tower.",          5, 10, 5),
        new Schematic("gate",         "Gate",          "defensive", "A fortified gatehouse with portcullis.", 7, 6, 5),
        new Schematic("drawbridge",   "Drawbridge",    "defensive", "A working drawbridge over a moat.",      5, 3, 7),
        new Schematic("fort",         "Fort",          "defensive", "A small star-fort with bastions.",     17, 5, 17),
        new Schematic("bunker",       "Bunker",        "defensive", "An underground reinforced bunker.",      9, 5, 9),

        // Functional (6)
        new Schematic("farm_wheat",     "Wheat Farm",     "functional", "An automated wheat farm with hopper.",     9, 3, 9),
        new Schematic("farm_carrot",    "Carrot Farm",    "functional", "An automated carrot farm.",                 9, 3, 9),
        new Schematic("farm_potato",    "Potato Farm",    "functional", "An automated potato farm.",                 9, 3, 9),
        new Schematic("farm_sugar_cane","Sugar Cane Farm","functional", "A stacked sugar cane auto-harvester.",     5, 8, 5),
        new Schematic("mob_farm",       "Mob Farm",       "functional", "A dark-room mob spawner with killer.",    15, 12, 15),
        new Schematic("enchanting_room","Enchanting Room","functional", "A room with 15 bookshelves and anvil.",    7, 5, 7),
        new Schematic("farm_compound",  "Farm Compound",  "functional", "An 11x2x11 4-plot farm compound.",          11, 2, 11),
        new Schematic("mining_outpost", "Mining Outpost", "functional", "A 7x4x7 small mining outpost with bed.",   7, 4, 7),

        // Storage (4)
        new Schematic("small_chest_room", "Small Chest Room", "storage", "A room with 8 double chests.",         5, 3, 5),
        new Schematic("large_chest_room", "Large Chest Room", "storage", "A warehouse with 32 double chests.",   9, 4, 9),
        new Schematic("vault",            "Vault",            "storage", "A reinforced vault with obsidian walls.", 7, 5, 7),
        new Schematic("library",          "Library",          "storage", "A two-floor library with bookshelves.", 11, 7, 11),

        // Decoration (4)
        new Schematic("garden",    "Garden",    "decoration", "A flower garden with paths and fountain.",   11, 1, 11),
        new Schematic("statue",    "Statue",    "decoration", "A decorative quartz statue on a pedestal.",    3, 5, 3),
        new Schematic("fountain",  "Fountain",  "decoration", "A working water fountain with lighting.",       5, 4, 5),
        new Schematic("bridge",    "Bridge",    "decoration", "A stone bridge spanning 10 blocks.",          3, 3, 11),
        new Schematic("bridge_long","Bridge Long","decoration", "A 3x3x24 stone brick bridge with side walls.", 3, 3, 24),

        // Special (2)
        new Schematic("nether_portal_frame", "Nether Portal Frame", "special", "A nether portal with obsidian frame.", 5, 7, 1),
        new Schematic("end_portal_frame",    "End Portal Frame",    "special", "An end portal frame (12 eyes).",       5, 1, 5)
    };

    /** Schematics that ship with full JSON block data in resources. */
    private static final String[] WITH_BLOCKS = {
        // Tier 1 — big builds (the centerpiece structures)
        "castle", "manor", "large_house", "medium_house", "cottage", "fort",
        // Tier 2 — defensive
        "watchtower", "wall", "gate", "drawbridge", "bunker",
        // Tier 3 — functional
        "farm_wheat", "farm_carrot", "farm_potato", "farm_sugar_cane",
        "mob_farm", "enchanting_room",
        // Tier 4 — storage & utility
        "large_chest_room", "library",
        // Tier 5 — small outposts / utilities (the ones the AI actually uses for PLAN chains)
        "starter_shelter", "mining_outpost", "farm_compound", "village_house", "bridge_long",
        // Shelters (already shipped)
        "small_house"
    };

    private final List<Schematic> schematics = new ArrayList<>();
    private final Map<String, List<BlockEntry>> blockData = new HashMap<>();

    private SchematicLibrary() {
        for (Schematic s : CATALOG) {
            schematics.add(s);
        }
        // Load block data for schematics that have it
        int missing = 0;
        java.util.List<String> missingNames = new java.util.ArrayList<>();
        for (String name : WITH_BLOCKS) {
            List<BlockEntry> blocks = loadBlockDataFromResource(name);
            if (blocks != null) {
                blockData.put(name, blocks);
            } else {
                missing++;
                missingNames.add(name);
            }
        }
        VoidClientMod.LOGGER.info("[SchematicLibrary] Loaded " + schematics.size()
            + " metadata entries, " + blockData.size() + " with block data"
            + (missing > 0 ? " (missing: " + String.join(",", missingNames) + ")" : ""));
    }

    /**
     * Load block data from a classpath resource: /voidclient/schematics/{name}.json
     */
    private List<BlockEntry> loadBlockDataFromResource(String name) {
        String path = "/voidclient/schematics/" + name + ".json";
        try (InputStream in = SchematicLibrary.class.getResourceAsStream(path)) {
            if (in == null) {
                VoidClientMod.LOGGER.warn("[SchematicLibrary] No resource: " + path);
                return null;
            }
            JsonObject root = new Gson().fromJson(
                new InputStreamReader(in, StandardCharsets.UTF_8), JsonObject.class);
            if (root == null || !root.has("blocks")) return null;
            JsonArray blocks = root.getAsJsonArray("blocks");
            List<BlockEntry> entries = new ArrayList<>();
            for (int i = 0; i < blocks.size(); i++) {
                JsonObject b = blocks.get(i).getAsJsonObject();
                entries.add(new BlockEntry(
                    b.get("x").getAsInt(),
                    b.get("y").getAsInt(),
                    b.get("z").getAsInt(),
                    b.get("block").getAsString()
                ));
            }
            return entries;
        } catch (Exception e) {
            VoidClientMod.LOGGER.warn("[SchematicLibrary] Failed to load " + name + ": " + e.getMessage());
            return null;
        }
    }

    public static SchematicLibrary getInstance() {
        if (instance == null) instance = new SchematicLibrary();
        return instance;
    }

    public List<Schematic> getAll() {
        return schematics;
    }

    public Schematic findByName(String name) {
        if (name == null) return null;
        for (Schematic s : schematics) {
            if (s.name.equalsIgnoreCase(name) || s.displayName.equalsIgnoreCase(name)) {
                return s;
            }
        }
        return null;
    }

    public List<String> getNamesForPrompt() {
        List<String> names = new ArrayList<>();
        for (Schematic s : schematics) {
            names.add(s.name);
        }
        return names;
    }

    public int getCount() {
        return schematics.size();
    }

    /** Returns the block data for a schematic if available, null if not. */
    public List<BlockEntry> getBlockData(String name) {
        return blockData.get(name);
    }

    /** Whether this schematic has actual block data (vs metadata only). */
    public boolean hasBlockData(String name) {
        return blockData.containsKey(name);
    }

    /**
     * BLACK_MILK Feature 1 (ARCHITECT): register a runtime custom schematic
     * (from an imported share code). Derives the bounding box from the
     * entries, adds catalog metadata, and seeds the block data — after
     * this, /voidfall blueprint <name> and the AI's BUILD_STRUCTURE both
     * work with it. Returns false if the name is taken or entries are
     * empty.
     */
    public boolean registerCustom(String name, List<BlockEntry> entries) {
        if (name == null || name.isBlank() || entries == null || entries.isEmpty()) return false;
        if (findByName(name) != null) return false; // never shadow a catalog entry
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (BlockEntry e : entries) {
            minX = Math.min(minX, e.x); maxX = Math.max(maxX, e.x);
            minY = Math.min(minY, e.y); maxY = Math.max(maxY, e.y);
            minZ = Math.min(minZ, e.z); maxZ = Math.max(maxZ, e.z);
        }
        int sx = maxX - minX + 1, sy = maxY - minY + 1, sz = maxZ - minZ + 1;
        Schematic meta = new Schematic(name, name, "shared",
            "Imported via share code (" + entries.size() + " blocks).",
            sx, sy, sz);
        schematics.add(meta);
        blockData.put(name, new ArrayList<>(entries));
        VoidClientMod.LOGGER.info("[SchematicLibrary] Registered custom schematic '"
            + name + "' (" + sx + "x" + sy + "x" + sz + ", " + entries.size() + " blocks)");
        return true;
    }
}