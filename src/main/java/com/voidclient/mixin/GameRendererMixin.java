package com.voidclient.mixin;

import com.voidclient.core.RenderHooks;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public class GameRendererMixin {

    @Inject(method = "render(Lnet/minecraft/client/render/RenderTickCounter;Z)V", at = @At("HEAD"))
    private void onRenderStart(RenderTickCounter tickCounter, boolean tickTime, CallbackInfo ci) {
        // Pre-render hook for ESP/Chams setup
    }

    @Inject(method = "renderWorld(Lnet/minecraft/client/render/RenderTickCounter;)V", at = @At("TAIL"))
    private void onRenderWorld(RenderTickCounter tickCounter, CallbackInfo ci) {
        try {
            if (RenderHooks.getInstance().isEspEnabled() || RenderHooks.getInstance().isChamsEnabled()) {
                // Render hooks will handle ESP/Chams rendering
            }
        } catch (Exception ignored) {}
    }
}