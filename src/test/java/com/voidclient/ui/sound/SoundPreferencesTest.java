package com.voidclient.ui.sound;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * OBSIDIAN_HAND Wave 3 (ECHO) — audibility preferences contract.
 *
 * <p>The SoundPreferences POJO lives in voidclient/preferences.json. The
 * fields mirror SoundManager's per-type mute flags plus master volume.
 * Tests pin defaults + captureFromManager/apply round-trip so a future
 * "let's rename muteModules to muteMods" refactor doesn't silently
 * break persisted saves.</p>
 */
class SoundPreferencesTest {

    @Test
    void defaultsMatchSoundManagerDefaults() {
        SoundPreferences p = SoundPreferences.defaults();
        assertEquals(0.5f, p.volume, 0.0001f, "default master volume must match SoundManager");
        assertTrue(p.enabled, "sounds on by default");
        for (boolean b : new boolean[]{p.muteModules, p.muteCommands, p.muteAi,
                                       p.muteBlueprint, p.muteBrowser}) {
            assertFalse(b, "per-type mute flags default to false (sound plays)");
        }
    }

    @Test
    void roundTripGsonFields() {
        // Pin the field names: a future rename of a field on this POJO
        // would deserialize a saved preferences.json as the default (0/0.5
        // /false), so we want the field names stable.
        SoundPreferences p = SoundPreferences.defaults();
        // Use reflection to ensure the expected fields still exist with the
        // same name. Gson uses field names for keys by default.
        String[] expected = {"volume", "enabled", "muteModules", "muteCommands",
                              "muteAi", "muteBlueprint", "muteBrowser"};
        for (String f : expected) {
            try {
                SoundPreferences.class.getDeclaredField(f);
            } catch (NoSuchFieldException nsfe) {
                fail("SoundPreferences missing field '" + f + "' — Gson key contract");
            }
        }
    }

    @Test
    void captureFromManagerRoundTripsPerTypeMutes() {
        SoundManager sm = SoundManager.getInstance();
        sm.setMuteModules(true);
        sm.setMuteCommands(true);
        sm.setMuteAi(false);
        sm.setMuteBlueprint(true);
        sm.setMuteBrowser(false);

        SoundPreferences p = new SoundPreferences();
        p.captureFromManager();

        assertEquals(sm.isMuteModules(), p.muteModules);
        assertEquals(sm.isMuteCommands(), p.muteCommands);
        assertEquals(sm.isMuteAi(), p.muteAi);
        assertEquals(sm.isMuteBlueprint(), p.muteBlueprint);
        assertEquals(sm.isMuteBrowser(), p.muteBrowser);

        // Restore defaults so other tests aren't affected.
        sm.setMuteModules(false);
        sm.setMuteCommands(false);
    }

    @Test
    void applyRestoresManagerState() {
        SoundManager sm = SoundManager.getInstance();
        SoundPreferences p = new SoundPreferences();
        p.volume = 0.42f;
        p.enabled = false;
        p.muteModules = true;
        p.muteCommands = true;
        p.muteAi = true;
        p.muteBlueprint = true;
        p.muteBrowser = true;
        p.apply();

        assertEquals(0.42f, sm.getVolume(), 0.0001f);
        assertFalse(sm.isEnabled());
        assertTrue(sm.isMuteModules());
        assertTrue(sm.isMuteCommands());
        assertTrue(sm.isMuteAi());
        assertTrue(sm.isMuteBlueprint());
        assertTrue(sm.isMuteBrowser());

        // Restore defaults.
        sm.setEnabled(true);
        sm.setVolume(0.5f);
        sm.setMuteModules(false);
        sm.setMuteCommands(false);
        sm.setMuteAi(false);
        sm.setMuteBlueprint(false);
        sm.setMuteBrowser(false);
    }
}