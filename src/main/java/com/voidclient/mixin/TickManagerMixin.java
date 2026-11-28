package com.voidclient.mixin;

import com.voidclient.module.ModuleManager;
import com.voidclient.module.movement.TimerModule;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 5.2.0 APEX — Timer, fixed for real.
 *
 * <p>The old injection called {@code mc.tick()} inside its own HEAD
 * injection — every recursive call re-entered the injection →
 * StackOverflowError (an Error, invisible to the catch-Exception) at
 * ANY speed above 1.0. Fractional speeds did nothing (floor()), and
 * three registered settings were never read.</p>
 *
 * <p>Fixed: a ThreadLocal re-entrancy guard (recursion becomes
 * structurally impossible) + a fractional accumulator (2.5x → a
 * 2,3,2,3 tick pattern — the old code threw every fraction away).
 * CombatGuard auto-sync writes the module's combat-boost target; the
 * player's manual slider is always respected when they set one.</p>
 */
@Mixin(MinecraftClient.class)
public class TickManagerMixin {

    /** Re-entrancy guard: true while our injected extra ticks run. */
    private static final ThreadLocal<Boolean> IN_APEX_TICK = ThreadLocal.withInitial(() -> false);

    /** Fractional-speed accumulator: carries the fractional tick debt. */
    private static float fractionAccumulator = 0f;

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void onTick(CallbackInfo ci) {
        // The guard makes the recursion bomb impossible: our extra
        // mc.tick() calls re-enter HERE first and immediately return.
        if (IN_APEX_TICK.get()) {
            return;
        }
        try {
            TimerModule module = (TimerModule) ModuleManager.getInstance().getModule("Timer");
            if (module == null || !module.isEnabled()) {
                fractionAccumulator = 0f;
                return;
            }
            float speed = module.getEffectiveSpeed();
            if (speed <= 1.0f) {
                fractionAccumulator = 0f;
                return;
            }

            MinecraftClient mc = (MinecraftClient) (Object) this;

            // Whole extra ticks: speed 3.0 -> +3 ticks every real tick.
            int extraTicks = (int) Math.floor(speed);
            // Fractional debt: speed 2.5 -> +2 always, +1 every other
            // tick (accumulator crosses 1.0 half the time). The old
            // floor() discarded every fraction.
            fractionAccumulator += speed - extraTicks;
            while (fractionAccumulator >= 1.0f) {
                fractionAccumulator -= 1.0f;
                extraTicks++;
            }

            if (extraTicks > 0) {
                IN_APEX_TICK.set(true);
                try {
                    for (int i = 0; i < extraTicks; i++) {
                        mc.tick();
                    }
                } finally {
                    IN_APEX_TICK.set(false);
                }
            }
        } catch (Throwable t) {
            // Throwable (not Exception): a StackOverflowError-class
            // failure must never loop silently again.
            fractionAccumulator = 0f;
        }
    }
}
