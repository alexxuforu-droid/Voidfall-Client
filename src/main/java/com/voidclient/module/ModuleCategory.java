package com.voidclient.module;

public enum ModuleCategory {
    FARMING("Farming", "\uD83C\uDF3E", 14),
    COMBAT("Combat", "\u2694\uFE0F", 10),
    MINING("Mining", "\u26CF\uFE0F", 6),
    GATHERING("Gathering", "\uD83E\uDE93", 6),
    CRAFTING("Crafting", "\uD83D\uDD28", 8),
    TRAVEL("Travel", "\uD83D\uDE80", 7),
    UTILITY("Utility", "\uD83C\uDF56", 9),
    BUILDING("Building", "\uD83C\uDFD7\uFE0F", 5),
    STORAGE("Storage", "\uD83D\uDCE6", 6),
    SAFETY("Safety", "\uD83D\uDEE1\uFE0F", 4);
    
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
