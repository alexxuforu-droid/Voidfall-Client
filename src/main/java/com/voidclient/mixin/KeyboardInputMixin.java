package com.voidclient.mixin;

import com.voidclient.module.ModuleManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.KeyboardInput;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 7.0.0 EVENT HORIZON — NoSlow, implemented for real.
 *
 * <p>The audit: NoSlowModule's onTick was a literal empty stub ("actual
 * slowdown prevention via mixin") and no mixin referenced it. The
 * module was a 100% placebo — all 8 settings dead.</p>
 *
 * <p>The real fix hooks the point where vanilla applies the using-item
 * slowdown: after KeyboardInput.tick computes the raw movement, when
 * the player is using an item vanilla scales movement to 20%. This
 * mixin re-normalizes the movement vector back to full when NoSlow
 * says the current situation is exempt (using-item / sneaking / on a
 * slowdown block, per the module's settings).</p>
 */
@Mixin(KeyboardInput.class)
public class KeyboardInputMixin {

    @Inject(method = "tick", at = @At("TAIL"))
    private void onTick(CallbackInfo ci) {
        try {
            KeyboardInput self = (KeyboardInput) (Object) this;
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc == null || mc.player == null) return;

            // Only touch the LOCAL player's input.
            var module = ModuleManager.getInstance().getModule("No Slow");
            if (module == null || !module.isEnabled()) return;
            var noSlow = (com.voidclient.module.movement.NoSlowModule) module;

            boolean exempt = noSlow.isCurrentlyExempt(mc.player);
            if (!exempt) return;

            // Re-normalize: vanilla already scaled by 0.2 for the
            // using/sneak cases — restore the pre-slow magnitude.
            if (noSlow.shouldRestoreMovement()) {
                float f = 0.2f; // vanilla's using-item scale
                if (self.movementSideways != 0f || self.movementForward != 0f) {
                    self.movementSideways /= f;
                    self.movementForward /= f;
                    // Clamp to unit box (vanilla's own post-slow clamps).
                    float len = Math.abs(self.movementSideways) + Math.abs(self.movementForward);
                    if (len > 1f) {
                        self.movementSideways /= len;
                        self.movementForward /= len;
                    }
                }
            }
        } catch (Throwable ignored) {
            // Mapping drift / headless: never break input.
        }
    }
}
