package com.voidclient.ai;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SchematicLibraryTest {

    @Test
    void catalogHasAtLeastThirtySchematics() {
        assertTrue(SchematicLibrary.getInstance().getCount() >= 30,
            "Expected at least 30 schematic metadata entries, got "
                + SchematicLibrary.getInstance().getCount());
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
        // small_house, watchtower, wall ship with block data
        assertTrue(lib.hasBlockData("small_house"));
        assertTrue(lib.hasBlockData("watchtower"));
        assertTrue(lib.hasBlockData("wall"));
        List<SchematicLibrary.BlockEntry> blocks = lib.getBlockData("small_house");
        assertNotNull(blocks);
        assertFalse(blocks.isEmpty());
        for (SchematicLibrary.BlockEntry e : blocks) {
            assertNotNull(e.block);
            assertFalse(e.block.isBlank(), "Empty block id at " + e.x + "," + e.y + "," + e.z);
        }
    }

    @Test
    void unknownSchematicHasNoBlockData() {
        // "castle" is in the catalog but does not ship with block data
        assertFalse(SchematicLibrary.getInstance().hasBlockData("castle"));
        assertNull(SchematicLibrary.getInstance().getBlockData("castle"));
    }

    @Test
    void nameListForPromptIsNonEmpty() {
        List<String> names = SchematicLibrary.getInstance().getNamesForPrompt();
        assertFalse(names.isEmpty());
        assertTrue(names.contains("small_house"));
        assertTrue(names.contains("castle"));
    }
}