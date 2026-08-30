package com.voidclient.mixin;

import com.voidclient.ui.BrowserOverlay;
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
 */
@Mixin(Mouse.class)
public class MouseMixin {

    @Inject(method = "tick", at = @At("TAIL"))
    private void onMouseTick(CallbackInfo ci) {
        Mouse self = (Mouse) (Object) this;
        BrowserOverlay browser = BrowserOverlay.getInstance();
        if (!browser.isAlive()) return;

        double sx = self.getX();
        double sy = self.getY();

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
}