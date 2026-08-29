package com.voidclient.ui.domain;

/** Read-only, loader-independent setting shape used by the inspector. */
public interface SettingView {
    String id();
    String label();
    String description();
    SettingType type();
    boolean toggleValue();
    float sliderValue();
    float sliderMin();
    float sliderMax();
    float sliderStep();
    int numberValue();
    int numberMin();
    int numberMax();
    String[] dropdownOptions();
    int dropdownIndex();
    String textValue();
    String displayValue();
}
