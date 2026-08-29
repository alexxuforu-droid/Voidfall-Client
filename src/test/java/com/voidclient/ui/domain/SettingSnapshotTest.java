package com.voidclient.ui.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SettingSnapshotTest {
    @Test
    void dropdownOptionsAreDefensivelyCopied() {
        String[] options = {"Nearest", "Farthest"};
        SettingSnapshot snapshot = SettingSnapshot.from(new FakeSetting(options));
        options[0] = "mutated";

        assertArrayEquals(new String[]{"Nearest", "Farthest"}, snapshot.dropdownOptions());
        String[] returned = snapshot.dropdownOptions();
        returned[1] = "mutated";
        assertEquals("Farthest", snapshot.dropdownOptions()[1]);
    }

    @Test
    void invalidBoundsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new SettingSnapshot(
            "range", "Range", "", SettingType.SLIDER, false,
            0, 10, 1, 1, 0, 0, 0, new String[0], -1, "", ""));
    }

    private record FakeSetting(String[] dropdownOptions) implements SettingView {
        @Override public String id() { return "mode"; }
        @Override public String label() { return "Mode"; }
        @Override public String description() { return "Select a mode"; }
        @Override public SettingType type() { return SettingType.DROPDOWN; }
        @Override public boolean toggleValue() { return false; }
        @Override public float sliderValue() { return 0; }
        @Override public float sliderMin() { return 0; }
        @Override public float sliderMax() { return 1; }
        @Override public float sliderStep() { return .1f; }
        @Override public int numberValue() { return 0; }
        @Override public int numberMin() { return 0; }
        @Override public int numberMax() { return 1; }
        @Override public int dropdownIndex() { return 0; }
        @Override public String textValue() { return ""; }
        @Override public String displayValue() { return dropdownOptions[0]; }
    }
}
