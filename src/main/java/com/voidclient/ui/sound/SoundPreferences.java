package com.voidclient.ui.sound;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * OBSIDIAN_HAND Wave 3 (ECHO) — persisted audibility preferences.
 *
 * <p>Lives in {@code voidclient/preferences.json}. Fields mirror
 * {@link SoundManager}'s per-type mute flags plus the master volume.
 * Missing fields fall back to the SoundManager defaults — adding a new
 * field here won't break old saves.</p>
 *
 * <p>Plan asked for a separate file (not config.json) because these are
 * UI preferences, not module state.</p>
 */
public class SoundPreferences {

    public float volume = 0.5f;
    public boolean enabled = true;
    public boolean muteModules = false;
    public boolean muteCommands = false;
    public boolean muteAi = false;
    public boolean muteBlueprint = false;
    public boolean muteBrowser = false;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static Path preferencesPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("voidclient/preferences.json");
    }

    /** Load from disk; returns defaults if missing or unreadable. */
    public static SoundPreferences load() {
        try {
            Path p = preferencesPath();
            if (!Files.exists(p)) return defaults();
            String json = Files.readString(p);
            SoundPreferences prefs = GSON.fromJson(json, SoundPreferences.class);
            return prefs == null ? defaults() : prefs;
        } catch (Exception e) {
            return defaults();
        }
    }

    /** Persist to disk; idempotent. Tolerates missing parent directories. */
    public void save() {
        try {
            Path p = preferencesPath();
            Files.createDirectories(p.getParent());
            Files.writeString(p, GSON.toJson(this));
        } catch (IOException e) {
            com.voidclient.VoidClientMod.LOGGER.warn("[SoundPreferences] save failed: " + e.getMessage());
        }
    }

    /** Apply these preferences to the live {@link SoundManager}. */
    public void apply() {
        SoundManager sm = SoundManager.getInstance();
        sm.setEnabled(enabled);
        sm.setVolume(volume);
        sm.setMuteModules(muteModules);
        sm.setMuteCommands(muteCommands);
        sm.setMuteAi(muteAi);
        sm.setMuteBlueprint(muteBlueprint);
        sm.setMuteBrowser(muteBrowser);
    }

    /** Copy the current {@link SoundManager} state into this prefs object. */
    public void captureFromManager() {
        SoundManager sm = SoundManager.getInstance();
        this.volume = sm.getVolume();
        this.enabled = sm.isEnabled();
        this.muteModules = sm.isMuteModules();
        this.muteCommands = sm.isMuteCommands();
        this.muteAi = sm.isMuteAi();
        this.muteBlueprint = sm.isMuteBlueprint();
        this.muteBrowser = sm.isMuteBrowser();
    }

    public static SoundPreferences defaults() {
        return new SoundPreferences();
    }
}