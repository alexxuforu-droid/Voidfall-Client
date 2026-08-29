package com.voidclient.preset;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PresetManagerTest {
    @Test
    void normalizesHumanNamesWithoutCreatingTraversalPaths() {
        assertEquals("mining_night", PresetManager.normalizePresetName(" Mining Night "));
        assertEquals("v1-test", PresetManager.normalizePresetName("V1-test"));
    }

    @Test
    void rejectsUnsafeOrAmbiguousNames() {
        for (String name : new String[]{"", "../escape", "nested/name", ".", "a:b", "name!"}) {
            assertThrows(IllegalArgumentException.class, () -> PresetManager.normalizePresetName(name), name);
        }
        assertThrows(IllegalArgumentException.class,
            () -> PresetManager.normalizePresetName("x".repeat(65)));
    }
}
