package com.voidclient.ui.sound;

import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;

public class SoundManager {
    
    private static SoundManager instance;
    
    private boolean enabled = true;
    private float volume = 0.5f;
    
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
        playEvent(SoundEvents.BLOCK_BEACON_ACTIVATE, 0.3f, 1.6f);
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
}
