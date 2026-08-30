package com.voidclient.ai;

import com.voidclient.VoidClientMod;

import java.util.ArrayList;
import java.util.List;

/**
 * Schematic library: 30+ schematics ship with the mod at
 * src/main/resources/voidclient/schematics/.
 *
 * Each schematic has a metadata file (.json) describing its name, category,
 * materials, and size. Full .schem block data is loaded on-demand from the
 * classpath at runtime.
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

    /** Hardcoded catalog of 30+ schematics. Real .schem files live in resources. */
    private static final Schematic[] CATALOG = new Schematic[]{
        // Shelters (8)
        new Schematic("small_house",  "Small House",   "shelters",  "A compact 5x5x5 starter home.",          7, 6, 7),
        new Schematic("medium_house", "Medium House",  "shelters",  "A roomy 9x7x9 family home.",            9, 7, 9),
        new Schematic("large_house",  "Large House",   "shelters",  "A spacious two-story villa.",          13, 9, 13),
        new Schematic("cottage",      "Cottage",       "shelters",  "A cozy thatched cottage with chimney.", 8, 6, 8),
        new Schematic("cabin",        "Cabin",         "shelters",  "A rustic log cabin in the woods.",      7, 5, 7),
        new Schematic("villa",        "Villa",         "shelters",  "An elegant stone villa with garden.",   15, 8, 15),
        new Schematic("manor",        "Manor",         "shelters",  "A grand estate with multiple wings.",  21, 10, 21),
        new Schematic("castle",       "Castle",        "shelters",  "A large stone castle with towers.",    32, 24, 32),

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

        // Special (2)
        new Schematic("nether_portal_frame", "Nether Portal Frame", "special", "A nether portal with obsidian frame.", 5, 7, 1),
        new Schematic("end_portal_frame",    "End Portal Frame",    "special", "An end portal frame (12 eyes).",       5, 1, 5)
    };

    private final List<Schematic> schematics = new ArrayList<>();

    private SchematicLibrary() {
        for (Schematic s : CATALOG) {
            schematics.add(s);
        }
        VoidClientMod.LOGGER.info("[SchematicLibrary] Loaded " + schematics.size() + " schematic metadata entries");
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
}