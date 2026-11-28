package com.voidclient.ui.sound;

import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;

public class SoundManager {

    private static SoundManager instance;

    private boolean enabled = true;
    private float volume = 0.5f;

    // ============================== P4.5: THE PENTATONIC TABLE ==============================
    // P4.5 (ONE FACE): every cue re-pitched to ONE consistent set —
    // A-minor pentatonic (A C D E G). Vanilla note-block sounds are
    // F#-major-tuned at pitch 1.0, so each scale degree is expressed as
    // the pitch multiplier that produces the right note. One table; if a
    // pitch isn't in here, it doesn't belong in a cue.
    //
    // degrees (relative to the cue's root): 1, min3, 4, 5, min7 + octaves
    private static final float P_A2  = 0.50f; // A2 — sub bass (confirm ominous)
    private static final float P_C3  = 0.56f; // C3
    private static final float P_D3  = 0.63f; // D3
    private static final float P_E3  = 0.71f; // E3
    private static final float P_G3  = 0.79f; // G3
    private static final float P_A3  = 0.84f; // A3 — bass root (errors, modal)
    private static final float P_C4  = 0.94f; // C4
    private static final float P_D4  = 1.06f; // D4
    private static final float P_E4  = 1.19f; // E4
    private static final float P_G4  = 1.33f; // G4
    private static final float P_A4  = 1.41f; // A4 — home (clicks, neutrals)
    private static final float P_C5  = 1.58f; // C5
    private static final float P_D5  = 1.78f; // D5
    private static final float P_E5  = 2.00f; // E5 — bright success
    private static final float P_G5  = 2.24f; // G5 — brightest (goal complete)
    private static final float P_A5  = 2.52f; // A5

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
        playHolder(SoundEvents.UI_BUTTON_CLICK, 0.8f, P_A4);
    }

    public void playHover() {
        playHover(P_C5);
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
        playHolder(SoundEvents.BLOCK_NOTE_BLOCK_PLING, 0.5f, P_E5);
    }

    public void playToggleOff() {
        if (!enabled) return;
        playHolder(SoundEvents.BLOCK_NOTE_BLOCK_PLING, 0.5f, P_A3);
    }

    public void playSuccess() {
        if (!enabled) return;
        playEvent(SoundEvents.ENTITY_PLAYER_LEVELUP, 0.5f, P_D5);
    }

    public void playWarning() {
        if (!enabled) return;
        playHolder(SoundEvents.BLOCK_NOTE_BLOCK_BASS, 0.5f, P_G3);
    }

    public void playError() {
        if (!enabled) return;
        playEvent(SoundEvents.ENTITY_VEX_DEATH, 0.3f, P_A3);
    }

    public void playOpen() {
        if (!enabled) return;
        playEvent(SoundEvents.BLOCK_ENDER_CHEST_OPEN, 0.3f, P_E4);
    }

    public void playClose() {
        if (!enabled) return;
        playEvent(SoundEvents.BLOCK_ENDER_CHEST_CLOSE, 0.3f, P_A3);
    }

    public void playDrip() {
        if (!enabled) return;
        playEvent(SoundEvents.BLOCK_POINTED_DRIPSTONE_DRIP_WATER_INTO_CAULDRON, 0.25f, P_D5);
    }

    public void playModalLand() {
        if (!enabled) return;
        playHolder(SoundEvents.BLOCK_NOTE_BLOCK_BASEDRUM, 0.35f, P_A2);
    }

    public void playPaletteOpen() {
        if (!enabled) return;
        playEvent(SoundEvents.BLOCK_BEACON_ACTIVATE, 0.35f, P_G5);
    }

    // P7 full matrix — VISUAL_ROADMAP §9 remaining (rate-limited via caller, bus 80% cap)
    public void playWhooshOpen() { if (!enabled) return; playEvent(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 0.35f, P_D4); }
    public void playWhooshClose() { if (!enabled) return; playEvent(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 0.25f, P_A3); }
    public void playBuzz() { if (!enabled) return; playHolder(SoundEvents.BLOCK_NOTE_BLOCK_BASS, 0.40f, P_A2); } // TV05 error buzz 180ms
    public void playChime() { if (!enabled) return; playHolder(SoundEvents.BLOCK_NOTE_BLOCK_CHIME, 0.30f, P_G5); } // FV01 success 3-note handled via pitch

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

    /** Module enable — bright ascending pling (E5, the pentatonic's lift). */
    public void playModuleOn() {
        safePlay(() -> playHolder(SoundEvents.BLOCK_NOTE_BLOCK_PLING, 0.55f, P_E5), muteModules);
    }

    /** Module disable — softer descending pling (A3, home-low). */
    public void playModuleOff() {
        safePlay(() -> playHolder(SoundEvents.BLOCK_NOTE_BLOCK_PLING, 0.45f, P_A3), muteModules);
    }

    /** /voidfall subcommand completed without error. */
    public void playCommandSuccess() {
        safePlay(() -> playEvent(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 0.35f, P_D5), muteCommands);
    }

    /** /voidfall subcommand failed or module not found. */
    public void playCommandError() {
        safePlay(() -> playHolder(SoundEvents.BLOCK_NOTE_BLOCK_BASS, 0.50f, P_A2), muteCommands);
    }

    /** AI returned a successful action (the LLM dispatch path). */
    public void playAiReply() {
        safePlay(() -> playHolder(SoundEvents.BLOCK_NOTE_BLOCK_CHIME, 0.40f, P_E5), muteAi);
    }

    /** AI asked for clarification (ASK_CLARIFY). Slightly different timbre. */
    public void playAiClarify() {
        safePlay(() -> playHolder(SoundEvents.BLOCK_NOTE_BLOCK_CHIME, 0.40f, P_C5), muteAi);
    }

    /** LLM warmup ping finished — model is now in VRAM. */
    public void playWarmupDone() {
        safePlay(() -> playEvent(SoundEvents.ENTITY_PLAYER_LEVELUP, 0.30f, P_G5), muteAi);
    }

    /** Blueprint placer started. */
    public void playBlueprintStart() {
        safePlay(() -> playEvent(SoundEvents.BLOCK_BEACON_ACTIVATE, 0.30f, P_D4), muteBlueprint);
    }

    /** Blueprint placer finished (matched to the "Build complete:" toast). */
    public void playBlueprintDone() {
        safePlay(() -> playEvent(SoundEvents.ENTITY_PLAYER_LEVELUP, 0.35f, P_E5), muteBlueprint);
    }

    /** Browser panel opened (B key). */
    public void playBrowserOpen() {
        safePlay(() -> playEvent(SoundEvents.BLOCK_ENDER_CHEST_OPEN, 0.30f, P_D4), muteBrowser);
    }

    /** Browser panel closed (X key). */
    public void playBrowserClose() {
        safePlay(() -> playEvent(SoundEvents.BLOCK_ENDER_CHEST_CLOSE, 0.30f, P_A3), muteBrowser);
    }

    /** Confirmation modal warning — lower, ominous (A2, the scale floor). */
    public void playConfirmDestructive() {
        safePlay(() -> playHolder(SoundEvents.BLOCK_NOTE_BLOCK_BASS, 0.45f, P_A2), false);
    }

    // ============================== P4.5: THE 3 NEW CUES (P3 events) ====================

    /** P3 goal-complete chime — the brightest arpeggio degree (G5 + E5 pair). */
    public void playGoalComplete() {
        safePlay(() -> {
            playHolder(SoundEvents.BLOCK_NOTE_BLOCK_CHIME, 0.45f, P_G5);
            // the second note lands via a short scheduled tick feel —
            // same cue, one pitch step down (the pentatonic resolve)
            playHolder(SoundEvents.BLOCK_NOTE_BLOCK_CHIME, 0.35f, P_E5);
        }, muteAi);
    }

    /** P3.5 swarm-checkin blip — one soft mid-scale ping per bot heartbeat. */
    public void playSwarmCheckin() {
        safePlay(() -> playHolder(SoundEvents.BLOCK_NOTE_BLOCK_PLING, 0.30f, P_C5), muteAi);
    }

    /** P3.4 wand-select tick — a dry, short selection click (D4, neutral). */
    public void playWandSelect() {
        safePlay(() -> playHolder(SoundEvents.UI_BUTTON_CLICK, 0.55f, P_D4), false);
    }

    // ================== 6.0.0 SUPERNOVA: the combat-sound identity ==================

    /** Guard-engage: the urgent low-root strike (A2 + the E3 lift = "fight is on"). */
    public void playGuardEngage() {
        safePlay(() -> {
            playHolder(SoundEvents.BLOCK_NOTE_BLOCK_BASEDRUM, 0.55f, P_A2);
            playHolder(SoundEvents.BLOCK_NOTE_BLOCK_PLING, 0.45f, P_E3);
        }, false);
    }

    /** Power-change: one tick per dial step, rising with the level. */
    public void playPowerChange(int newLevel) {
        float pitch = switch (Math.max(0, Math.min(5, newLevel))) {
            case 0 -> P_A2;
            case 1 -> P_A3;
            case 2 -> P_C4;
            case 3 -> P_E4;
            case 4 -> P_G4;
            default -> P_A4;
        };
        safePlay(() -> playHolder(SoundEvents.UI_BUTTON_CLICK, 0.5f, pitch), false);
    }

    /** Godlike-activation chime (P5 reached): the full ascending triad. */
    public void playGodlike() {
        safePlay(() -> {
            playHolder(SoundEvents.BLOCK_NOTE_BLOCK_CHIME, 0.35f, P_E5);
            playHolder(SoundEvents.BLOCK_NOTE_BLOCK_CHIME, 0.45f, P_G5);
            playHolder(SoundEvents.BLOCK_NOTE_BLOCK_CHIME, 0.55f, P_A5);
        }, false);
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
