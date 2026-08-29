package com.voidclient.module;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

/**
 * A configurable setting for a module.
 * Supports toggle (boolean), slider (float 0-1), dropdown (enum), and number (int) types.
 */
public class ModuleSetting {

    public enum Type { TOGGLE, SLIDER, DROPDOWN, NUMBER, TEXT }

    private final String id;
    private final String label;
    private final String description;
    private final Type type;

    // Toggle
    private boolean toggleValue;

    // Slider
    private float sliderValue;
    private float sliderMin;
    private float sliderMax;
    private float sliderStep;

    // Number
    private int numberValue;
    private int numberMin;
    private int numberMax;

    // Dropdown
    private String[] dropdownOptions;
    private int dropdownIndex;

    // Text
    private String textValue;

    // --- Factory methods ---

    public static ModuleSetting toggle(String id, String label, String description, boolean defaultValue) {
        ModuleSetting s = new ModuleSetting(id, label, description, Type.TOGGLE);
        s.toggleValue = defaultValue;
        return s;
    }

    public static ModuleSetting slider(String id, String label, String description,
                                        float min, float max, float step, float defaultValue) {
        ModuleSetting s = new ModuleSetting(id, label, description, Type.SLIDER);
        s.sliderMin = min;
        s.sliderMax = max;
        s.sliderStep = step;
        s.sliderValue = defaultValue;
        return s;
    }

    public static ModuleSetting number(String id, String label, String description,
                                        int min, int max, int defaultValue) {
        ModuleSetting s = new ModuleSetting(id, label, description, Type.NUMBER);
        s.numberMin = min;
        s.numberMax = max;
        s.numberValue = defaultValue;
        return s;
    }

public static ModuleSetting dropdown(String id, String label, String description,
                                           String[] options, int defaultIndex) {
        ModuleSetting s = new ModuleSetting(id, label, description, Type.DROPDOWN);
        s.dropdownOptions = options;
        s.dropdownIndex = defaultIndex;
        return s;
    }

    public static ModuleSetting text(String id, String label, String description, String defaultValue) {
        ModuleSetting s = new ModuleSetting(id, label, description, Type.TEXT);
        s.textValue = defaultValue;
        return s;
    }

    private ModuleSetting(String id, String label, String description, Type type) {
        this.id = id;
        this.label = label;
        this.description = description;
        this.type = type;
    }

    // --- Getters ---

    public String getId() { return id; }
    public String getLabel() { return label; }
    public String getDescription() { return description; }
    public Type getType() { return type; }

    public boolean getToggle() { return toggleValue; }
    public void setToggle(boolean v) { this.toggleValue = v; }

    public float getSlider() { return sliderValue; }
    public void setSlider(float v) { this.sliderValue = Math.max(sliderMin, Math.min(sliderMax, v)); }
    public float getSliderMin() { return sliderMin; }
    public float getSliderMax() { return sliderMax; }
    public float getSliderStep() { return sliderStep; }

    public int getNumber() { return numberValue; }
    public void setNumber(int v) { this.numberValue = Math.max(numberMin, Math.min(numberMax, v)); }
    public int getNumberMin() { return numberMin; }
    public int getNumberMax() { return numberMax; }

    public int getDropdownIndex() { return dropdownIndex; }
    public void setDropdownIndex(int i) {
        if (dropdownOptions != null && i >= 0 && i < dropdownOptions.length) {
            this.dropdownIndex = i;
        }
    }
    public String[] getDropdownOptions() { return dropdownOptions; }
    public String getDropdownValue() {
        if (dropdownOptions != null && dropdownIndex >= 0 && dropdownIndex < dropdownOptions.length) {
            return dropdownOptions[dropdownIndex];
        }
        return "";
    }

    public String getTextValue() { return textValue; }
    public void setTextValue(String v) { this.textValue = v; }

    // --- Convenience ---

    public int getAsInt() {
        return switch (type) {
            case TOGGLE -> toggleValue ? 1 : 0;
            case SLIDER -> (int) sliderValue;
            case NUMBER -> numberValue;
            case DROPDOWN -> dropdownIndex;
            case TEXT -> 0;
        };
    }

    public float getAsFloat() {
        return switch (type) {
            case TOGGLE -> toggleValue ? 1f : 0f;
            case SLIDER -> sliderValue;
            case NUMBER -> numberValue;
            case DROPDOWN -> dropdownIndex;
            case TEXT -> 0f;
        };
    }

public boolean getAsBoolean() {
        return switch (type) {
            case TOGGLE -> toggleValue;
            case SLIDER -> sliderValue > 0;
            case NUMBER -> numberValue > 0;
            case DROPDOWN -> dropdownIndex > 0;
            case TEXT -> textValue != null && !textValue.isEmpty();
        };
    }

public String getDisplayValue() {
        return switch (type) {
            case TOGGLE -> toggleValue ? "ON" : "OFF";
            case SLIDER -> String.format("%.1f", sliderValue);
            case NUMBER -> String.valueOf(numberValue);
            case DROPDOWN -> getDropdownValue();
            case TEXT -> textValue;
        };
    }

    public String getStringValue() {
        return textValue;
    }
    
    public void setStringValue(String value) {
        this.textValue = value;
    }

    // --- Increment / Decrement (for UI interaction) ---

    public void increment() {
        switch (type) {
            case TOGGLE -> toggleValue = !toggleValue;
            case SLIDER -> setSlider(Math.min(sliderMax, sliderValue + sliderStep));
            case NUMBER -> setNumber(Math.min(numberMax, numberValue + 1));
            case DROPDOWN -> {
                if (dropdownOptions != null) {
                    setDropdownIndex((dropdownIndex + 1) % dropdownOptions.length);
                }
            }
            case TEXT -> { }
        }
    }

    public void decrement() {
        switch (type) {
            case TOGGLE -> toggleValue = !toggleValue;
            case SLIDER -> setSlider(Math.max(sliderMin, sliderValue - sliderStep));
            case NUMBER -> setNumber(Math.max(numberMin, numberValue - 1));
            case DROPDOWN -> {
                if (dropdownOptions != null) {
                    setDropdownIndex((dropdownIndex - 1 + dropdownOptions.length) % dropdownOptions.length);
                }
            }
            case TEXT -> { }
        }
    }

    // --- JSON persistence ---

    public JsonElement toJson() {
        JsonObject obj = new JsonObject();
        obj.addProperty("id", id);
        switch (type) {
            case TOGGLE -> obj.addProperty("value", toggleValue);
            case SLIDER -> obj.addProperty("value", sliderValue);
            case NUMBER -> obj.addProperty("value", numberValue);
            case DROPDOWN -> obj.addProperty("value", dropdownIndex);
            case TEXT -> obj.addProperty("value", textValue);
        }
        return obj;
    }

    public void fromJson(JsonObject obj) {
        if (!obj.has("value")) return;
        JsonElement val = obj.get("value");
        switch (type) {
            case TOGGLE -> toggleValue = val.getAsBoolean();
            case SLIDER -> sliderValue = val.getAsFloat();
            case NUMBER -> numberValue = val.getAsInt();
            case DROPDOWN -> {
                int idx = val.getAsInt();
                if (dropdownOptions != null && idx >= 0 && idx < dropdownOptions.length) {
                    dropdownIndex = idx;
                } else {
                    dropdownIndex = -1;
                }
            }
            case TEXT -> textValue = val.getAsString();
        }
    }
}
