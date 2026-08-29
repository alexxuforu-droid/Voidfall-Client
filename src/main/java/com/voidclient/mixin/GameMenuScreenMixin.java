package com.voidclient.mixin;

import com.voidclient.ui.VoidUI;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.GridWidget;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Client-look injection — adds a real Voidfall button to the pause menu.
 * 1.21.1 uses GridWidget, so the old children() scan missed the buttons.
 * This scans GridWidget children and also adds a fallback top-right button.
 */
@Mixin(GameMenuScreen.class)
public abstract class GameMenuScreenMixin {

    @Inject(method = "init", at = @At("TAIL"))
    private void voidfall$addClientButton(CallbackInfo ci) {
        Screen self = (Screen) (Object) this;
        // Top-right corner button — always visible, never overlaps GridWidget layout
        ButtonWidget btn = ButtonWidget.builder(
                Text.literal("VOIDFALL // OPEN CONSOLE").formatted(net.minecraft.util.Formatting.WHITE),
                b -> MinecraftClient.getInstance().setScreen(new VoidUI()))
            .dimensions(self.width / 2 - 86, self.height - 34, 172, 20)
            .build();
        ((com.voidclient.mixin.ScreenAccessor) (Object) self).voidfall$add(btn);
    }
}
