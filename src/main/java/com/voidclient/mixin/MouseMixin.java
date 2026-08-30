package com.voidclient.mixin;

import com.voidclient.ui.BrowserOverlay;
import com.voidclient.notification.NotificationManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Forwards mouse clicks and movement to {@link BrowserOverlay} when the
 * browser overlay is alive and the cursor is over the panel. InGameHud has
 * no mouseClicked override in 1.21.1 Yarn; Mouse#tick is the canonical
 * post-event poll point (after GLFW callbacks have set the click flags).
 *
 * Also forwards mouse position to {@link NotificationManager} for X-button
 * hit detection, and processes notification dismiss clicks.
 */
@Mixin(Mouse.class)
public class MouseMixin {

    @Inject(method = "tick", at = @At("TAIL"))
    private void onMouseTick(CallbackInfo ci) {
        Mouse self = (Mouse) (Object) this;
        BrowserOverlay browser = BrowserOverlay.getInstance();
        double sx = self.getX();
        double sy = self.getY();

        // Forward mouse position to notifications for hover/dismiss
        NotificationManager notif = NotificationManager.getInstance();
        notif.setMousePos(sx, sy);

        // Browser: only forward when alive (no work otherwise)
        if (browser.isAlive()) {
            // Forward mouse move (always, when browser alive — CEF needs it)
            browser.onMouseMove(sx, sy);

            // Forward click flags
            if (self.wasLeftButtonClicked()) {
                browser.onMouseClick(sx, sy, 0);
            }
            if (self.wasRightButtonClicked()) {
                browser.onMouseClick(sx, sy, 1);
            }
            if (self.wasMiddleButtonClicked()) {
                browser.onMouseClick(sx, sy, 2);
            }
        }

        // Notification dismiss on left click (browser didn't consume it).
        if (self.wasLeftButtonClicked()) {
            notif.onMouseClick(sx, sy);
            // Copy toast: also try clipboard. If copy button was clicked,
            // put the message on the system clipboard via GLFW helper if available.
            String copy = notif.onCopyClick(sx, sy);
            if (copy != null) {
                try {
                    MinecraftClient.getInstance().keyboard.setClipboard(copy);
                } catch (Throwable ignored) {}
            }
        }
    }
}