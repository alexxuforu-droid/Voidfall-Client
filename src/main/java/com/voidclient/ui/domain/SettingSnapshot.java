package com.voidclient.ui.domain;

/** Immutable setting state. Arrays are defensively copied at both boundaries. */
public record SettingSnapshot(
    String id,
    String label,
    String description,
    SettingType type,
    boolean toggleValue,
    float sliderValue,
    float sliderMin,
    float sliderMax,
    float sliderStep,
    int numberValue,
    int numberMin,
    int numberMax,
    String[] dropdownOptions,
    int dropdownIndex,
    String textValue,
    String displayValue
) {
    public SettingSnapshot {
        id = requireText(id, "id");
        label = requireText(label, "label");
        description = description == null ? "" : description;
        type = type == null ? SettingType.TEXT : type;
        dropdownOptions = dropdownOptions == null ? new String[0] : dropdownOptions.clone();
        textValue = textValue == null ? "" : textValue;
        displayValue = displayValue == null ? "" : displayValue;
        if (sliderMin > sliderMax || sliderStep < 0 || numberMin > numberMax) {
            throw new IllegalArgumentException("invalid setting bounds for " + id);
        }
        // Clamp dropdown index to valid range instead of throwing
        if (dropdownOptions.length == 0) {
            dropdownIndex = -1;
        } else if (dropdownIndex < -1 || dropdownIndex >= dropdownOptions.length) {
            dropdownIndex = -1;
        }
    }

    @Override
    public String[] dropdownOptions() {
        return dropdownOptions.clone();
    }

    public static SettingSnapshot from(SettingView setting) {
        if (setting == null) throw new IllegalArgumentException("setting cannot be null");
        return new SettingSnapshot(
            setting.id(), setting.label(), setting.description(), setting.type(),
            setting.toggleValue(), setting.sliderValue(), setting.sliderMin(),
            setting.sliderMax(), setting.sliderStep(), setting.numberValue(),
            setting.numberMin(), setting.numberMax(), setting.dropdownOptions(),
            setting.dropdownIndex(), setting.textValue(), setting.displayValue());
    }

    public boolean hasOptions() { return dropdownOptions.length > 0; }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(field + " cannot be blank");
        return value;
    }
}