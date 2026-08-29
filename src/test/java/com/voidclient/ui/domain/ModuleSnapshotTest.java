package com.voidclient.ui.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ModuleSnapshotTest {
    @Test
    void snapshotIsImmutableAndReportsRunningState() {
        ModuleSnapshot snapshot = ModuleSnapshot.from(new FakeModule(
            "Builder", "Build locally", "Building", "#", "Running", true, false, 3));

        assertEquals("Builder", snapshot.name());
        assertEquals("builder", snapshot.id());
        assertEquals("Building", snapshot.category());
        assertEquals(3, snapshot.settingCount());
        assertTrue(snapshot.running());
        assertEquals(ModuleLifecycle.RUNNING, snapshot.lifecycle());
    }

    @Test
    void pausedModulesAreEnabledButNotRunning() {
        ModuleSnapshot snapshot = ModuleSnapshot.from(new FakeModule(
            "Paused", "Waiting", "Utility", "*", "Paused", true, true, 0));

        assertTrue(snapshot.enabled());
        assertTrue(snapshot.paused());
        assertFalse(snapshot.running());
        assertEquals(ModuleLifecycle.PAUSED, snapshot.lifecycle());
    }

    @Test
    void dependencyFailureIsVisibleWithoutRendererRules() {
        ModuleSnapshot snapshot = ModuleSnapshot.from(new FakeModule(
            "Needs world", "Requires a world", "Utility", "*", "Disabled", false, false, 0,
            false, "Create or join a local world"));

        assertEquals(ModuleLifecycle.BLOCKED, snapshot.lifecycle());
        assertFalse(snapshot.dependenciesMet());
        assertEquals("Create or join a local world", snapshot.dependencyMessage());
    }

    @Test
    void invalidModuleViewIsRejectedAtTheBoundary() {
        assertThrows(IllegalArgumentException.class, () -> ModuleSnapshot.from(
            new FakeModule("", "", "Utility", "*", "Disabled", false, false, 0)));
        assertDoesNotThrow(() -> ModuleSnapshot.from(
            new FakeModule("Legacy state", "", "Utility", "*", "Disabled", false, true, 0)));
    }

    private record FakeModule(String name, String description, String category,
                              String categoryIcon, String status, boolean enabled,
                              boolean paused, int settingCount, boolean dependenciesMet,
                              String dependencyMessage) implements ModuleView {
        FakeModule(String name, String description, String category, String categoryIcon,
                   String status, boolean enabled, boolean paused, int settingCount) {
            this(name, description, category, categoryIcon, status, enabled, paused,
                settingCount, true, "");
        }
    }
}
