package com.voidclient.ui.sound;

import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;

public class SoundManager {

    private static SoundManager instance;

    private boolean enabled = true;
    private float volume = 0.5f;

    // OBSIDIAN_HAND Wave 3 (ECHO): per-type mute flags. SettingsUI Audibility
    // tab toggles these and persists them via SoundPreferences. Each
    // guard checks the matching flag before playing.
    private boolean muteModules   = false;
    private boolean muteCommands  = false;
    private boolean muteAi        = false;
    private boolean muteBlueprint = false;
    private boolean muteBrowser   = false;

    private SoundManager() {}

    public static SoundManager getInstance() {
        if (instance == null) {
            instance = new SoundManager();
        }
        return instance;
    }

    public void playClick() {
        if (!enabled) return;
        playHolder(SoundEvents.UI_BUTTON_CLICK, 0.8f, 1.0f);
    }

    public void playHover() {
        playHover(1.2f);
    }

    /** H11 recal: 45% bus vol; pitch mapped by element width (big = low). */
    public void playHover(float pitch) {
        if (!enabled) return;
        playHolder(SoundEvents.UI_BUTTON_CLICK, 0.45f, pitch);
    }

    public void playToggle() {
        playToggleOn();
    }

    public void playToggleOn() {
        if (!enabled) return;
        playHolder(SoundEvents.BLOCK_NOTE_BLOCK_PLING, 0.5f, 1.5f);
    }

    public void playToggleOff() {
        if (!enabled) return;
        playHolder(SoundEvents.BLOCK_NOTE_BLOCK_PLING, 0.5f, 0.8f);
    }

    public void playSuccess() {
        if (!enabled) return;
        playEvent(SoundEvents.ENTITY_PLAYER_LEVELUP, 0.5f, 1.2f);
    }

    public void playWarning() {
        if (!enabled) return;
        playHolder(SoundEvents.BLOCK_NOTE_BLOCK_BASS, 0.5f, 0.8f);
    }

    public void playError() {
        if (!enabled) return;
        playEvent(SoundEvents.ENTITY_VEX_DEATH, 0.3f, 1.0f);
    }

    public void playOpen() {
        if (!enabled) return;
        playEvent(SoundEvents.BLOCK_ENDER_CHEST_OPEN, 0.3f, 1.2f);
    }

    public void playClose() {
        if (!enabled) return;
        playEvent(SoundEvents.BLOCK_ENDER_CHEST_CLOSE, 0.3f, 0.8f);
    }

    public void playDrip() {
        if (!enabled) return;
        playEvent(SoundEvents.BLOCK_POINTED_DRIPSTONE_DRIP_WATER_INTO_CAULDRON, 0.25f, 1.4f);
    }

    public void playModalLand() {
        if (!enabled) return;
        playHolder(SoundEvents.BLOCK_NOTE_BLOCK_BASEDRUM, 0.35f, 0.7f);
    }

    public void playPaletteOpen() {
        if (!enabled) return;
        playEvent(SoundEvents.BLOCK_BEACON_ACTIVATE, 0.35f, 1.6f);
    }

    // P7 full matrix — VISUAL_ROADMAP §9 remaining (rate-limited via caller, bus 80% cap)
    public void playWhooshOpen() { if (!enabled) return; playEvent(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 0.35f, 0.9f); }
    public void playWhooshClose() { if (!enabled) return; playEvent(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 0.25f, 0.7f); }
    public void playBuzz() { if (!enabled) return; playHolder(SoundEvents.BLOCK_NOTE_BLOCK_BASS, 0.40f, 0.6f); } // TV05 error buzz 180ms
    public void playChime() { if (!enabled) return; playHolder(SoundEvents.BLOCK_NOTE_BLOCK_CHIME, 0.30f, 1.8f); } // FV01 success 3-note handled via pitch

    // ============================== ECHO: NEW BLIPS ==============================
    // OBSIDIAN_HAND Wave 3 (ECHO) — procedural blips for module toggle,
    // command feedback, AI replies, warmup, blueprint progress, browser
    // open/close. All use existing vanilla sound events at low volume
    // (procedurally chosen from the same pool — no asset files). Each
    // checks its per-type mute flag in addition to the global enabled
    // flag. Sounds stay short and unobtrusive; the goal is feedback,
    // not noise.
    //
    // Each call site is wrapped in safePlay() so a NoClassDefFoundError
    // from the vanilla SoundEvents registry bootstrap (e.g. in a unit
    // test that doesn't boot the full Minecraft client) doesn't crash
    // the caller.

    /** Module enable — bright ascending pling. */
    public void playModuleOn() {
        safePlay(() -> playHolder(SoundEvents.BLOCK_NOTE_BLOCK_PLING, 0.55f, 1.7f), muteModules);
    }

    /** Module disable — softer descending pling. */
    public void playModuleOff() {
        safePlay(() -> playHolder(SoundEvents.BLOCK_NOTE_BLOCK_PLING, 0.45f, 0.7f), muteModules);
    }

    /** /voidfall subcommand completed without error. */
    public void playCommandSuccess() {
        safePlay(() -> playEvent(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 0.35f, 1.3f), muteCommands);
    }

    /** /voidfall subcommand failed or module not found. */
    public void playCommandError() {
        safePlay(() -> playHolder(SoundEvents.BLOCK_NOTE_BLOCK_BASS, 0.50f, 0.6f), muteCommands);
    }

    /** AI returned a successful action (the LLM dispatch path). */
    public void playAiReply() {
        safePlay(() -> playHolder(SoundEvents.BLOCK_NOTE_BLOCK_CHIME, 0.40f, 1.5f), muteAi);
    }

    /** AI asked for clarification (ASK_CLARIFY). Slightly different timbre. */
    public void playAiClarify() {
        safePlay(() -> playHolder(SoundEvents.BLOCK_NOTE_BLOCK_CHIME, 0.40f, 1.1f), muteAi);
    }

    /** LLM warmup ping finished — model is now in VRAM. */
    public void playWarmupDone() {
        safePlay(() -> playEvent(SoundEvents.ENTITY_PLAYER_LEVELUP, 0.30f, 1.6f), muteAi);
    }

    /** Blueprint placer started. */
    public void playBlueprintStart() {
        safePlay(() -> playEvent(SoundEvents.BLOCK_BEACON_ACTIVATE, 0.30f, 0.9f), muteBlueprint);
    }

    /** Blueprint placer finished (matched to the "Build complete:" toast). */
    public void playBlueprintDone() {
        safePlay(() -> playEvent(SoundEvents.ENTITY_PLAYER_LEVELUP, 0.35f, 1.0f), muteBlueprint);
    }

    /** Browser panel opened (B key). */
    public void playBrowserOpen() {
        safePlay(() -> playEvent(SoundEvents.BLOCK_ENDER_CHEST_OPEN, 0.30f, 1.0f), muteBrowser);
    }

    /** Browser panel closed (X key). */
    public void playBrowserClose() {
        safePlay(() -> playEvent(SoundEvents.BLOCK_ENDER_CHEST_CLOSE, 0.30f, 0.9f), muteBrowser);
    }

    /** Confirmation modal warning — lower, ominous. */
    public void playConfirmDestructive() {
        safePlay(() -> playHolder(SoundEvents.BLOCK_NOTE_BLOCK_BASS, 0.45f, 0.5f), false);
    }

    /**
     * Run a sound effect only if the manager is enabled and the
     * per-type mute flag is off. Catches Throwable so a vanilla
     * SoundEvents registry failure (e.g. unit tests without a
     * MinecraftClient) doesn't propagate.
     */
    private void safePlay(Runnable body, boolean perTypeMuted) {
        if (!enabled || perTypeMuted) return;
        try {
            body.run();
        } catch (Throwable ignored) {
            // NoClassDefFoundError, ExceptionInInitializerError, etc.
            // — the sound system isn't available in this context.
        }
    }

    // For Holder.Reference fields
    @SuppressWarnings("unchecked")
    private void playHolder(RegistryEntry.Reference<SoundEvent> holder, float vol, float pitch) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) {
            client.player.playSound(holder.value(), this.volume * vol, pitch);
        }
    }

    // For plain SoundEvent fields
    private void playEvent(SoundEvent event, float vol, float pitch) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) {
            client.player.playSound(event, this.volume * vol, pitch);
        }
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setVolume(float volume) {
        this.volume = volume;
    }

    public float getVolume() {
        return volume;
    }

    // -------- OBSIDIAN_HAND Wave 3 (ECHO): per-type mute setters/getters --------

    public void setMuteModules(boolean v)   { this.muteModules = v; }
    public boolean isMuteModules()           { return muteModules; }

    public void setMuteCommands(boolean v)  { this.muteCommands = v; }
    public boolean isMuteCommands()          { return muteCommands; }

    public void setMuteAi(boolean v)        { this.muteAi = v; }
    public boolean isMuteAi()               { return muteAi; }

    public void setMuteBlueprint(boolean v) { this.muteBlueprint = v; }
    public boolean isMuteBlueprint()        { return muteBlueprint; }

    public void setMuteBrowser(boolean v)   { this.muteBrowser = v; }
    public boolean isMuteBrowser()          { return muteBrowser; }
}
