package com.voidclient.module;

public enum ModuleCategory {
    COMBAT("Combat", "\u2694\uFE0F", 8),
    MINING("Mining", "\u26CF\uFE0F", 5),
    MOVEMENT("Movement", "\uD83D\uDE80", 5),
    TRAVEL("Travel", "\uD83D\uDE80", 2),
    UTILITY("Utility", "\uD83C\uDF56", 2),
    STORAGE("Storage", "\uD83D\uDCE6", 1),
    SAFETY("Safety", "\uD83D\uDEE1\uFE0F", 2),
    VISUAL("Visual", "\uD83C\uDFA8", 2);

    private final String name;
    private final String icon;
    private final int moduleCount;

    ModuleCategory(String name, String icon, int moduleCount) {
        this.name = name;
        this.icon = icon;
        this.moduleCount = moduleCount;
    }

    public String getName() {
        return name;
    }

    public String getIcon() {
        return icon;
    }

    public int getModuleCount() {
        return moduleCount;
    }

    public String getDisplayName() {
        return icon + " " + name;
    }
}