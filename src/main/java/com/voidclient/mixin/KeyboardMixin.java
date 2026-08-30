package com.voidclient.mixin;

import com.voidclient.ui.BrowserOverlay;
import net.minecraft.client.Keyboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Forwards keyboard input to {@link BrowserOverlay} when the browser is alive
 * and the cursor is over the browser panel. Keyboard#onKey is the canonical
 * public entry point (onChar is private — char input is synthesized from
 * onKey via GLFW's printable-key mapping in BrowserOverlay).
 */
@Mixin(Keyboard.class)
public class KeyboardMixin {

    @Inject(method = "onKey", at = @At("HEAD"), cancellable = true)
    private void onKey(long window, int key, int scancode, int action, int modifiers, CallbackInfo ci) {
        BrowserOverlay browser = BrowserOverlay.getInstance();
        if (!browser.isAlive()) return;

        // Only consume keys when the cursor is over the browser panel;
        // otherwise the player can't move, chat, etc.
        var mc = net.minecraft.client.MinecraftClient.getInstance();
        if (mc == null || mc.mouse == null) return;
        double sx = mc.mouse.getX();
        double sy = mc.mouse.getY();
        if (!browser.isOverPanel(sx, sy)) return;

        // GLFW actions: 1=press, 0=release, 2=repeat
        if (action == 1) {
            if (browser.onKeyPress(key, scancode, modifiers)) {
                ci.cancel();
            }
        } else if (action == 0) {
            if (browser.onKeyRelease(key, scancode, modifiers)) {
                ci.cancel();
            }
        }
    }
}