package com.voidclient.mixin;

import com.voidclient.ui.BrowserOverlay;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Intercepts {@code MinecraftClient#openGameMenu} (called when the player
 * presses Esc) to close the browser overlay first instead of opening the
 * pause menu. This is the canonical Esc handler in 1.21.1 Yarn.
 */
@Mixin(MinecraftClient.class)
public class GameMenuInterceptMixin {

    @Inject(method = "openGameMenu", at = @At("HEAD"), cancellable = true)
    private void onOpenGameMenu(boolean pauseOnly, CallbackInfo ci) {
        BrowserOverlay browser = BrowserOverlay.getInstance();
        if (browser.isAlive()) {
            browser.close();
            ci.cancel();
        }
    }
}