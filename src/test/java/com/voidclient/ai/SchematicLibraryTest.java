package com.voidclient.ai;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SchematicLibraryTest {

    @Test
    void catalogHasAtLeastTwentySchematics() {
        assertTrue(SchematicLibrary.getInstance().getCount() >= 25,
            "Expected at least 25 schematic metadata entries, got "
                + SchematicLibrary.getInstance().getCount());
    }

    @Test
    void atLeastTwentyFiveSchematicsShipWithBlockData() {
        SchematicLibrary lib = SchematicLibrary.getInstance();
        int withBlocks = 0;
        for (SchematicLibrary.Schematic s : lib.getAll()) {
            if (lib.hasBlockData(s.name)) withBlocks++;
        }
        assertTrue(withBlocks >= 25,
            "Expected at least 25 schematics with block data, got " + withBlocks);
    }

    @Test
    void coversAllCategories() {
        List<SchematicLibrary.Schematic> all = SchematicLibrary.getInstance().getAll();
        boolean hasShelters = all.stream().anyMatch(s -> "shelters".equals(s.category));
        boolean hasDefensive = all.stream().anyMatch(s -> "defensive".equals(s.category));
        boolean hasFunctional = all.stream().anyMatch(s -> "functional".equals(s.category));
        boolean hasStorage = all.stream().anyMatch(s -> "storage".equals(s.category));
        boolean hasDecoration = all.stream().anyMatch(s -> "decoration".equals(s.category));
        boolean hasSpecial = all.stream().anyMatch(s -> "special".equals(s.category));
        assertTrue(hasShelters);
        assertTrue(hasDefensive);
        assertTrue(hasFunctional);
        assertTrue(hasStorage);
        assertTrue(hasDecoration);
        assertTrue(hasSpecial);
    }

    @Test
    void findByNameAcceptsNameOrDisplay() {
        assertNotNull(SchematicLibrary.getInstance().findByName("small_house"));
        assertNotNull(SchematicLibrary.getInstance().findByName("Small House"));
        assertNotNull(SchematicLibrary.getInstance().findByName("SMALL_HOUSE"));
        assertNotNull(SchematicLibrary.getInstance().findByName("castle"));
        assertNull(SchematicLibrary.getInstance().findByName("nope_not_real"));
    }

    @Test
    void sizeMetadataIsPositive() {
        for (SchematicLibrary.Schematic s : SchematicLibrary.getInstance().getAll()) {
            assertTrue(s.sizeX > 0 && s.sizeY > 0 && s.sizeZ > 0,
                s.name + " has invalid size: " + s.sizeX + "x" + s.sizeY + "x" + s.sizeZ);
        }
    }

    @Test
    void shippedBlockDataIsLoadable() {
        SchematicLibrary lib = SchematicLibrary.getInstance();
        // All Tier 1/2/3/4 schematics ship with block data
        String[] expected = {
            "small_house", "watchtower", "wall",
            "castle", "manor", "large_house", "medium_house", "cottage", "fort",
            "gate", "drawbridge", "bunker",
            "farm_wheat", "farm_carrot", "farm_potato", "farm_sugar_cane",
            "mob_farm", "enchanting_room",
            "large_chest_room", "library",
            "starter_shelter", "mining_outpost", "farm_compound", "village_house", "bridge_long"
        };
        for (String name : expected) {
            assertTrue(lib.hasBlockData(name), name + " should ship with block data");
            List<SchematicLibrary.BlockEntry> blocks = lib.getBlockData(name);
            assertNotNull(blocks, name + " block data is null");
            assertFalse(blocks.isEmpty(), name + " has empty block data");
            for (SchematicLibrary.BlockEntry e : blocks) {
                assertNotNull(e.block);
                assertFalse(e.block.isBlank(), "Empty block id at " + e.x + "," + e.y + "," + e.z);
            }
        }
    }

    @Test
    void allShippedSchematicsAreInBounds() {
        // Every block must be within the schematic's declared size
        SchematicLibrary lib = SchematicLibrary.getInstance();
        for (SchematicLibrary.Schematic s : lib.getAll()) {
            List<SchematicLibrary.BlockEntry> blocks = lib.getBlockData(s.name);
            if (blocks == null) continue;  // metadata only
            for (SchematicLibrary.BlockEntry b : blocks) {
                assertTrue(b.x >= 0 && b.x < s.sizeX,
                    s.name + " block x=" + b.x + " out of bounds " + s.sizeX);
                assertTrue(b.y >= 0 && b.y < s.sizeY,
                    s.name + " block y=" + b.y + " out of bounds " + s.sizeY);
                assertTrue(b.z >= 0 && b.z < s.sizeZ,
                    s.name + " block z=" + b.z + " out of bounds " + s.sizeZ);
            }
        }
    }

    @Test
    void unknownSchematicHasNoBlockData() {
        // Random name that doesn't exist should have no block data
        assertFalse(SchematicLibrary.getInstance().hasBlockData("nonexistent_structure"));
        assertNull(SchematicLibrary.getInstance().getBlockData("nonexistent_structure"));
    }

    @Test
    void nameListForPromptIsNonEmpty() {
        List<String> names = SchematicLibrary.getInstance().getNamesForPrompt();
        assertFalse(names.isEmpty());
        assertTrue(names.contains("small_house"));
        assertTrue(names.contains("castle"));
    }
}