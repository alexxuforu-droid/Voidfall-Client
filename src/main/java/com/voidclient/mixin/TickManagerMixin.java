package com.voidclient.mixin;

import com.voidclient.module.ModuleManager;
import com.voidclient.module.movement.TimerModule;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftClient.class)
public class TickManagerMixin {

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void onTick(CallbackInfo ci) {
        try {
            TimerModule module = (TimerModule) ModuleManager.getInstance().getModule("Timer");
            if (module != null && module.isEnabled()) {
                float speed = module.getSpeed();
                if (speed != 1.0f) {
                    MinecraftClient mc = (MinecraftClient)(Object)this;
                    if (speed > 1.0f) {
                        int extraTicks = (int)Math.floor(speed);
                        for (int i = 0; i < extraTicks; i++) {
                            mc.tick();
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
    }
}