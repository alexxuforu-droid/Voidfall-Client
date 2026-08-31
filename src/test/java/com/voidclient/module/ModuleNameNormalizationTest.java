package com.voidclient.module;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * OBSIDIAN_HAND Wave 5 (LANTERN) — module name normalization & lookup.
 *
 * <p>The orchestrator looks up modules by name on every AI tick; previously
 * this was an O(n) linear scan plus per-module String allocation via
 * {@code normalizeModuleName}. Wave 5 swaps in an O(1) index keyed by
 * the normalized name. These tests pin the normalization contract so the
 * index can't silently drift from the matcher.</p>
 */
class ModuleNameNormalizationTest {

    @Test
    void normalizeLowercases() {
        assertEquals("killaura", ModuleManager.normalizeModuleName("KillAura"));
        assertEquals("killaura", ModuleManager.normalizeModuleName("killaura"));
        assertEquals("killaura", ModuleManager.normalizeModuleName("KILLAURA"));
    }

    @Test
    void normalizeStripsNonAlphanumeric() {
        // The normalization strips non-[a-z0-9] chars (after lowercasing),
        // it does NOT split on them — "Auto-Tool" → "autotool", not "auto".
        assertEquals("autotool", ModuleManager.normalizeModuleName("Auto-Tool"));
        assertEquals("autotool", ModuleManager.normalizeModuleName("Auto Tool"));
        assertEquals("autotool", ModuleManager.normalizeModuleName("auto.tool"));
        assertEquals("veinminer", ModuleManager.normalizeModuleName("Vein__Miner!!"));
    }

    @Test
    void normalizeEmptyAndNull() {
        assertEquals("", ModuleManager.normalizeModuleName(null));
        assertEquals("", ModuleManager.normalizeModuleName(""));
        assertEquals("", ModuleManager.normalizeModuleName("   "));
    }

    @Test
    void normalizeIsStable() {
        // Same input must always produce the same normalized output — required
        // for the index key to be reproducible across calls.
        String a = ModuleManager.normalizeModuleName("Kill-Aura");
        String b = ModuleManager.normalizeModuleName("Kill-Aura");
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }
}