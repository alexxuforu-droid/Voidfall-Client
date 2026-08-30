package com.voidclient.mixin;

import com.voidclient.ui.BrowserOverlay;
import com.voidclient.ui.HudOverlay;
import com.voidclient.notification.NotificationManager;
import com.voidclient.build.PreviewRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InGameHud.class)
public class InGameHudMixin {

    @Inject(method = "render", at = @At("RETURN"))
    private void onRender(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
        // Render Void Client HUD overlay (DrawContext only, tickDelta via tickCounter if needed)
        HudOverlay.getInstance().render(context);

        // Render browser overlay after HUD
        MinecraftClient mc = MinecraftClient.getInstance();
        BrowserOverlay.getInstance().render(context,
            (int) mc.mouse.getX(),
            (int) mc.mouse.getY());

        // Render wand selection preview
        PreviewRenderer.render(context);

        // Render notifications
        NotificationManager.getInstance().render(context);
    }
}
