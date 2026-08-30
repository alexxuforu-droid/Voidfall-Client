package com.voidclient.mixin;

import com.voidclient.ui.HudOverlay;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Forwards every left-click that reaches the client into
 * {@link HudOverlay#onClickStopButton} so the HUD's STOP ALL button works
 * during gameplay. InGameHud has no mouseClicked override in 1.21.1 Yarn;
 * doAttack is the canonical in-world left-click entry point.
 */
@Mixin(MinecraftClient.class)
public class MinecraftClientMixin {

    @Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
    private void onLeftClick(CallbackInfoReturnable<Boolean> cir) {
        try {
            MinecraftClient self = (MinecraftClient) (Object) this;
            var win = self.getWindow();
            double[] mx = new double[1], my = new double[1];
            org.lwjgl.glfw.GLFW.glfwGetCursorPos(win.getHandle(), mx, my);
            double sx = mx[0] * win.getScaledWidth()  / (double) Math.max(1, win.getWidth());
            double sy = my[0] * win.getScaledHeight() / (double) Math.max(1, win.getHeight());
            if (HudOverlay.getInstance().onClickStopButton(sx, sy)) {
                cir.setReturnValue(false);
            }
        } catch (Exception ignored) {}
    }
}